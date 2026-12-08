package itmo.yandextests.promocodes.promo.pricing;

import java.math.BigDecimal;
import java.util.List;

/**
 * Ответ Pricing Service по контракту C1.
 */
public record PricingOrderResponse(
        String orderId,
        BigDecimal originalAmount,
        BigDecimal discountAmount,
        BigDecimal finalAmount,
        List<String> appliedDiscounts) {
}
