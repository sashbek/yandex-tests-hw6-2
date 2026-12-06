package itmo.yandextests.promocodes.promo.pricing;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import itmo.yandextests.promocodes.promo.domain.OrderPrice;
import itmo.yandextests.promocodes.promo.domain.PromoErrorCode;
import itmo.yandextests.promocodes.promo.domain.PromoException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Contract-тесты клиента Pricing Service.
 */
class PricingClientContractTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String ORDER = """
            {"orderId":"order-1","originalAmount":30,"discountAmount":5,"finalAmount":25,"appliedDiscounts":["SALE"]}
            """;

    private final List<String> methods = new CopyOnWriteArrayList<>();
    private final List<String> paths = new CopyOnWriteArrayList<>();

    private HttpServer server;
    private HttpPricingClient client;
    private volatile int responseStatus;
    private volatile String responseBody;
    private volatile String responseContentType;
    private volatile Duration responseDelay;

    @BeforeEach
    void startServer() throws IOException {
        responseStatus = 200;
        responseBody = ORDER;
        responseContentType = "application/json";
        responseDelay = Duration.ZERO;
        methods.clear();
        paths.clear();

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();

        PricingProperties properties = new PricingProperties();
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        properties.setTimeout(Duration.ofMillis(200));
        client = new HttpPricingClient(properties);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @ParameterizedTest
    @MethodSource("successPayloads")
    void pricingSuccessAndEmptyDiscounts(String payload, String current, boolean hasDiscount) { // C1, C2
        responseBody = payload;

        OrderPrice price = client.fetchOrderPrice("order-1");

        assertThat(price.currentAmount()).isEqualByComparingTo(current);
        assertThat(price.hasAppliedDiscount()).isEqualTo(hasDiscount);
        assertThat(methods).containsExactly("GET");
        assertThat(paths).containsExactly("/pricing/orders/order-1");
    }

    @Test
    void orderNotFound() { // C3
        responseStatus = 404;
        responseBody = "order not found";
        responseContentType = "text/plain";

        assertErrorCode(() -> client.fetchOrderPrice("order-1"), PromoErrorCode.ORDER_NOT_FOUND);
    }

    @ParameterizedTest(name = "без поля {0}")
    @MethodSource("requiredFieldPayloads")
    void requiredFields(String field, String payload) { // C4
        responseBody = payload;

        assertErrorCode(() -> client.fetchOrderPrice("order-1"), PromoErrorCode.CONTRACT_VIOLATION);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidValuePayloads")
    void invalidValues(String description, String payload) {
        responseBody = payload;

        assertErrorCode(() -> client.fetchOrderPrice("order-1"), PromoErrorCode.CONTRACT_VIOLATION);
    }

    @Test
    void nonJsonPayload() {
        responseBody = "bad json";
        responseContentType = "text/plain";

        assertErrorCode(() -> client.fetchOrderPrice("order-1"), PromoErrorCode.CONTRACT_VIOLATION);
    }

    @Test
    void callTimeout() { // C6
        responseDelay = Duration.ofMillis(500);

        assertErrorCode(() -> client.fetchOrderPrice("order-1"), PromoErrorCode.PRICING_UNAVAILABLE);
    }

    @Test
    void upstreamUnavailable() {
        responseStatus = 503;
        responseBody = "";

        assertErrorCode(() -> client.fetchOrderPrice("order-1"), PromoErrorCode.PRICING_UNAVAILABLE);
    }

    private void handle(HttpExchange exchange) throws IOException {
        methods.add(exchange.getRequestMethod());
        paths.add(exchange.getRequestURI().getPath());
        try {
            if (!responseDelay.isZero()) {
                Thread.sleep(responseDelay.toMillis());
            }
            byte[] bytes = responseBody.getBytes(UTF_8);
            exchange.getResponseHeaders().set("Content-Type", responseContentType);
            exchange.sendResponseHeaders(responseStatus, bytes.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(bytes);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (IOException ignored) {
            // Клиент мог закрыть соединение по таймауту.
        } finally {
            exchange.close();
        }
    }

    private static void assertErrorCode(
            org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
            PromoErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(PromoException.class,
                        exception -> assertThat(exception.code()).isEqualTo(expected));
    }

    private static Stream<Arguments> successPayloads() {
        return Stream.of(
                Arguments.of(ORDER, "25", true),
                Arguments.of(mutate(node -> {
                    node.putArray("appliedDiscounts");
                    node.put("discountAmount", 0);
                    node.put("finalAmount", 30);
                }), "30", false));
    }

    private static Stream<Arguments> requiredFieldPayloads() {
        return Stream.of("orderId", "originalAmount", "discountAmount", "finalAmount", "appliedDiscounts")
                .map(field -> Arguments.of(field, without(field)));
    }

    private static Stream<Arguments> invalidValuePayloads() {
        return Stream.of(
                Arguments.of("отрицательный originalAmount", mutate(node -> node.put("originalAmount", -1))),
                Arguments.of("originalAmount = boolean", mutate(node -> node.put("originalAmount", true))),
                Arguments.of("originalAmount = string", mutate(node -> node.put("originalAmount", "30"))),
                Arguments.of("originalAmount с тремя знаками", mutate(node -> node.put("originalAmount", 30.001))),
                Arguments.of("отрицательный discountAmount", mutate(node -> node.put("discountAmount", -1))),
                Arguments.of("отрицательный finalAmount", mutate(node -> node.put("finalAmount", -1))),
                Arguments.of("чужой orderId", mutate(node -> node.put("orderId", "other"))),
                Arguments.of("appliedDiscounts = false", mutate(node -> node.put("appliedDiscounts", false))),
                Arguments.of("finalAmount не сходится", mutate(node -> node.put("finalAmount", 50))));
    }

    private static String without(String field) {
        ObjectNode node = (ObjectNode) JSON.readTree(ORDER);
        node.remove(field);
        return JSON.writeValueAsString(node);
    }

    private static String mutate(Consumer<ObjectNode> mutation) {
        ObjectNode node = (ObjectNode) JSON.readTree(ORDER);
        mutation.accept(node);
        return JSON.writeValueAsString(node);
    }
}
