package itmo.yandextests.promocodes.promo.service;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import itmo.yandextests.promocodes.promo.domain.Amounts;
import itmo.yandextests.promocodes.promo.domain.OrderPrice;
import itmo.yandextests.promocodes.promo.domain.PromoCodeEvaluator;
import itmo.yandextests.promocodes.promo.pricing.PricingClient;
import itmo.yandextests.promocodes.promo.storage.LockedPromotion;
import itmo.yandextests.promocodes.promo.storage.PromoCodeRepository;

/**
 * Сценарий применения промокода к заказу.
 */
@Service
public class PromoCodeService {

    private final PricingClient pricingClient;
    private final PromoCodeRepository repository;
    private final PromoCodeEvaluator evaluator;
    private final Clock clock;

    public PromoCodeService(
            PricingClient pricingClient,
            PromoCodeRepository repository,
            PromoCodeEvaluator evaluator,
            Clock clock) {
        this.pricingClient = pricingClient;
        this.repository = repository;
        this.evaluator = evaluator;
        this.clock = clock;
    }

    @Transactional
    public Amounts apply(String code, String userId, String orderId) {
        OrderPrice price = pricingClient.fetchOrderPrice(orderId);
        LockedPromotion locked = repository.lockForUpdate(code, userId);
        Amounts amounts = evaluator.evaluate(locked.promotion(), price, locked.usage(), clock.instant());
        repository.recordUsage(code, userId, orderId, amounts);
        return amounts;
    }
}
