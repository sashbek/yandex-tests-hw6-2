package itmo.yandextests.promocodes.promo.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

import org.springframework.stereotype.Component;

/**
 * Проверка условий промокода и расчёт итоговых сумм.
 */
@Component
public class PromoCodeEvaluator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int MONEY_SCALE = 2;

    public Amounts evaluate(Promotion promotion, OrderPrice price, Usage usage, Instant now) {
        if (now.isBefore(promotion.validFrom()) || now.isAfter(promotion.validTo())) {
            throw new PromoException(
                    PromoErrorCode.OUTSIDE_VALIDITY_PERIOD,
                    "Промокод не действует в этот момент.");
        }

        BigDecimal minimum = promotion.minOrderAmount() == null
                ? BigDecimal.ZERO
                : promotion.minOrderAmount();
        if (price.currentAmount().compareTo(minimum) < 0) {
            throw new PromoException(
                    PromoErrorCode.BELOW_MINIMUM,
                    "Стоимость заказа ниже минимума промокода.");
        }

        if (promotion.incompatibleWithDiscounts() && price.hasAppliedDiscount()) {
            throw new PromoException(
                    PromoErrorCode.INCOMPATIBLE_DISCOUNT,
                    "Промокод несовместим со скидками заказа.");
        }

        if (promotion.totalUsageLimit() != null && usage.total() >= promotion.totalUsageLimit()) {
            throw new PromoException(
                    PromoErrorCode.USAGE_LIMIT_REACHED,
                    "Общий лимит применений исчерпан.");
        }

        if (promotion.onePerUser() && usage.byUser()) {
            throw new PromoException(
                    PromoErrorCode.ALREADY_USED,
                    "Пользователь уже применил этот промокод.");
        }

        BigDecimal discount = discountFor(promotion, price.currentAmount());
        return new Amounts(
                price.currentAmount(),
                discount,
                price.currentAmount().subtract(discount));
    }

    private BigDecimal discountFor(Promotion promotion, BigDecimal current) {
        BigDecimal value = promotion.discountValue();
        if (value.signum() < 0) {
            throw new PromoException(
                    PromoErrorCode.INVALID_PROMOTION,
                    "Скидка не может быть отрицательной.");
        }
        if (promotion.discountType() == DiscountType.FIXED) {
            return value.min(current);
        }
        if (promotion.discountType() != DiscountType.PERCENT) {
            throw new PromoException(
                    PromoErrorCode.INVALID_PROMOTION,
                    "Неизвестный тип скидки.");
        }
        if (value.compareTo(HUNDRED) > 0) {
            throw new PromoException(
                    PromoErrorCode.INVALID_PROMOTION,
                    "Процентная скидка не может превышать 100%.");
        }
        return current.multiply(value)
                .divide(HUNDRED, MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
