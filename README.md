# ua.mappers — база та сайт українських мапперів osu!

Проєкт збирає дані українських мапперів гри osu! (профілі, карти, складності), зберігає їх у PostgreSQL
з **історією змін** і показує на сайті: таблиця спільноти з пошуком, сторінка мапера зі статистикою й аналітикою, рейтинги.

```
 osu! API v2 ──► backend (Java: sync) ──► PostgreSQL ◄── backend (Java: serve, REST API) ◄── frontend (Vue)
                 заповнює та оновлює БД      база даних        читає БД, віддає JSON            сайт
```

## Швидкий старт через Docker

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
