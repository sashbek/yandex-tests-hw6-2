package itmo.yandextests.promocodes.promo.pricing;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки интеграции с Pricing Service.
 */
@ConfigurationProperties(prefix = "promo.pricing")
public class PricingProperties {

    private String baseUrl = "http://localhost:8081";
    private Duration timeout = Duration.ofSeconds(5);

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public void setTimeout(Duration timeout) {
        this.timeout = timeout;
    }
}
