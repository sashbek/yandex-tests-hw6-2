package itmo.yandextests.promocodes.promo.service;

import java.time.Clock;

import org.springframework.stereotype.Service;

import itmo.yandextests.promocodes.promo.domain.Amounts;
import itmo.yandextests.promocodes.promo.domain.PromoCodeEvaluator;
import itmo.yandextests.promocodes.promo.domain.PromoErrorCode;
import itmo.yandextests.promocodes.promo.domain.PromoException;
import itmo.yandextests.promocodes.promo.pricing.PricingClient;
import itmo.yandextests.promocodes.promo.storage.PromoCodeRepository;

/**
 * Сценарий применения промокода к заказу.
 *
 * <p>Заглушка этапа проектирования: сценарий будет реализован после системных
 * тестов S1–S4.</p>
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

    public Amounts apply(String code, String userId, String orderId) {
        throw new PromoException(
                PromoErrorCode.NOT_IMPLEMENTED,
                "Применение промокода ещё не реализовано.");
    }
}
