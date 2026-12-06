package itmo.yandextests.promocodes.promo.domain;

import java.math.BigDecimal;

/**
 * Итоговые суммы применения промокода.
 *
 * @param originalAmount стоимость заказа до применения промокода
 * @param discountAmount размер скидки
 * @param finalAmount стоимость заказа после применения промокода
 */
public record Amounts(BigDecimal originalAmount, BigDecimal discountAmount, BigDecimal finalAmount) {

    public static Amounts empty() {
        return new Amounts(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }
}
