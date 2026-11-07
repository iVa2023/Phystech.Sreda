# Схема базы данных

Пользователи хранятся в PostgreSQL. Таблица `users` создаётся скриптом `db/schema.sql`, остальные таблицы описаны для следующих этапов.

## Запуск базы

База запускается в Docker из `docker-compose.yml` в корне проекта:

```
docker compose up -d
```

- Образ `postgres:17`, база `sreda`, пользователь `sreda`, пароль `sreda`, порт `5432`.
- При первом запуске Postgres выполняет `db/schema.sql` и создаёт таблицы.
- Данные хранятся в томе `pgdata` и не пропадают при перезапуске контейнера.
- Скрипт выполняется только при создании тома. После изменения схемы базу нужно пересоздать: `docker compose down -v` (удаляет все данные), затем `docker compose up -d`.
- Остановить базу: `docker compose stop`.

Программа берёт настройки подключения из переменных окружения `DB_URL`, `DB_USER`, `DB_PASSWORD`, а если они не заданы — значения выше. Если база недоступна, программа пишет об этом и хранит аккаунты в памяти до закрытия.

## Обзор

| Таблица | Назначение | Этап |
|---|---|---|
| `users` | Пользователи | Данные текущих Java-моделей |
| `categories` | Категории публикаций | Следующий этап |
| `publications` | Общие данные вещей, услуг и событий | Следующий этап |
| `goods_details` | Детали товара барахолки | Следующий этап |
| `service_details` | Детали услуги | Следующий этап |
| `event_details` | Детали события | Следующий этап |

## Связи

```
users 1 ──── 0..N publications
categories 1 ──── 0..N publications
publications 1 ──── 0..1 goods_details
publications 1 ──── 0..1 service_details
publications 1 ──── 0..1 event_details
```

- Один пользователь может создать много публикаций.
- В одной категории может быть много публикаций.
- У каждой публикации ровно одна запись деталей, и она соответствует её `kind`: `GOODS` → `goods_details`, `SERVICE` → `service_details`, `EVENT` → `event_details`.

## Общие и специфичные поля публикаций

Поля, которые есть у любой публикации, хранятся в `publications`: автор, категория, вид, заголовок, описание, цена, статус, дата создания. Поля, которые есть только у одного вида, вынесены в таблицы деталей. Первичный ключ таблицы деталей одновременно ссылается на `publications.id`.

| Поле | Товары | Услуги | События |
|---|---|---|---|
| автор, категория, заголовок, описание, цена, статус, дата создания | общие | общие | общие |
| состояние товара | да | нет | нет |
| модель оплаты, длительность | нет | да | нет |
| начало, окончание, место | нет | нет | да |

## Таблица `users`

| Поле | Тип | Обязательное | Ограничения |
|---|---|---|---|
| `id` | UUID | да | PK |
| `email` | VARCHAR(254) | да | UNIQUE, в нижнем регистре, домен `@phystech.edu` |
| `password_hash` | TEXT | да | хеш Argon2id с солью и параметрами, не исходный пароль |
| `first_name` | VARCHAR(50) | да | буквы и дефис |
| `last_name` | VARCHAR(50) | да | буквы и дефис |
| `phone` | VARCHAR(12) | да | UNIQUE, формат `+7XXXXXXXXXX` |
| `school` | VARCHAR(10) | да | код физтех-школы: `FPMI`, `LFI`, `FRKT`, `FAKT`, `FEFM`, `FBMF`, `VSHPI`, `VSHM`, `SHIR`, `KNT`, `FBVT`, `PISH_FALT`, `VSHSI` |
| `course` | SMALLINT | да | от 1 до 6 |
| `email_verified` | BOOLEAN | да | подтверждена ли почта |

Поля соответствуют текущим классам `User` и `StoredUser`. Уникальность `email` и `phone` в БД заменит проверки, которые сейчас выполняет `InMemoryUserRepository.insert()`. В `school` хранится код из перечисления `School`; русское название (`ФПМИ`, `ЛФИ`…) показывается только в интерфейсе.

## Таблица `categories`

| Поле | Тип | Обязательное | Ограничения |
|---|---|---|---|
| `id` | UUID | да | PK |
| `name` | VARCHAR(100) | да | UNIQUE |

## Таблица `publications`

| Поле | Тип | Обязательное | Ограничения |
|---|---|---|---|
| `id` | UUID | да | PK |
| `author_id` | UUID | да | FK → `users.id` |
| `category_id` | UUID | да | FK → `categories.id` |
| `kind` | ENUM | да | `GOODS`, `SERVICE`, `EVENT` |
| `title` | VARCHAR(200) | да | |
| `description` | TEXT | да | |
| `price` | DECIMAL(12,2) | нет | в рублях, не меньше 0; NULL — по договорённости |
| `status` | ENUM | да | `DRAFT`, `PUBLISHED`, `ARCHIVED` |
| `created_at` | TIMESTAMP | да | |

## Таблица `goods_details`

| Поле | Тип | Обязательное | Ограничения |
|---|---|---|---|
| `publication_id` | UUID | да | PK, FK → `publications.id` |
| `condition` | VARCHAR(30) | да | |

## Таблица `service_details`

| Поле | Тип | Обязательное | Ограничения |
|---|---|---|---|
| `publication_id` | UUID | да | PK, FK → `publications.id` |
| `pricing_model` | VARCHAR(30) | да | |
| `duration_minutes` | INTEGER | нет | больше 0 |

## Таблица `event_details`

| Поле | Тип | Обязательное | Ограничения |
|---|---|---|---|
| `publication_id` | UUID | да | PK, FK → `publications.id` |
| `starts_at` | TIMESTAMP | да | |
| `ends_at` | TIMESTAMP | нет | не раньше `starts_at` |
| `location` | VARCHAR(250) | да | |
