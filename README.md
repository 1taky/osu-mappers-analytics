# ua.mappers — база та сайт українських мапперів osu!

Курсова робота з баз даних. Проєкт збирає дані українських мапперів гри osu! (профілі, карти, складності), зберігає їх у PostgreSQL
з **історією змін** і показує на сайті: таблиця спільноти з пошуком, сторінка мапера зі статистикою й аналітикою, рейтинги.

```
 osu! API v2 ──► backend (Java: sync) ──► PostgreSQL ◄── backend (Java: serve, REST API) ◄── frontend (Vue)
                 заповнює та оновлює БД      база даних        читає БД, віддає JSON            сайт
```

| Папка | Що там | Документація |
|---|---|---|
| [`docker-compose.yml`](docker-compose.yml) | запуск усього проєкту (база + бекенд + сайт) | розділ «Docker» нижче |
| [`database/`](database/) | SQL: запити, оптимізація, роль лише для читання, відновлення дампа | [docs/DB.md](docs/DB.md), [docs/OPTIMIZATION.md](docs/OPTIMIZATION.md) |
| [`backend/`](backend/) | Java 21: завантажувач osu! → PostgreSQL (`all`, `refresh`) та REST API (`serve`) | [backend/README.md](backend/README.md), [docs/API.md](docs/API.md) |
| [`frontend/`](frontend/) | Vue 3 + TypeScript + Tailwind + axios, Bun | [frontend/README.md](frontend/README.md) |
| [`docs/`](docs/) | розподіл ролей, БД (ER), API, оптимізація | [docs/ROLES.md](docs/ROLES.md) |

**Хто що робить** — [docs/ROLES.md](docs/ROLES.md).

**Усе про проєкт одним файлом** (що де лежить, як працює база, індекси, тригери, API, сайт, перевірки) — [docs/PROJECT_OVERVIEW.md](docs/PROJECT_OVERVIEW.md).

**Як захищати курсову** (текст виступу, команди для запуску тестів на захисті, питання викладача й відповіді) — [docs/DEFENSE.md](docs/DEFENSE.md).

**Як працює додаток і аналітика простою мовою** — [docs/HOW_APP_WORKS.md](docs/HOW_APP_WORKS.md).

**Уся частина БД покроково** (що парсимо, в які таблиці, які Java-методи й запити, CTE, віконні функції, індекси) — [docs/DB_DETAILED.md](docs/DB_DETAILED.md).

**Готовий текст доповіді для студентки, яка показує презентацію** — [docs/STUDENT_SCRIPT.md](docs/STUDENT_SCRIPT.md).

## Швидкий старт через Docker (рекомендовано)

Потрібен лише **Docker Desktop** (Windows/macOS) або Docker Engine + Compose (Linux). Java, Maven, Bun і PostgreSQL ставити не треба.

```bash
cp .env.example .env                 # (Windows: copy .env.example .env) пароль БД можна не змінювати
# покладіть файл дампа course_work_db у папку dump/
docker compose up --build            # перший запуск: збірка образів + відновлення дампа, ≈5-10 хв
```

Далі відкрийте:

| Що | Адреса |
|---|---|
| **Сайт** | http://localhost:8081 |
| API (для перевірки) | http://localhost:8080/api/health |
| База для DBeaver/psql | `localhost:5433`, користувач `postgres`, пароль з `.env`, БД `uamappers` |

Дамп відновлюється **лише при першому запуску** (поки немає тому `pgdata`). У логах `db` має з'явитись `>>> Готово. Маперів у базі: 4757`.

| Задача | Команда |
|---|---|
| Запустити у фоні / зупинити | `docker compose up -d` / `docker compose down` |
| Логи | `docker compose logs -f backend` |
| Почати з чистої бази (знову відновити дамп) | `docker compose down -v && docker compose up --build` |
| Оновити дані з osu! (потрібні `OSU_*` у `.env`) | `docker compose run --rm backend refresh` |
| Пересібрати після змін у коді | `docker compose up --build` |
| Консоль бази | `docker compose exec db psql -U postgres uamappers` |

> Сайт у Docker віддає nginx і сам проксує `/api` на бекенд, тому `.env` фронтенда та CORS не потрібні.
> Для розробки фронтенду з гарячим перезавантаженням (Bun) див. [frontend/README.md](frontend/README.md).

## Без Docker (вручну)

Потрібно: PostgreSQL 18 (клієнт `pg_restore` версії 18), JDK 21 + Maven, Bun.

**1. База даних** — відновити дамп `course_work_db`:
```bash
createdb uamappers
pg_restore --no-owner -d uamappers course_work_db
psql -d uamappers -c "select count(*) from osu_users"        # ≈ 4757
```

**2. Бекенд (API для сайту):**
```bash
cd backend
mvn package                                                   # -> target/osu-sync.jar
export DB_URL=jdbc:postgresql://localhost:5432/uamappers DB_USER=postgres DB_PASSWORD=ваш_пароль
java -jar target/osu-sync.jar serve                           # http://localhost:8080/api/health
```

**3. Фронтенд:**
```bash
cd frontend
cp .env.example .env
bun install
bun run dev                                                   # http://localhost:5173
```

**4. (за потреби) Оновити дані з osu!** — потрібен OAuth-застосунок на osu.ppy.sh (Налаштування → OAuth):
```bash
export OSU_CLIENT_ID=... OSU_CLIENT_SECRET=...
java -jar backend/target/osu-sync.jar refresh                 # оновлює всіх і дописує знімок в історію
```
Запускайте `refresh` за розкладом (раз на добу / тиждень) — так накопичується історія для графіків і рейтингу приросту.

## Що перевірено, а що ні

Перевірено на реальних даних з дампа (відновлено в тестовий PostgreSQL 16): усі SQL-запити API та їх відповіді, обробка помилок,
пошук (включно зі спецсимволами), оптимізація індексів; клієнт `frontend/src/api` проганяли проти працюючого API — форма відповідей
збігається з TypeScript-типами; `tsc` проходить на скриптах компонентів.

**Ще не запускалось (у середовищі розробки не було мережі і демона Docker):** `docker compose up` (перевірено лише синтаксис `docker-compose.yml` і скрипту відновлення), `mvn package` з драйвером PostgreSQL (клас `JdbcDao`), `bun install` /
`bun run dev` (візуальний вигляд сайту, шаблони `.vue`), реальні виклики osu! API. Тому при першому запуску можливі дрібні правки —
починайте з `bun run typecheck` у `frontend/` і `curl localhost:8080/api/health`.
