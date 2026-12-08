# Promo-codes

Приложение для применения промокодов к заказам, практика Яндекс.тесты ПР6-2.

Сервис принимает запрос `POST /api/v1/orders/{orderId}/promo-codes/apply`, получает
стоимость заказа из внешнего Pricing Service, проверяет условия промокода
(срок действия, минимальная сумма, лимиты, совместимость со скидками) и
регистрирует применение в PostgreSQL.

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
