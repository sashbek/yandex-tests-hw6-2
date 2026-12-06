package itmo.yandextests.promocodes.promo.domain;

/**
 * Ожидаемая ошибка бизнес-операции с промокодом.
 */
public class PromoException extends RuntimeException {

    private final PromoErrorCode code;

    public PromoException(PromoErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public PromoErrorCode code() {
        return code;
    }
}
