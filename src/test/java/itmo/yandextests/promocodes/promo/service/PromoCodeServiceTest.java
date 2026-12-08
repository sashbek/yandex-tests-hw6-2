package itmo.yandextests.promocodes.promo.service;

import static java.time.temporal.ChronoUnit.DAYS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import itmo.yandextests.promocodes.promo.domain.Amounts;
import itmo.yandextests.promocodes.promo.domain.DiscountType;
import itmo.yandextests.promocodes.promo.domain.OrderPrice;
import itmo.yandextests.promocodes.promo.domain.PromoCodeEvaluator;
import itmo.yandextests.promocodes.promo.domain.PromoErrorCode;
import itmo.yandextests.promocodes.promo.domain.PromoException;
import itmo.yandextests.promocodes.promo.domain.Promotion;
import itmo.yandextests.promocodes.promo.domain.Usage;
import itmo.yandextests.promocodes.promo.pricing.PricingClient;
import itmo.yandextests.promocodes.promo.storage.LockedPromotion;
import itmo.yandextests.promocodes.promo.storage.PromoCodeRepository;

/**
 * Unit-тесты сценария применения промокода.
 */
class PromoCodeServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-15T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @ParameterizedTest(name = "лимит maxUses={0}, oncePerUser={1}")
    @MethodSource("limits")
    void refusalPreservesNextUse(Integer maxUses, boolean oncePerUser) { // U10, U11
        Promotion promotion = new Promotion(
                "WINTER",
                DiscountType.PERCENT,
                new BigDecimal("10"),
                NOW.minus(1, DAYS),
                NOW.plus(1, DAYS),
                null,
                maxUses,
                oncePerUser,
                true);

        PricingClient pricing = mock(PricingClient.class);
        when(pricing.fetchOrderPrice("first")).thenReturn(new OrderPrice(new BigDecimal("1000"), true));
        when(pricing.fetchOrderPrice("second")).thenReturn(new OrderPrice(new BigDecimal("1000"), false));

        PromoCodeRepository repository = mock(PromoCodeRepository.class);
        when(repository.lockForUpdate("WINTER", "user"))
                .thenReturn(new LockedPromotion(promotion, new Usage(0, false)));

        PromoCodeService service = new PromoCodeService(
                pricing,
                repository,
                new PromoCodeEvaluator(),
                CLOCK);

        assertThatThrownBy(() -> service.apply("WINTER", "user", "first"))
                .isInstanceOfSatisfying(PromoException.class,
                        exception -> assertThat(exception.code()).isEqualTo(PromoErrorCode.INCOMPATIBLE_DISCOUNT));
        verify(repository, never()).recordUsage(anyString(), anyString(), anyString(), any());

        Amounts result = service.apply("WINTER", "user", "second");
        assertThat(result.originalAmount()).isEqualByComparingTo("1000");
        assertThat(result.discountAmount()).isEqualByComparingTo("100");
        assertThat(result.finalAmount()).isEqualByComparingTo("900");
        verify(repository).recordUsage("WINTER", "user", "second", result);
    }

    @Test
    void expiredCodeFailsBeforeUsageIsRecorded() {
        Promotion expired = new Promotion(
                "OLD",
                DiscountType.PERCENT,
                new BigDecimal("10"),
                NOW.minus(10, DAYS),
                NOW.minus(1, DAYS),
                null,
                null,
                false,
                false);

        PricingClient pricing = mock(PricingClient.class);
        when(pricing.fetchOrderPrice("order")).thenReturn(new OrderPrice(new BigDecimal("1000"), false));

        PromoCodeRepository repository = mock(PromoCodeRepository.class);
        when(repository.lockForUpdate("OLD", "user"))
                .thenReturn(new LockedPromotion(expired, new Usage(0, false)));

        PromoCodeService service = new PromoCodeService(
                pricing,
                repository,
                new PromoCodeEvaluator(),
                CLOCK);

        assertThatThrownBy(() -> service.apply("OLD", "user", "order"))
                .isInstanceOfSatisfying(PromoException.class,
                        exception -> assertThat(exception.code())
                                .isEqualTo(PromoErrorCode.OUTSIDE_VALIDITY_PERIOD));
        verify(repository, never()).recordUsage(anyString(), anyString(), anyString(), any());
    }

    private static Stream<Arguments> limits() {
        return Stream.of(
                Arguments.of(1, false),
                Arguments.of(null, true));
    }
}
