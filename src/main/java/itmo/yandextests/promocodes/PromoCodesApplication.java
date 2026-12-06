package itmo.yandextests.promocodes;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Точка входа приложения Promo-codes.
 *
 * <p>На текущем этапе приложение поднимает инфраструктурный каркас, но бизнес-логика
 * применения промокодов ещё не реализована и представлена заглушками.</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class PromoCodesApplication {

    public static void main(String[] args) {
        SpringApplication.run(PromoCodesApplication.class, args);
    }
}
