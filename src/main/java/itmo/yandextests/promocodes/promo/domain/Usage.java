package itmo.yandextests.promocodes.promo.domain;

/**
 * Накопленная статистика применений промокода.
 *
 * @param total общее количество успешных применений
 * @param byUser применял ли промокод текущий пользователь
 */
public record Usage(int total, boolean byUser) {
}
