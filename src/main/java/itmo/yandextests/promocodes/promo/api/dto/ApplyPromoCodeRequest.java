package itmo.yandextests.promocodes.promo.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Запрос на применение промокода.
 */
public record ApplyPromoCodeRequest(
        @NotBlank
        @Size(max = 128)
        @Pattern(regexp = "^[^\\x00-\\x1f\\x7f]+$")
        String code,

        @NotBlank
        @Size(max = 128)
        @Pattern(regexp = "^[^\\x00-\\x1f\\x7f]+$")
        String userId) {

    public ApplyPromoCodeRequest {
        code = code == null ? null : code.strip();
        userId = userId == null ? null : userId.strip();
    }
}
