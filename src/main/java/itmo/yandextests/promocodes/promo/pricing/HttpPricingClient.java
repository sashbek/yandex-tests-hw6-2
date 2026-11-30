package itmo.yandextests.promocodes.promo.pricing;

import java.time.Duration;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import itmo.yandextests.promocodes.promo.domain.OrderPrice;

/**
 * HTTP-клиент Pricing Service.
 *
 * <p>Заглушка этапа проектирования: вызовы появятся после тестов C1–C6.</p>
 */
@Component
public class HttpPricingClient implements PricingClient {

    private final RestClient http;
    private final Duration timeout;

    public HttpPricingClient(PricingProperties properties) {
        this.http = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .build();
        this.timeout = properties.getTimeout();
    }

    @Override
    public OrderPrice fetchOrderPrice(String orderId) {
        throw new UnsupportedOperationException("Клиент Pricing Service ещё не реализован: " + http + ", " + timeout);
    }
}
