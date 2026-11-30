package itmo.yandextests.promocodes.promo.domain;

import java.math.BigDecimal;

/**
 * Текущая стоимость заказа, полученная из Pricing Service.
 *
 * @param currentAmount стоимость с учётом уже применённых скидок
 * @param hasAppliedDiscount признак наличия действующих скидок
 */
public record OrderPrice(BigDecimal currentAmount, boolean hasAppliedDiscount) {
}
