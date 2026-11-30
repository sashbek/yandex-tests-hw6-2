package itmo.yandextests.promocodes.promo.domain;

/**
 * Публичные коды ошибок сервиса и соответствующие им HTTP-статусы.
 */
public enum PromoErrorCode {
    INVALID_REQUEST(422),
    PROMO_NOT_FOUND(404),
    ORDER_NOT_FOUND(404),
    USAGE_LIMIT_REACHED(409),
    ALREADY_USED(409),
    OUTSIDE_VALIDITY_PERIOD(422),
    BELOW_MINIMUM(422),
    INCOMPATIBLE_DISCOUNT(422),
    INVALID_PROMOTION(422),
    CONTRACT_VIOLATION(502),
    PRICING_UNAVAILABLE(503),
    STORAGE_UNAVAILABLE(503),
    NOT_IMPLEMENTED(501),
    INTERNAL_ERROR(500);

    private final int httpStatus;

    PromoErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public int httpStatus() {
        return httpStatus;
    }
}
