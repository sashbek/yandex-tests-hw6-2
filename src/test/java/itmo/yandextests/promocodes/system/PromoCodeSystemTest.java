package itmo.yandextests.promocodes.system;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Системные сценарии полного стека: nginx → приложение → PostgreSQL.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PromoCodeSystemTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String DB_NAME = "promocodes-test";
    private static final String DB_USER = "promocodes-test";
    private static final Path ROOT = projectRoot();
    private static final Path OVERRIDE = resource("/system/compose.override.yaml");

    private final Stack stack = new Stack();
    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeAll
    void startStack() throws Exception {
        try {
            System.out.println("System test stack: " + stack.project);
            System.out.println("Building and starting Docker Compose stack...");
            stack.compose("config", "--quiet");
            stack.compose("up", "-d", "--build");
            stack.url = resolveUrl(stack.compose("port", "proxy", "80").output());
            System.out.println("Stack is available at " + stack.url);
            stack.waitForApi();
            stack.seed();
        } catch (Exception failure) {
            stack.dumpDiagnostics();
            stack.composeQuietly("down", "--volumes", "--remove-orphans");
            throw failure;
        } catch (Error failure) {
            stack.dumpDiagnostics();
            stack.composeQuietly("down", "--volumes", "--remove-orphans");
            throw failure;
        }
    }

    @AfterAll
    void stopStack() {
        stack.composeQuietly("down", "--volumes", "--remove-orphans");
    }

    @Test
    void compatibleDiscountUsesCurrentPrice() throws Exception { // S1
        HttpResponse<String> response = stack.apply("STACK", "sale", "u1");

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(amount(body, "originalAmount")).isEqualByComparingTo("25");
        assertThat(amount(body, "discountAmount")).isEqualByComparingTo("2.5");
        assertThat(amount(body, "finalAmount")).isEqualByComparingTo("22.5");
        assertThat(stack.uses("STACK")).containsExactly(new Use("u1", "sale"));
    }

    @Test
    void failedAttemptPreservesLastUse() throws Exception { // S2
        HttpResponse<String> refused = stack.apply("LAST", "order-9", "u2");

        assertError(refused, 422, "BELOW_MINIMUM");
        assertThat(stack.uses("LAST")).isEmpty();

        assertThat(stack.apply("LAST", "order-10", "u2").statusCode()).isEqualTo(200);
        assertThat(stack.uses("LAST")).containsExactly(new Use("u2", "order-10"));
    }

    @Test
    void oncePerUserSurvivesApiRestart() throws Exception { // S3
        assertThat(stack.apply("ONCE", "order-9", "u3").statusCode()).isEqualTo(200);

        stack.compose("restart", "app");
        stack.waitForApi();

        HttpResponse<String> refused = stack.apply("ONCE", "order-10", "u3");
        assertError(refused, 409, "ALREADY_USED");
        assertThat(stack.uses("ONCE")).containsExactly(new Use("u3", "order-9"));
    }

    @Test
    void expiredAndFutureCodesAreRefusedWithoutUsage() throws Exception { // S4
        HttpResponse<String> expired = stack.apply("EXPIRED_SYS", "order-9", "u4");
        assertError(expired, 422, "OUTSIDE_VALIDITY_PERIOD");
        assertThat(stack.uses("EXPIRED_SYS")).isEmpty();

        HttpResponse<String> future = stack.apply("FUTURE_SYS", "order-9", "u5");
        assertError(future, 422, "OUTSIDE_VALIDITY_PERIOD");
        assertThat(stack.uses("FUTURE_SYS")).isEmpty();
    }

    @ParameterizedTest(name = "{0}: только один запрос выигрывает")
    @MethodSource("concurrentCases")
    void onlyOneConcurrentRequestConsumesCode(
            String code,
            List<String> users,
            String errorCode) throws Exception {
        List<String> orders = List.of("order-9", "order-10");
        CountDownLatch gate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<HttpResponse<String>>> futures = new ArrayList<>();
            for (int index = 0; index < users.size(); index++) {
                int attempt = index;
                futures.add(pool.submit(() -> {
                    gate.await();
                    return stack.apply(code, orders.get(attempt), users.get(attempt));
                }));
            }

            gate.countDown();

            List<HttpResponse<String>> responses = new ArrayList<>();
            for (Future<HttpResponse<String>> future : futures) {
                responses.add(future.get(15, TimeUnit.SECONDS));
            }

            assertThat(responses.stream().map(HttpResponse::statusCode).sorted().toList())
                    .containsExactly(200, 409);
            HttpResponse<String> loser = responses.stream()
                    .filter(response -> response.statusCode() == 409)
                    .findFirst()
                    .orElseThrow();
            assertError(loser, 409, errorCode);

            List<Use> expectedUses = new ArrayList<>();
            for (int index = 0; index < responses.size(); index++) {
                if (responses.get(index).statusCode() == 200) {
                    expectedUses.add(new Use(users.get(index), orders.get(index)));
                }
            }
            assertThat(stack.uses(code)).containsExactlyElementsOf(expectedUses);
        } finally {
            pool.shutdownNow();
        }
    }

    private static Stream<Arguments> concurrentCases() {
        return Stream.of(
                Arguments.of("RACE", List.of("one", "two"), "USAGE_LIMIT_REACHED"),
                Arguments.of("USER_RACE", List.of("one", "one"), "ALREADY_USED"));
    }

    private static void assertError(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(response.statusCode()).isEqualTo(status);
        JsonNode body = json(response);
        assertThat(body.get("errorCode").textValue()).isEqualTo(code);
        assertThat(body.get("message").textValue()).isNotBlank();
    }

    private static JsonNode json(HttpResponse<String> response) {
        return JSON.readTree(response.body());
    }

    private static BigDecimal amount(JsonNode body, String field) {
        return body.get(field).decimalValue();
    }

    private static String resolveUrl(String portOutput) {
        String address = portOutput.lines().findFirst().orElse("").strip();
        if (address.startsWith("0.0.0.0:")) {
            address = "127.0.0.1:" + address.substring("0.0.0.0:".length());
        } else if (address.startsWith("[::]:")) {
            address = "[::1]:" + address.substring("[::]:".length());
        }
        return "http://" + address;
    }

    private static Path projectRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            if (Files.exists(current.resolve("compose.yaml")) && Files.exists(current.resolve("pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Не найден корень проекта");
    }

    private static Path resource(String name) {
        try {
            return Path.of(Objects.requireNonNull(
                    PromoCodeSystemTest.class.getResource(name),
                    "Не найден тестовый ресурс " + name).toURI());
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private record Use(String userId, String orderId) {
    }

    private record Result(String output, int exitCode) {
    }

    private final class Stack {

        private final String project = "promo-test-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        private String url;

        private List<String> command(String... arguments) {
            List<String> command = new ArrayList<>();
            command.add("docker");
            command.add("compose");
            command.add("-p");
            command.add(project);
            command.add("-f");
            command.add(ROOT.resolve("compose.yaml").toString());
            command.add("-f");
            command.add(OVERRIDE.toString());
            command.addAll(List.of(arguments));
            return command;
        }

        private Result compose(String... arguments) throws IOException, InterruptedException {
            List<String> command = command(arguments);

            ProcessBuilder builder = new ProcessBuilder(command)
                    .directory(ROOT.toFile())
                    .redirectErrorStream(true);
            builder.environment().put("PROXY_HOST_PORT", "0");

            Process process = builder.start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append(System.lineSeparator());
                    System.out.println(line);
                }
            }
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                throw new IllegalStateException(
                        "docker compose завершился с кодом " + exitCode
                                + ": " + String.join(" ", command) + System.lineSeparator() + output);
            }
            return new Result(output.toString(), exitCode);
        }

        private void dumpDiagnostics() {
            System.out.println("=== Диагностика стека: docker compose ps ===");
            printCompose("ps", "-a");
            System.out.println("=== Диагностика стека: docker compose logs ===");
            printCompose("logs", "--no-color", "--tail", "300");
        }

        private void printCompose(String... arguments) {
            try {
                ProcessBuilder builder = new ProcessBuilder(command(arguments))
                        .directory(ROOT.toFile())
                        .redirectErrorStream(true);
                builder.environment().put("PROXY_HOST_PORT", "0");
                Process process = builder.start();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        System.out.println(line);
                    }
                }
                process.waitFor();
            } catch (Exception exception) {
                System.out.println("Не удалось собрать диагностику docker compose: " + exception);
            }
        }

        private void composeQuietly(String... arguments) {
            try {
                ProcessBuilder builder = new ProcessBuilder(command(arguments))
                        .directory(ROOT.toFile())
                        .redirectErrorStream(true);
                builder.environment().put("PROXY_HOST_PORT", "0");
                Process process = builder.start();
                process.getInputStream().readAllBytes();
                process.waitFor();
            } catch (Exception ignored) {
                // Очистка не должна скрывать исходную ошибку теста.
            }
        }

        private String sql(String query) throws IOException, InterruptedException {
            return compose(
                    "exec", "-T", "db", "psql", "-XAt", "-v", "ON_ERROR_STOP=1",
                    "-U", DB_USER, "-d", DB_NAME, "-c", query).output().strip();
        }

        private void seed() throws IOException, InterruptedException {
            sql("""
                    INSERT INTO promo_codes
                      (code, discount_type, discount_value, valid_from, valid_to,
                       min_order_amount, total_usage_limit, one_per_user, incompatible_with_discounts)
                    SELECT code, kind, value,
                           NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
                           minimum, max_uses, once_per_user, FALSE
                    FROM (VALUES
                        ('STACK',     'PERCENT', 10,    0,    NULL, FALSE),
                        ('LAST',      'FIXED',   1,     10,   1,    FALSE),
                        ('ONCE',      'FIXED',   1,     0,    NULL, TRUE),
                        ('RACE',      'FIXED',   1,     0,    1,    FALSE),
                        ('USER_RACE', 'FIXED',   1,     0,    NULL, TRUE)
                    ) AS cases(code, kind, value, minimum, max_uses, once_per_user)
                    ON CONFLICT (code) DO NOTHING
                    """);

            // Просроченный и ещё не начавшийся промокоды для проверки срока действия.
            sql("""
                    INSERT INTO promo_codes
                      (code, discount_type, discount_value, valid_from, valid_to,
                       min_order_amount, total_usage_limit, one_per_user, incompatible_with_discounts)
                    VALUES
                      ('EXPIRED_SYS', 'PERCENT', 10,
                       NOW() - INTERVAL '2 days', NOW() - INTERVAL '1 day',
                       NULL, NULL, FALSE, FALSE),
                      ('FUTURE_SYS', 'PERCENT', 10,
                       NOW() + INTERVAL '1 day', NOW() + INTERVAL '2 days',
                       NULL, NULL, FALSE, FALSE)
                    ON CONFLICT (code) DO NOTHING
                    """);
        }

        private List<Use> uses(String code) throws IOException, InterruptedException {
            String output = sql("""
                    SELECT u.user_id, u.order_id
                    FROM promo_code_usages u
                    JOIN promo_codes p ON p.id = u.promo_code_id
                    WHERE p.code = '%s'
                    ORDER BY u.id
                    """.formatted(code));
            if (output.isBlank()) {
                return List.of();
            }
            return output.lines()
                    .map(line -> line.split("\\|", -1))
                    .map(parts -> new Use(parts[0], parts[1]))
                    .toList();
        }

        private HttpResponse<String> apply(String code, String orderId, String userId)
                throws IOException, InterruptedException {
            String body = """
                    {"userId":"%s","code":"%s"}
                    """.formatted(userId, code);
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create(url + "/api/v1/orders/" + orderId + "/promo-codes/apply"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, UTF_8))
                    .build();
            return http.send(request, HttpResponse.BodyHandlers.ofString(UTF_8));
        }

        private void waitForApi() throws InterruptedException {
            Instant deadline = Instant.now().plusSeconds(90);
            while (Instant.now().isBefore(deadline)) {
                try {
                    HttpRequest request = HttpRequest.newBuilder(
                                    URI.create(url + "/actuator/health/readiness"))
                            .timeout(Duration.ofSeconds(2))
                            .GET()
                            .build();
                    if (http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode() == 200) {
                        return;
                    }
                } catch (Exception ignored) {
                    // Стек ещё поднимается.
                }
                Thread.sleep(250);
            }
            fail("Приложение не стало доступно через nginx");
        }
    }
}
