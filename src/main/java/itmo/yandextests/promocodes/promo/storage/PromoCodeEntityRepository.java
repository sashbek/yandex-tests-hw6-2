package itmo.yandextests.promocodes.promo.storage;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import itmo.yandextests.promocodes.promo.storage.entity.PromoCodeEntity;

/**
 * Spring Data-репозиторий промокодов.
 */
public interface PromoCodeEntityRepository extends JpaRepository<PromoCodeEntity, Long> {

    Optional<PromoCodeEntity> findByCode(String code);
}
