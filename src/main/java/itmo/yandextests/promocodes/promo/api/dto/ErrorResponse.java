package itmo.yandextests.promocodes.promo.api.dto;

/**
 * Публичный формат ошибки API.
 */
public record ErrorResponse(String errorCode, String message) {
}
