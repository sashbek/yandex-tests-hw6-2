package itmo.yandextests.promocodes.promo.domain;

import java.time.Instant;

import org.springframework.stereotype.Component;

/**
 * Проверка условий промокода и расчёт итоговых сумм.
 *
 * <p>Заглушка этапа проектирования: реализация появится после тестов U1–U11.</p>
 */
@Component
public class PromoCodeEvaluator {

    public Amounts evaluate(Promotion promotion, OrderPrice price, Usage usage, Instant now) {
        throw new UnsupportedOperationException("Расчёт скидки по промокоду ещё не реализован.");
    }
}
