package itmo.yandextests.promocodes.promo.storage;

import itmo.yandextests.promocodes.promo.domain.Promotion;
import itmo.yandextests.promocodes.promo.domain.Usage;

/**
 * Промокод, заблокированный на время проверки и регистрации применения.
 */
public record LockedPromotion(Promotion promotion, Usage usage) {
}
