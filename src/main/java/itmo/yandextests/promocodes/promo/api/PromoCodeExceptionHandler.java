package itmo.yandextests.promocodes.promo.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import itmo.yandextests.promocodes.promo.api.dto.ErrorResponse;
import itmo.yandextests.promocodes.promo.domain.PromoErrorCode;
import itmo.yandextests.promocodes.promo.domain.PromoException;

/**
 * Единый формат публичных ошибок сервиса.
 */
@RestControllerAdvice
public class PromoCodeExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(PromoCodeExceptionHandler.class);

    @ExceptionHandler(PromoException.class)
    public ResponseEntity<ErrorResponse> handlePromo(PromoException exception) {
        PromoErrorCode code = exception.code();
        return ResponseEntity.status(code.httpStatus())
                .body(new ErrorResponse(code.name(), exception.getMessage()));
    }

    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            HandlerMethodValidationException.class,
            HttpMessageNotReadableException.class
    })
    public ResponseEntity<ErrorResponse> handleInvalidRequest(Exception exception) {
        return ResponseEntity.status(PromoErrorCode.INVALID_REQUEST.httpStatus())
                .body(new ErrorResponse(
                        PromoErrorCode.INVALID_REQUEST.name(),
                        "Проверьте идентификатор заказа, userId и code."));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ErrorResponse> handleStorage(DataAccessException exception) {
        log.error("Storage failure", exception);
        return ResponseEntity.status(PromoErrorCode.STORAGE_UNAVAILABLE.httpStatus())
                .body(new ErrorResponse(
                        PromoErrorCode.STORAGE_UNAVAILABLE.name(),
                        "Хранилище промокодов недоступно."));
    }

    @ExceptionHandler(UnsupportedOperationException.class)
    public ResponseEntity<ErrorResponse> handleNotImplemented(UnsupportedOperationException exception) {
        return ResponseEntity.status(PromoErrorCode.NOT_IMPLEMENTED.httpStatus())
                .body(new ErrorResponse(
                        PromoErrorCode.NOT_IMPLEMENTED.name(),
                        exception.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception exception) {
        log.error("Unexpected failure", exception);
        return ResponseEntity.status(PromoErrorCode.INTERNAL_ERROR.httpStatus())
                .body(new ErrorResponse(
                        PromoErrorCode.INTERNAL_ERROR.name(),
                        "Внутренняя ошибка сервиса."));
    }
}
