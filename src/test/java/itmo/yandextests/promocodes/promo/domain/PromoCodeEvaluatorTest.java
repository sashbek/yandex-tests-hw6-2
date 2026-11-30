package itmo.yandextests.promocodes.promo.domain;

import static java.time.temporal.ChronoUnit.DAYS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Unit-тесты правил расчёта скидки.
 *
 * <p>Перенесена первая половина unit-тестов из itmo_testing: U1–U5,
 * границы периода действия и минимальная сумма заказа.</p>
 */
class PromoCodeEvaluatorTest {

    private static final Instant NOW = Instant.parse("2026-01-15T00:00:00Z");
    private static final Promotion BASE = promotion(DiscountType.PERCENT, "15");

    private final PromoCodeEvaluator evaluator = new PromoCodeEvaluator();

    @ParameterizedTest(name = "{0} {1} от {2} -> скидка {3}, итог {4}")
    @CsvSource({
            "PERCENT, 15,  1000,  150,    850",     // U1
            "FIXED,   67,  1000,  67,     933",     // U2
            "FIXED,   500, 200,   200,    0",       // U3
            "PERCENT, 10,  25,    2.50,   22.50",
            "PERCENT, 10,  0.05,  0.01,   0.04",
            "PERCENT, 100, 0,     0,      0",
            "PERCENT, 0,   100,   0,      100",
            "PERCENT, 100, 12.34, 12.34,  0"
    })
    void discountAmounts(
            DiscountType type,
            String value,
            String total,
            String discount,
            String finalAmount) {
        Amounts result = quote(promotion(type, value), total);

        assertThat(result.originalAmount()).isEqualByComparingTo(total);
        assertThat(result.discountAmount()).isEqualByComparingTo(discount);
        assertThat(result.finalAmount()).isEqualByComparingTo(finalAmount);
    }

    @ParameterizedTest(name = "недопустимый процент {0}")
    @ValueSource(strings = {"101", "-1"})
    void invalidPercentage(String value) { // U4, U5
        assertThatThrownBy(() -> quote(promotion(DiscountType.PERCENT, value), "1000"))
                .isInstanceOfSatisfying(PromoException.class,
                        exception -> assertThat(exception.code()).isEqualTo(PromoErrorCode.INVALID_PROMOTION));
    }

    @ParameterizedTest(name = "граница периода {0}")
    @MethodSource("periodEndpoints")
    void periodIncludesBothEndpoints(Instant now) {
        Amounts result = quote(BASE, "1000", false, new Usage(0, false), now);

        assertThat(result.discountAmount()).isEqualByComparingTo("150");
    }

    @ParameterizedTest(name = "вне периода {0}")
    @MethodSource("outsidePeriod")
    void outsidePeriod(Instant now) {
        assertThatThrownBy(() -> quote(BASE, "1000", false, new Usage(0, false), now))
                .isInstanceOfSatisfying(PromoException.class,
                        exception -> assertThat(exception.code()).isEqualTo(PromoErrorCode.OUTSIDE_VALIDITY_PERIOD));
    }

    @Test
    void minimumUsesCurrentPriceAndAllowsEquality() {
        Promotion promotion = withMinimum(BASE, "10");

        assertThatThrownBy(() -> quote(promotion, "9.99"))
                .isInstanceOfSatisfying(PromoException.class,
                        exception -> assertThat(exception.code()).isEqualTo(PromoErrorCode.BELOW_MINIMUM));
        assertThat(quote(promotion, "10").discountAmount()).isEqualByComparingTo("1.50");
    }

    private static Stream<Instant> periodEndpoints() {
        return Stream.of(BASE.validFrom(), BASE.validTo());
    }

    private static Stream<Instant> outsidePeriod() {
        return Stream.of(BASE.validFrom().minusNanos(1), BASE.validTo().plusNanos(1));
    }

    private Amounts quote(Promotion promotion, String total) {
        return quote(promotion, total, false, new Usage(0, false), NOW);
    }

    private Amounts quote(Promotion promotion, String total, boolean discounted, Usage usage, Instant now) {
        return evaluator.evaluate(
                promotion,
                new OrderPrice(new BigDecimal(total), discounted),
                usage,
                now);
    }

    private static Promotion promotion(DiscountType type, String value) {
        return new Promotion(
                "WINTER",
                type,
                new BigDecimal(value),
                NOW.minus(1, DAYS),
                NOW.plus(1, DAYS),
                null,
                null,
                false,
                false);
    }

    private static Promotion withMinimum(Promotion promotion, String minimum) {
        return new Promotion(
                promotion.code(),
                promotion.discountType(),
                promotion.discountValue(),
                promotion.validFrom(),
                promotion.validTo(),
                new BigDecimal(minimum),
                promotion.totalUsageLimit(),
                promotion.onePerUser(),
                promotion.incompatibleWithDiscounts());
    }
}
