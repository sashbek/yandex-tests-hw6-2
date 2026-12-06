package itmo.yandextests.promocodes.promo.pricing;

import itmo.yandextests.promocodes.promo.domain.OrderPrice;

/**
 * Клиент Pricing Service.
 */
public interface PricingClient {

    OrderPrice fetchOrderPrice(String orderId);
}
