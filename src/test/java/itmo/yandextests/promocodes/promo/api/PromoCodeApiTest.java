package itmo.yandextests.promocodes.promo.api;

import static java.time.temporal.ChronoUnit.DAYS;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import itmo.yandextests.promocodes.promo.domain.Amounts;
import itmo.yandextests.promocodes.promo.domain.DiscountType;
import itmo.yandextests.promocodes.promo.domain.OrderPrice;
import itmo.yandextests.promocodes.promo.domain.PromoCodeEvaluator;
import itmo.yandextests.promocodes.promo.domain.PromoErrorCode;
import itmo.yandextests.promocodes.promo.domain.PromoException;
import itmo.yandextests.promocodes.promo.domain.Promotion;
import itmo.yandextests.promocodes.promo.domain.Usage;
import itmo.yandextests.promocodes.promo.pricing.PricingClient;
import itmo.yandextests.promocodes.promo.service.PromoCodeService;
import itmo.yandextests.promocodes.promo.storage.LockedPromotion;
import itmo.yandextests.promocodes.promo.storage.PromoCodeRepository;

/**
 * API-тесты применения промокода.
 */
class PromoCodeApiTest {

    private static final Instant NOW = Instant.parse("2026-01-15T00:00:00Z");

    @Test
    void successRegistersOneUse() throws Exception { // A1
        Harness harness = new Harness();

        MockHttpServletResponse response = harness.post("order-1", "user-1", "WINTER");

        assertThat(response.getStatus()).isEqualTo(200);
        Map<String, Object> body = json(response);
        assertThat(body).containsOnlyKeys("originalAmount", "discountAmount", "finalAmount");
        assertThat(decimal(body, "originalAmount")).isEqualByComparingTo("1000");
        assertThat(decimal(body, "discountAmount")).isEqualByComparingTo("67");
        assertThat(decimal(body, "finalAmount")).isEqualByComparingTo("933");
        assertThat(harness.pricing.calls()).containsExactly("order-1");
        assertThat(harness.repository.uses()).containsExactly(new Use("user-1", "order-1"));
    }

    @Test
    void oncePerUserAppliesAcrossOrders() throws Exception { // A2
        Harness harness = new Harness(promotion("67", null, null, true));

        assertThat(harness.post("order-1", "user-1", "WINTER").getStatus()).isEqualTo(200);

        MockHttpServletResponse again = harness.post("order-2", "user-1", "WINTER");
        assertThat(again.getStatus()).isEqualTo(409);
        assertThat(errorCode(again)).isEqualTo("ALREADY_USED");
        assertThat(harness.repository.uses()).containsExactly(new Use("user-1", "order-1"));

        assertThat(harness.post("order-2", "user-2", "WINTER").getStatus()).isEqualTo(200);
    }

    @Test
    void globalLimitAppliesAcrossUsers() throws Exception { // A3
        Harness harness = new Harness(promotion("67", null, 1, false));

        assertThat(harness.post("order-1", "user-1", "WINTER").getStatus()).isEqualTo(200);

        MockHttpServletResponse again = harness.post("order-2", "user-2", "WINTER");
        assertThat(again.getStatus()).isEqualTo(409);
        assertThat(errorCode(again)).isEqualTo("USAGE_LIMIT_REACHED");
        assertThat(harness.repository.uses()).containsExactly(new Use("user-1", "order-1"));
    }

