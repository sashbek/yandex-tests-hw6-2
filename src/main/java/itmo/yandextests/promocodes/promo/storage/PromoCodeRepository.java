package itmo.yandextests.promocodes.promo.storage;

import itmo.yandextests.promocodes.promo.domain.Amounts;

/**
 * Хранилище промокодов и журнала их применений.
 */
public interface PromoCodeRepository {

    /**
     * Блокирует промокод и возвращает его правила вместе со статистикой применений.
     */
    LockedPromotion lockForUpdate(String code, String userId);

    /**
     * Регистрирует успешное применение промокода.
     */
    void recordUsage(String code, String userId, String orderId, Amounts amounts);
}
