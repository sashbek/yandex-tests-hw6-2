package itmo.yandextests.promocodes.promo.storage;

import org.springframework.stereotype.Repository;

import itmo.yandextests.promocodes.promo.domain.Amounts;

/**
 * JPA-реализация хранилища промокодов.
 *
 * <p>Заглушка этапа проектирования: блокировки и запись применений появятся после
 * тестов A1–A4 и S1–S4.</p>
 */
@Repository
public class JpaPromoCodeRepository implements PromoCodeRepository {

    private final PromoCodeEntityRepository entities;

    public JpaPromoCodeRepository(PromoCodeEntityRepository entities) {
        this.entities = entities;
    }

    @Override
    public LockedPromotion lockForUpdate(String code, String userId) {
        throw new UnsupportedOperationException("Блокировка промокода ещё не реализована: " + entities);
    }

    @Override
    public void recordUsage(String code, String userId, String orderId, Amounts amounts) {
        throw new UnsupportedOperationException("Запись применения промокода ещё не реализована.");
    }
}