    @Test
    void underMinimumKeepsLastUseAvailable() throws Exception { // A4
        Harness harness = new Harness(promotion("67", "10", 1, false));
        harness.pricing.enqueue("9", false);
        harness.pricing.enqueue("10", false);

        MockHttpServletResponse refused = harness.post("order-1", "user-1", "WINTER");
        assertThat(refused.getStatus()).isEqualTo(422);
        assertThat(errorCode(refused)).isEqualTo("BELOW_MINIMUM");
        assertThat(harness.repository.uses()).isEmpty();

        assertThat(harness.post("order-2", "user-1", "WINTER").getStatus()).isEqualTo(200);
        assertThat(harness.repository.uses()).containsExactly(new Use("user-1", "order-2"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"userId\":\"\",\"code\":\"WINTER\"}",
            "{\"userId\":\"u\",\"code\":\" \"}",
            "{\"userId\":\"u\",\"code\":\"WINTER\",\"originalAmount\":1}"
    })
    void invalidRequestHasPublicErrorShape(String payload) throws Exception {
        Harness harness = new Harness();

        MockHttpServletResponse response = harness.postJson("o", payload);

        assertThat(response.getStatus()).isEqualTo(422);
        Map<String, Object> body = json(response);
        assertThat(body).containsOnlyKeys("errorCode", "message");
        assertThat((String) body.get("message")).isNotBlank();
        assertThat(harness.repository.uses()).isEmpty();
        assertThat(harness.pricing.calls()).isEmpty();
    }

    @Test
    void unknownCode() throws Exception {
        Harness harness = new Harness();

        MockHttpServletResponse response = harness.post("order-1", "user-1", "ABSENT");

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(errorCode(response)).isEqualTo("PROMO_NOT_FOUND");
        assertThat(harness.repository.uses()).isEmpty();
    }

    @Test
    void expiredCodeIsRefused() throws Exception { // A5
        Promotion expired = new Promotion(
                "WINTER",
                DiscountType.FIXED,
                new BigDecimal("67"),
                NOW.minus(2, DAYS),
                NOW.minus(1, DAYS),
                null,
                null,
                false,
                false);
        Harness harness = new Harness(expired);

        MockHttpServletResponse response = harness.post("order-1", "user-1", "WINTER");

        assertThat(response.getStatus()).isEqualTo(422);
        assertThat(errorCode(response)).isEqualTo("OUTSIDE_VALIDITY_PERIOD");
        assertThat(harness.repository.uses()).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> json(MockHttpServletResponse response) throws Exception {
        return JsonPath.read(response.getContentAsString(), "$");
    }

    private static BigDecimal decimal(Map<String, Object> body, String field) {
        return new BigDecimal(String.valueOf(body.get(field)));
    }

    private static String errorCode(MockHttpServletResponse response) throws Exception {
        return (String) json(response).get("errorCode");
    }

    private static Promotion promotion(String value, String minimum, Integer maxUses, boolean oncePerUser) {
        return new Promotion(
                "WINTER",
                DiscountType.FIXED,
                new BigDecimal(value),
                NOW.minus(1, DAYS),
                NOW.plus(1, DAYS),
                minimum == null ? null : new BigDecimal(minimum),
                maxUses,
                oncePerUser,
                false);
    }

    private record Use(String userId, String orderId) {
    }

    private static final class Harness {

        private final FakeRepository repository;
        private final StubPricing pricing;
        private final MockMvc mockMvc;

        private Harness() {
            this(promotion("67", null, null, false));
        }

        private Harness(Promotion promotion) {
            this.repository = new FakeRepository(promotion);
            this.pricing = new StubPricing();
            PromoCodeService service = new PromoCodeService(
                    pricing,
                    repository,
                    new PromoCodeEvaluator(),
                    Clock.fixed(NOW, ZoneOffset.UTC));

            LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
            validator.afterPropertiesSet();

            JsonMapper jsonMapper = JsonMapper.builder()
                    .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .build();

            this.mockMvc = MockMvcBuilders
                    .standaloneSetup(new PromoCodeController(service))
                    .setMessageConverters(new JacksonJsonHttpMessageConverter(jsonMapper))
                    .setControllerAdvice(new PromoCodeExceptionHandler())
                    .setValidator(validator)
                    .build();
        }

        private MockHttpServletResponse post(String orderId, String userId, String code) throws Exception {
            return postJson(orderId, """
                    {"userId":"%s","code":"%s"}
                    """.formatted(userId, code));
        }

        private MockHttpServletResponse postJson(String orderId, String payload) throws Exception {
            return mockMvc.perform(MockMvcRequestBuilders.post(
                                    "/api/v1/orders/{orderId}/promo-codes/apply", orderId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andReturn()
                    .getResponse();
        }
    }

    private static final class FakeRepository implements PromoCodeRepository {

        private final Promotion promotion;
        private final List<Use> uses = new ArrayList<>();

        private FakeRepository(Promotion promotion) {
            this.promotion = promotion;
        }

        @Override
        public LockedPromotion lockForUpdate(String code, String userId) {
            if (!promotion.code().equals(code)) {
                throw new PromoException(PromoErrorCode.PROMO_NOT_FOUND, "Промокод не найден.");
            }
            boolean byUser = uses.stream().anyMatch(use -> use.userId().equals(userId));
            return new LockedPromotion(promotion, new Usage(uses.size(), byUser));
        }

        @Override
        public void recordUsage(String code, String userId, String orderId, Amounts amounts) {
            uses.add(new Use(userId, orderId));
        }

        private List<Use> uses() {
            return List.copyOf(uses);
        }
    }

    private static final class StubPricing implements PricingClient {

        private final Deque<OrderPrice> responses = new ArrayDeque<>();
        private final List<String> calls = new ArrayList<>();
        private final OrderPrice defaultPrice = new OrderPrice(new BigDecimal("1000"), false);

        private void enqueue(String amount, boolean discounted) {
            responses.add(new OrderPrice(new BigDecimal(amount), discounted));
        }

        @Override
        public OrderPrice fetchOrderPrice(String orderId) {
            calls.add(orderId);
            return responses.isEmpty() ? defaultPrice : responses.removeFirst();
        }

        private List<String> calls() {
            return List.copyOf(calls);
        }
    }
}
