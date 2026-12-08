# Promo-codes

Приложение для применения промокодов к заказам, практика Яндекс.тесты ПР6-2.

Сервис принимает запрос `POST /api/v1/orders/{orderId}/promo-codes/apply`, получает
стоимость заказа из внешнего Pricing Service, проверяет условия промокода
(срок действия, минимальная сумма, лимиты, совместимость со скидками) и
регистрирует применение в PostgreSQL.

## Ссылки

- Pull request #1: [Add basic architecture & tests](https://github.com/sashbek/yandex-tests-hw6-2/pull/1)
- Pull request #2: [Added docs and CI](https://github.com/sashbek/yandex-tests-hw6-2/pull/2)
- Последний коммит: [`000f115` — tests: add tests for promocode expires](https://github.com/sashbek/yandex-tests-hw6-2/commit/000f115a7b5b04346a21b5d48a017438dca83021)

### TDD-коммиты (сначала тест, затем реализация)

| Автор | Тест | Реализация |
| --- | --- | --- |
| [sashbek](https://github.com/sashbek) | [`2ac096e` — tests: add first tests for promocode elevator](https://github.com/sashbek/yandex-tests-hw6-2/commit/2ac096e0fedb8f6c43ea58881ab67da4ebc85aeb) | [`d86c019` — feat: realisation for promocode elevator](https://github.com/sashbek/yandex-tests-hw6-2/commit/d86c019571c350ac00f8703461d7d955633a09c3) |
| [Pashs-ba](https://github.com/Pashs-ba) | [`1d71e1f` — tests: more for promocodes elevator](https://github.com/sashbek/yandex-tests-hw6-2/commit/1d71e1f10a0ee9be361819c75b65f99afaf35178) | [`f6f8b37` — feat: fixed realization for promocodes elevator](https://github.com/sashbek/yandex-tests-hw6-2/commit/f6f8b377f6b951b6ddcc5431340dd909097b1f08) |
| [Pashs-ba](https://github.com/Pashs-ba) | [`f7cca34` — tests: add more tests - for api](https://github.com/sashbek/yandex-tests-hw6-2/commit/f7cca34c5211ee84a32090e6ffe197a3a202dc24) | [`8ba3ba9` — feat: realization for api tests, fixes in tests](https://github.com/sashbek/yandex-tests-hw6-2/commit/8ba3ba9be3bd2ab69e7a69572fa100a06c5d9a70) |
| [s3ne4ka](https://github.com/s3ne4ka) | [`dd0410d` — tests: contract](https://github.com/sashbek/yandex-tests-hw6-2/commit/dd0410df2bbe18617504da3c0b225196a995f6ed) | [`4f9fb5c` — feat: contract realisation](https://github.com/sashbek/yandex-tests-hw6-2/commit/4f9fb5cf76102f0d88cacae3e042d0843d2cf3e8) |
| [s3ne4ka](https://github.com/s3ne4ka) | [`c86d605` — test: system tests](https://github.com/sashbek/yandex-tests-hw6-2/commit/c86d6059a8654a63bc384d9c0b06bebdcecd6e68) | [`496fee2` — feat: realisation for system](https://github.com/sashbek/yandex-tests-hw6-2/commit/496fee2f05e89ca53aaf91b3588c1f60e22674a6) |

## Стек

- Java 21, Spring Boot 4 (Web MVC, Data JPA, Validation, Actuator)
- PostgreSQL 16 (в контейнере) / H2 (локальный профиль по умолчанию)
- Docker + Docker Compose
- JUnit 5, AssertJ, Mockito, MockMvc
- Nginx (статика и прокси в системных тестах)

## Требования

- **JDK 21** (сборка падает на более старой версии — это проверяет `maven-enforcer-plugin`).
- **Docker Engine и Docker Compose v2** — нужны для запуска приложения в контейнерах
  и для системных тестов (`PromoCodeSystemTest`).
- Доступ в интернет при первой сборке (Maven скачает зависимости и wrapper).

## Структура проекта

```
.
├── src/main/java/itmo/yandextests/promocodes/
│   ├── promo/api/        # REST-контроллер, DTO, обработчик ошибок
│   ├── promo/domain/     # правила промокода и расчёт скидки
│   ├── promo/pricing/    # HTTP-клиент Pricing Service
│   ├── promo/service/    # сценарий применения промокода
│   └── promo/storage/    # JPA-хранилище промокодов и применений
├── src/main/resources/
│   ├── application.properties          # локальный профиль (H2)
│   ├── application-postgres.properties # профиль postgres (Docker)
│   └── db/                             # схемы и демо-данные
├── src/test/java/                      # unit, API, contract и system тесты
├── .github/workflows/ci.yml            # CI на self-hosted runner
├── .github/runner/                     # запуск локального GitHub runner в Docker
├── compose.yaml                        # postgres + app + nginx
└── Dockerfile
```

## Запуск приложения

### Локально (профиль H2, без Docker)

```bash
./mvnw spring-boot:run
```

Приложение стартует на `http://localhost:8080`, схема и данные создаются в
in-memory H2 автоматически. Проверка живости: `http://localhost:8080/actuator/health`.

> Для реального применения промокода нужен Pricing Service на
> `http://localhost:8081` (см. `promo.pricing.base-url`). Без него API вернёт
> `503 PRICING_UNAVAILABLE`.

### В Docker Compose (PostgreSQL + приложение + nginx)

```bash
cp .env.example .env       # при необходимости поправьте значения
docker compose up --build
```

- `db` — PostgreSQL 16, данные в volume `db-data`.
- `app` — собранный Spring Boot JAR (профиль `postgres`).
- `proxy` — nginx, статика доступна на `http://localhost:8080`.

Остановить: `docker compose down` (с данными: `docker compose down --volumes`).

## Тесты

### Категории тестов

| Файл | Тип | Что проверяет |
| --- | --- | --- |
| `promo/domain/PromoCodeEvaluatorTest` | unit | расчёт скидки, период, минимум, лимиты |
| `promo/domain/PromoCodeExpiryTest` | unit | срок действия промокода (границы и просрочка) |
| `promo/service/PromoCodeServiceTest` | unit | сценарий применения, отказ не тратит лимит |
| `promo/api/PromoCodeApiTest` | API | MockMvc, HTTP-статусы и формат ошибок |
| `promo/pricing/PricingClientContractTest` | contract | контракт Pricing Service на локальном HTTP-сервере |
| `system/PromoCodeSystemTest` | system | полный стек nginx → app → PostgreSQL в Docker |

Unit/API/contract-тесты выполняются в одном JVM и **не требуют Docker**.
Системные тесты поднимают реальный `docker compose`-стек.

### Быстрый запуск (без Docker)

```bash
./mvnw -B test -Dtest='!PromoCodeSystemTest'
```

### Полный запуск (все тесты, нужен Docker)

```bash
./mvnw -B clean test
```

### Отдельный тест или класс

```bash
./mvnw test -Dtest=PromoCodeExpiryTest
./mvnw test -Dtest=PromoCodeEvaluatorTest#outsidePeriod
```

Отчёты Surefire лежат в `target/surefire-reports/`.

### Как работают системные тесты

`PromoCodeSystemTest` в `@BeforeAll`:

1. Собирает и поднимает изолированный стек командой
   `docker compose -f compose.yaml -f src/test/resources/system/compose.override.yaml up -d --build`
   в собственном проекте `promo-test-<random>`;
2. добавляет в БД тестовые промокоды;
3. ждёт готовности API через `GET /actuator/health/readiness`.

Тесты ходят в API через nginx, nginx проксирует на приложение, приложение — в
PostgreSQL; вместо внешнего Pricing Service поднимается лёгкий nginx со
статическими JSON-ответами (`src/test/resources/system/pricing/`). После прогона
стек удаляется: `docker compose down --volumes --remove-orphans`.

Особенности:

- нужен запущенный Docker daemon и `docker compose` (v2);
- порт nginx публикуется случайный (`PROXY_HOST_PORT=0`), поэтому тесты можно
  запускать параллельно с уже занятым `8080`;
- контейнеры и volume-ы удаляются автоматически, но образ приложения остаётся
  в кеше Docker.

### Тесты срока действия промокода

Добавлены отдельные тесты на `validFrom`/`validTo`:

- `PromoCodeExpiryTest` (unit, 5 тестов): отказ до начала и после окончания
  действия, включительность обеих границ, приоритет проверки периода над
  расчётом скидки;
- `PromoCodeServiceTest#expiredCodeFailsBeforeUsageIsRecorded` (unit): при
  просроченном промокоде применение не записывается;
- `PromoCodeApiTest#expiredCodeIsRefused` (API): HTTP `422` и код
  `OUTSIDE_VALIDITY_PERIOD`;
- `PromoCodeSystemTest#expiredAndFutureCodesAreRefusedWithoutUsage` (system):
  просроченный и ещё не начавшийся промокоды отклоняются на полном стеке, в БД
  не появляется записей об использовании.

## CI

Workflow [`.github/workflows/ci.yml`](.github/workflows/ci.yml) запускается на
**каждый push в ветки `dev` и `dev-docs-ci`** (а также вручную через
`workflow_dispatch`). Он:

1. чекаутит репозиторий;
2. ставит JDK 21 (`actions/setup-java`, Temurin) и кеширует Maven;
3. запускает `./mvnw -B clean test` — все тесты, включая системные;
4. выгружает `target/surefire-reports/` как артефакт.

Джоб выполняется на **self-hosted runner** (`runs-on: self-hosted`), потому что
системным тестам нужен Docker. Инструкция по запуску runner-а в Docker и его
подключению к репозиторию — в [`.github/runner/README.md`](.github/runner/README.md).

Коротко:

```bash
cd .github/runner
cp .env.example .env     # вписать ACCESS_TOKEN (PAT) или RUNNER_TOKEN
$EDITOR .env             # указать абсолютный RUNNER_WORKDIR
docker compose up -d
```

После регистрации runner появится в GitHub → Settings → Actions → Runners, и
push в `dev`/`dev-docs-ci` запустит CI.

## Лицензия

См. [LICENSE.txt](LICENSE.txt).
