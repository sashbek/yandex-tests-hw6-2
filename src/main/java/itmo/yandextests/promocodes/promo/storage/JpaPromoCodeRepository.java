package itmo.yandextests.promocodes.promo.storage;

import java.util.List;

import org.springframework.stereotype.Repository;

import itmo.yandextests.promocodes.promo.domain.Amounts;
import itmo.yandextests.promocodes.promo.domain.PromoErrorCode;
import itmo.yandextests.promocodes.promo.domain.PromoException;
import itmo.yandextests.promocodes.promo.domain.Promotion;
import itmo.yandextests.promocodes.promo.domain.Usage;
import itmo.yandextests.promocodes.promo.storage.entity.PromoCodeEntity;
import itmo.yandextests.promocodes.promo.storage.entity.PromoCodeUsageEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

/**
 * JPA-реализация хранилища промокодов.
 */
@Repository
public class JpaPromoCodeRepository implements PromoCodeRepository {

    private final PromoCodeEntityRepository entities;

    @PersistenceContext
    private EntityManager entityManager;

    public JpaPromoCodeRepository(PromoCodeEntityRepository entities) {
        this.entities = entities;
    }

    @Override
    public LockedPromotion lockForUpdate(String code, String userId) {
        List<PromoCodeEntity> found = entityManager.createQuery("""
                        SELECT p FROM PromoCodeEntity p
                        WHERE p.code = :code
                        """, PromoCodeEntity.class)
                .setParameter("code", code)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();

        if (found.isEmpty()) {
            throw new PromoException(PromoErrorCode.PROMO_NOT_FOUND, "Промокод не найден.");
        }

        PromoCodeEntity entity = found.getFirst();
        long total = entityManager.createQuery("""
                        SELECT COUNT(u) FROM PromoCodeUsageEntity u
                        WHERE u.promoCodeId = :promoCodeId
                        """, Long.class)
                .setParameter("promoCodeId", entity.getId())
                .getSingleResult();

        boolean byUser = entityManager.createQuery("""
                        SELECT COUNT(u) FROM PromoCodeUsageEntity u
                        WHERE u.promoCodeId = :promoCodeId AND u.userId = :userId
                        """, Long.class)
                .setParameter("promoCodeId", entity.getId())
                .setParameter("userId", userId)
                .getSingleResult() > 0;

        return new LockedPromotion(toPromotion(entity), new Usage((int) total, byUser));
    }

    @Override
    public void recordUsage(String code, String userId, String orderId, Amounts amounts) {
        PromoCodeEntity entity = entities.findByCode(code)
                .orElseThrow(() -> new PromoException(
                        PromoErrorCode.PROMO_NOT_FOUND,
                        "Промокод не найден."));

        PromoCodeUsageEntity usage = new PromoCodeUsageEntity();
        usage.setPromoCodeId(entity.getId());
        usage.setUserId(userId);
        usage.setOrderId(orderId);
        usage.setOriginalAmount(amounts.originalAmount());
        usage.setDiscountAmount(amounts.discountAmount());
        usage.setFinalAmount(amounts.finalAmount());
        entityManager.persist(usage);

        entity.setUsedCount(entity.getUsedCount() + 1);
    }

    private static Promotion toPromotion(PromoCodeEntity entity) {
        return new Promotion(
                entity.getCode(),
                entity.getDiscountType(),
                entity.getDiscountValue(),
                entity.getValidFrom(),
                entity.getValidTo(),
                entity.getMinOrderAmount(),
                entity.getTotalUsageLimit(),
                entity.isOnePerUser(),
                entity.isIncompatibleWithDiscounts());
    }
}
