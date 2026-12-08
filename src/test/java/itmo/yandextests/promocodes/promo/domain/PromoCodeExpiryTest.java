package itmo.yandextests.promocodes.promo.domain;

import static java.time.temporal.ChronoUnit.DAYS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

/**
 * Unit-тесты срока действия промокода.
 *
 * <p>Проверяют, что промокод действует только внутри интервала
 * {@code [validFrom, validTo]} (обе границы включительно) и что проверка
 * периода срабатывает раньше остальных правил расчёта скидки.</p>
 */
class PromoCodeExpiryTest {

    private static final Instant VALID_FROM = Instant.parse("2026-03-01T00:00:00Z");
    private static final Instant VALID_TO = Instant.parse("2026-03-31T23:59:59Z");

    private final PromoCodeEvaluator evaluator = new PromoCodeEvaluator();

    @Test
    void rejectsCodeBeforeValidityStart() {
        assertOutside(VALID_FROM.minusNanos(1));
        assertOutside(VALID_FROM.minus(10, DAYS));
    }

    @Test
    void rejectsCodeAfterValidityEnd() {
        assertOutside(VALID_TO.plusNanos(1));
        assertOutside(VALID_TO.plus(10, DAYS));
    }

    @Test
    void acceptsCodeExactlyAtValidityStart() {
        assertThat(discountAt(VALID_FROM)).isEqualByComparingTo("100");
    }

    @Test
    void acceptsCodeExactlyAtValidityEnd() {
        assertThat(discountAt(VALID_TO)).isEqualByComparingTo("100");
    }

    @Test
    void periodCheckPrecedesDiscountValidation() {
        Promotion invalidExpired = new Promotion(
                "OLD",
                DiscountType.PERCENT,
                new BigDecimal("150"), // некорректная скидка: > 100%
                VALID_FROM,
                VALID_TO,
                null,
                null,
                false,
                false);

        assertThatThrownBy(() -> evaluator.evaluate(
                invalidExpired,
                new OrderPrice(new BigDecimal("1000"), false),
                new Usage(0, false),
                VALID_TO.plusNanos(1)))
                .isInstanceOfSatisfying(PromoException.class,
                        exception -> assertThat(exception.code())
                                .isEqualTo(PromoErrorCode.OUTSIDE_VALIDITY_PERIOD));
    }

    private BigDecimal discountAt(Instant now) {
        Amounts amounts = evaluator.evaluate(
                promotion(),
                new OrderPrice(new BigDecimal("1000"), false),
                new Usage(0, false),
                now);
        return amounts.discountAmount();
    }

    private void assertOutside(Instant now) {
        assertThatThrownBy(() -> evaluator.evaluate(
                promotion(),
                new OrderPrice(new BigDecimal("1000"), false),
                new Usage(0, false),
                now))
                .isInstanceOfSatisfying(PromoException.class,
                        exception -> assertThat(exception.code())
                                .isEqualTo(PromoErrorCode.OUTSIDE_VALIDITY_PERIOD));
    }

    private static Promotion promotion() {
        return new Promotion(
                "SPRING",
                DiscountType.PERCENT,
                new BigDecimal("10"),
                VALID_FROM,
                VALID_TO,
                null,
                null,
                false,
                false);
    }
}
