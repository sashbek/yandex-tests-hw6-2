# Локальный self-hosted GitHub Actions runner (Docker)

В этой папке лежит всё, чтобы поднять **self-hosted GitHub Actions runner как
Docker-контейнер**, подключить его к репозиторию и гонять CI из
[`.github/workflows/ci.yml`](../workflows/ci.yml) на своей машине.

Образ [`myoung34/github-runner`](https://github.com/myoung34/docker-github-actions-runner)
уже содержит `git`, Docker CLI, `docker-buildx` и `docker-compose-plugin`.
Системные тесты проекта вызывают `docker compose`, поэтому контейнер runner-а
работает с Docker-демоном **хоста** через `/var/run/docker.sock`.

---

## 1. Что нужно

- Linux-хост (или Linux-ВМ/WSL2 с Docker) с Docker Engine и Compose v2.
  Проверка: `docker version` и `docker compose version`.
- Репозиторий **приватный** или вы понимаете, что self-hosted runner выполняет
  код workflow на вашей машине.
- ~10 ГБ свободного места под образ runner-а, JDK, Maven-кеш и Docker-образы,
  которые собирают системные тесты.

## 2. Регистрация runner-а

Нужен токен, которым контейнер зарегистрируется. Два варианта.

### Вариант A — Personal Access Token (рекомендуется, не истекает через час)

1. Создайте токен: GitHub → **Settings → Developer settings → Personal access
   tokens → Tokens (classic)** со scope **`repo`**.
   (Fine-grained токену нужно право *Administration: read & write* на этот репозиторий.)
2. Положите его в `.env` как `ACCESS_TOKEN` (см. ниже). Контейнер сам получает
   короткоживущий токен регистрации при каждом старте.

### Вариант B — одноразовый токен регистрации

GitHub → репозиторий → **Settings → Actions → Runners → New self-hosted runner**
→ выберите **Linux** и скопируйте токен из строки `./config.sh --token ...`.
Он живёт около часа; положите его в `.env` как `RUNNER_TOKEN`.

## 3. Настройка

```bash
cd .github/runner
cp .env.example .env
$EDITOR .env
```

Заполните минимум:

| Переменная       | Значение                                                                 |
| ---------------- | ------------------------------------------------------------------------ |
| `REPO_URL`       | `https://github.com/<owner>/<repo>` (уже предзаполнено).                  |
| `ACCESS_TOKEN`   | PAT из варианта A (либо оставьте пустым и используйте `RUNNER_TOKEN`).    |
| `RUNNER_TOKEN`   | Одноразовый токен из варианта B (либо оставьте пустым и используйте PAT). |
| `RUNNER_WORKDIR` | **Абсолютный** путь на хосте, например `/home/alice/gh-runner-work`.      |

> **Зачем один и тот же абсолютный путь?** Системные тесты выполняют
> `docker compose -f <checkout>/compose.yaml ...`. Команду запускает runner, но
> контейнеры создаёт Docker-демон **хоста**. Docker ищет источники bind-mount-ов
> на хосте, поэтому checkout должен быть виден по *тому же абсолютному пути* на
> хосте и внутри контейнера. Поэтому `compose.yaml` монтирует
> `${RUNNER_WORKDIR}` в `${RUNNER_WORKDIR}` (1:1) и передаёт его runner-у как
> рабочий каталог.

## 4. Запуск

```bash
cd .github/runner
docker compose up -d
docker compose logs -f          # ждём "Listening for Jobs"
```

Проверка: GitHub → репозиторий → **Settings → Actions → Runners** — там должен
появиться онлайн-runner с именем `yandex-tests-local-runner` (или вашим
`RUNNER_NAME`).

## 5. Запуск CI

Workflow срабатывает на **каждый push в `dev`** и **`dev-docs-ci`** (и вручную:
**Actions → CI → Run workflow**). Джоб использует `runs-on: self-hosted`, поэтому
его подхватит этот runner.

```bash
git push origin dev-docs-ci
```

Смотреть: репозиторий → **Actions → CI → Build and test**.

---

## Как системные тесты работают внутри runner-а

- Контейнер runner-а запущен с `network_mode: host`. Системный тест публикует
  nginx на случайном порту хоста (`PROXY_HOST_PORT=0`) и затем подключается к
  `127.0.0.1:<port>`. При bridge-сети `127.0.0.1` внутри контейнера — это сам
  контейнер, а не хост, поэтому нужна host-сеть.
- `/var/run/docker.sock` смонтирован, поэтому `docker compose` внутри runner-а
  создаёт контейнеры на хосте (Docker-outside-of-Docker).
- `${RUNNER_WORKDIR}` смонтирован 1:1, поэтому bind-mount-ы из compose-файла
  системных тестов (`./nginx/...`, `./src/...`) указывают на реальные файлы на
  хосте.
- Каждый прогон системных тестов создаёт свой compose-проект
  (`promo-test-<random>`) и удаляет его через `docker compose down --volumes`,
  так что прогоны не конфликтуют.

## Если что-то пошло не так

| Симптом | Решение |
| ------- | --- |
| `permission denied while trying to connect to the Docker daemon socket` | Убедитесь, что `/var/run/docker.sock` смонтирован (он есть в `compose.yaml`) и `RUN_AS_ROOT=true`. На некоторых дистрибутивах другая группа у сокета — запуск от root это обходит. |
| Джоб висит в **Queued** | Runner офлайн или его метки не совпадают с `runs-on: self-hosted`. Смотрите `docker compose logs` и страницу Runners. |
| Системный тест не достаёт до `127.0.0.1:<port>` | Не включён `network_mode: host` или хост блокирует публикацию на loopback. |
| `... Operation not permitted` при копировании файлов | Checkout лежит на Windows/WSL 9p или SMB-монтировании. Перенесите `RUNNER_WORKDIR` на нативный Linux-путь (например, под `/home/<user>`). |
| Нужно перерегистрировать | `docker compose down`, при необходимости удалите runner в GitHub, затем `docker compose up -d`. По умолчанию контейнер дерегистрируется при остановке. |

## Остановка / удаление

```bash
cd .github/runner
docker compose down             # дерегистрирует runner в GitHub
```

Файл `.env` добавлен в `.gitignore`. Не коммитьте реальные токены.
