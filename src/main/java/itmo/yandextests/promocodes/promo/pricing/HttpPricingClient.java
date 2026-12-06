package itmo.yandextests.promocodes.promo.pricing;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

import itmo.yandextests.promocodes.promo.domain.OrderPrice;
import itmo.yandextests.promocodes.promo.domain.PromoErrorCode;
import itmo.yandextests.promocodes.promo.domain.PromoException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * HTTP-клиент Pricing Service.
 */
@Component
public class HttpPricingClient implements PricingClient {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999.99");
    private static final int MONEY_SCALE = 2;

    private final HttpClient http;
    private final URI baseUri;
    private final Duration timeout;

    public HttpPricingClient(PricingProperties properties) {
        this.timeout = properties.getTimeout();
        this.http = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .build();
        this.baseUri = URI.create(stripTrailingSlash(properties.getBaseUrl()));
    }

    @Override
    public OrderPrice fetchOrderPrice(String orderId) {
        HttpRequest request = HttpRequest.newBuilder(orderUri(orderId))
                .timeout(timeout)
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException exception) {
            throw pricingUnavailable("Истёк таймаут Pricing Service.");
        } catch (IOException exception) {
            throw pricingUnavailable("Pricing Service недоступен.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw pricingUnavailable("Pricing Service недоступен.");
        }

        int status = response.statusCode();
        if (status == 404) {
            throw new PromoException(PromoErrorCode.ORDER_NOT_FOUND, "Заказ не найден.");
        }
        if (status >= 500) {
            throw pricingUnavailable("Pricing Service недоступен.");
        }
        if (status != 200) {
            throw contractViolation();
        }

        return parse(orderId, response.body());
    }

    private OrderPrice parse(String orderId, String body) {
        JsonNode data;
        try {
            data = JSON.readTree(body);
        } catch (RuntimeException exception) {
            throw contractViolation();
        }
        if (data == null || !data.isObject()) {
            throw contractViolation();
        }

        JsonNode orderIdNode = data.get("orderId");
        if (orderIdNode == null || !orderIdNode.isTextual() || !orderIdNode.textValue().equals(orderId)) {
            throw contractViolation();
        }

        BigDecimal original = money(data.get("originalAmount"));
        BigDecimal discount = money(data.get("discountAmount"));
        BigDecimal current = money(data.get("finalAmount"));

        JsonNode discounts = data.get("appliedDiscounts");
        if (discounts == null || !discounts.isArray()) {
            throw contractViolation();
        }
        if (original.subtract(discount).compareTo(current) != 0) {
            throw contractViolation();
        }

        if (data.has("currentAmount") && money(data.get("currentAmount")).compareTo(current) != 0) {
            throw contractViolation();
        }
        if (data.has("hasAppliedDiscount")) {
            JsonNode hasDiscount = data.get("hasAppliedDiscount");
            if (!hasDiscount.isBoolean() || hasDiscount.booleanValue() != !discounts.isEmpty()) {
                throw contractViolation();
            }
        }

        return new OrderPrice(current, !discounts.isEmpty());
    }

    private static BigDecimal money(JsonNode value) {
        if (value == null || !value.isNumber()) {
            throw contractViolation();
        }

        BigDecimal amount = value.decimalValue();
        if (amount.compareTo(BigDecimal.ZERO) < 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            throw contractViolation();
        }

        BigDecimal rounded = amount.setScale(MONEY_SCALE, RoundingMode.HALF_EVEN);
        if (amount.compareTo(rounded) != 0) {
            throw contractViolation();
        }
        return rounded;
    }

    private URI orderUri(String orderId) {
        return URI.create(baseUri + "/pricing/orders/"
                + UriUtils.encodePathSegment(orderId, StandardCharsets.UTF_8));
    }

    private static String stripTrailingSlash(String baseUrl) {
        String result = baseUrl;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private static PromoException contractViolation() {
        return new PromoException(
                PromoErrorCode.CONTRACT_VIOLATION,
                "Ответ Pricing Service нарушает денежный контракт.");
    }

    private static PromoException pricingUnavailable(String message) {
        return new PromoException(PromoErrorCode.PRICING_UNAVAILABLE, message);
    }
}
