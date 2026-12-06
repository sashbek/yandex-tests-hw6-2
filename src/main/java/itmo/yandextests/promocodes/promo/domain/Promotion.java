package itmo.yandextests.promocodes.promo.domain;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Правила действия промокода.
 */
public record Promotion(
        String code,
        DiscountType discountType,
        BigDecimal discountValue,
        Instant validFrom,
        Instant validTo,
        BigDecimal minOrderAmount,
        Integer totalUsageLimit,
        boolean onePerUser,
        boolean incompatibleWithDiscounts) {
}
