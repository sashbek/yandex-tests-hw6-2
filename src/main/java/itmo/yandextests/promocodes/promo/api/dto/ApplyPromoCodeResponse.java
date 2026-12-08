package itmo.yandextests.promocodes.promo.api.dto;

import java.math.BigDecimal;

/**
 * Успешный ответ на применение промокода.
 */
public record ApplyPromoCodeResponse(
        BigDecimal originalAmount,
        BigDecimal discountAmount,
        BigDecimal finalAmount) {
}
