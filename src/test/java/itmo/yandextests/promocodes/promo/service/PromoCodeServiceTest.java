package itmo.yandextests.promocodes.promo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import itmo.yandextests.promocodes.promo.domain.PromoErrorCode;
import itmo.yandextests.promocodes.promo.domain.PromoException;

/**
 * Шаблонный тест этапа проектирования.
 *
 * <p>Проверяет, что контекст приложения поднимается, а сценарий применения
 * промокода пока честно сообщает о том, что не реализован.</p>
 */
@SpringBootTest
class PromoCodeServiceTest {

    @Autowired
    private PromoCodeService service;

    @Test
    void applyIsNotImplementedYet() {
        assertThat(service).isNotNull();
        assertThatThrownBy(() -> service.apply("WELCOME10", "user-1", "sale"))
                .isInstanceOfSatisfying(PromoException.class,
                        exception -> assertThat(exception.code()).isEqualTo(PromoErrorCode.NOT_IMPLEMENTED));
    }
}
