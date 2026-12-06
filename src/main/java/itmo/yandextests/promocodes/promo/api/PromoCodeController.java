package itmo.yandextests.promocodes.promo.api;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import itmo.yandextests.promocodes.promo.api.dto.ApplyPromoCodeRequest;
import itmo.yandextests.promocodes.promo.api.dto.ApplyPromoCodeResponse;
import itmo.yandextests.promocodes.promo.domain.Amounts;
import itmo.yandextests.promocodes.promo.service.PromoCodeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Публичный API применения промокодов.
 */
@RestController
@RequestMapping("/api/v1/orders")
public class PromoCodeController {

    private final PromoCodeService service;

    public PromoCodeController(PromoCodeService service) {
        this.service = service;
    }

    @PostMapping("/{orderId}/promo-codes/apply")
    public ApplyPromoCodeResponse apply(
            @PathVariable
            @Size(min = 1, max = 128)
            @Pattern(regexp = "^[^\\x00-\\x1f\\x7f]+$")
            String orderId,
            @Valid @RequestBody ApplyPromoCodeRequest request) {
        Amounts amounts = service.apply(request.code(), request.userId(), orderId);
        return new ApplyPromoCodeResponse(
                amounts.originalAmount(),
                amounts.discountAmount(),
                amounts.finalAmount());
    }
}
