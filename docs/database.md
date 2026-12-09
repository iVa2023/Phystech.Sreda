# Схема базы данных

Единый файл `db/schema.sql` создаёт восемь таблиц, типы PostgreSQL `ENUM`, связи, проверки и индексы. `docker-compose.yml` подключает файл как `/docker-entrypoint-initdb.d/schema.sql`. Образ PostgreSQL выполняет его при первой инициализации пустого каталога данных. Следом так же выполняется `db/test_users.sql` с тестовыми данными: 20 пользователей с профилями, 39 заданий, 25 вещей с 20 заявками и сделками, 20 запросов «Ищу вещь», 23 события с 39 записями, 26 отзывов, 5 жалоб и 64 уведомления. Профили, данные барахолки и запросы «Ищу вещь» записаны в `users.profile`, `goods.marketplace` и `users.marketplace` в том же виде, в каком их сохраняет программа.

## Запуск

Из корня проекта:

```bash
docker compose up -d
```

В Compose используются PostgreSQL 17, база и пользователь `sreda`, пароль `sreda` и порт `5432`. Данные лежат в томе `pgdata`. При повторном запуске с существующим томом схема и записи берутся из тома. Базу, созданную до появления барахолки, можно обновить командой из README. Для более старой схемы потребуется создать базу заново.

Приложение берёт параметры соединения из `DB_URL`, `DB_USER` и `DB_PASSWORD`. Без этих переменных оно использует параметры Compose. При недоступности базы с настройками по умолчанию аккаунты хранятся в памяти до завершения процесса. Если явно задан `DB_URL` и соединение не удалось, запуск завершается ошибкой.

## Таблицы и связи

| Таблица | Назначение | Связи |
|---|---|---|
| `users` | Аккаунты с единым полем `name`, почтой `@phystech.edu`, хешем пароля, телефоном, профилем и сведениями о блокировке. Профиль личного кабинета лежит в `profile` (`JSONB`). | `blocked_by` при блокировке ссылается на `users.id`. |
| `goods` | Объявления барахолки с категорией, состоянием товара, ценой и статусом. | `seller_id` ссылается на `users.id`. |
| `events` | События с категорией, местом, временем начала, необязательным временем окончания и необязательным числом мест `capacity` (больше нуля, `NULL` — без ограничений). Если заполнена `cancel_reason`, событие отменено, это причина, а статус — `ARCHIVED`. | `organizer_id` ссылается на `users.id`. |
| `event_registrations` | Записи на события: кто и когда записался. Первичный ключ (`event_id`, `user_id`) не даёт записаться дважды. Первые `capacity` записей по `created_at` — участники, остальные — лист ожидания. | `event_id` ссылается на `events.id`, при удалении события записи удаляются. `user_id` ссылается на `users.id`. |
| `complaints` | Жалобы на задания, вещи и события: что за объявление, кто пожаловался, причина и решение модератора. | `author_id` и `moderator_id` ссылаются на `users.id`. `listing_id` — id задания, вещи или события, вид указан в `listing_kind`. |
| `tasks` | Задания с категорией, сроком, вознаграждением, статусом, данными о сдаче и завершении и открытым спором: кто его открыл (`dispute_opened_by`) и почему (`dispute_reason`). | `customer_id`, необязательные `assignee_id` и `dispute_opened_by` ссылаются на `users.id`. |
| `reviews` | Отзывы участников завершённых заданий и прошедших событий: автор, получатель, роль получателя, оценка 1–5, комментарий и отметки о просьбе удалить отзыв. Один автор оставляет один отзыв на задание или событие. | `author_id` и `target_user_id` ссылаются на `users.id`. `deal_id` — id задания или события. |
| `notifications` | Уведомления всех разделов: кому, текст, время и отметка «прочитано». | `user_id` ссылается на `users.id`, при удалении пользователя его уведомления удаляются. |

Все таблицы, кроме `event_registrations`, используют UUID как первичный ключ. В `tasks`, `events` и `goods` есть колонка `hidden_reason`: если в ней текст, объявление скрыл модератор, и это причина. Вещи барахолки на деле скрываются через `goods.marketplace`, колонку `goods.hidden_reason` читает только неподключённый `JdbcGoodsRepository`.

Модератор отмечен колонкой `users.is_moderator`. Блокировка хранится в `users.blocked_at`, `blocked_by` и `block_reason`.

Колонка `users.profile` хранит профиль личного кабинета одним JSON: имя, почта профиля, контакты, общежитие и комната, навыки и описание, роли, статус и ограничения от модератора, токены доверия. Пока пользователь ни разу не входил, в ней `NULL`, профиль создаётся при первом входе. Старые колонки `users.skills`, `skills_description` и `room` приложение не использует.

Колонки `hidden_reason`, `events.capacity`, `events.cancel_reason`, `users.profile`, `tasks.dispute_opened_by` и `tasks.dispute_reason`, таблицы `complaints`, `event_registrations`, `reviews` и `notifications` добавляются в конце `schema.sql` командами `ADD COLUMN IF NOT EXISTS` и `CREATE TABLE IF NOT EXISTS`, поэтому старую базу можно обновить командой из README без потери данных.

Там же заменяется проверка `tasks_review_timestamp_check` (`DROP CONSTRAINT IF EXISTS`, затем `ADD CONSTRAINT`). Раньше она требовала `submitted_at` для статусов `IN_REVIEW`, `DISPUTED` и `COMPLETED`. Теперь только для `IN_REVIEW`: заказчик может открыть спор о срыве срока, когда работа ещё не сдана, а модератор может засчитать такое задание выполненным. Новая проверка мягче старой, поэтому существующие строки ей подходят.

В `tasks` есть массивы `JSONB` для откликов, приглашений, отзывов, истории и уведомлений. Используются `applications` и `invitations`. Каждый отклик — объект `{"userId": "…", "message": "…"}`, пустое сообщение — пустая строка. Приглашение — строка с id приглашённого пользователя. Отзывы хранятся не в `tasks.reviews`, а в отдельной таблице `reviews`, уведомления — в таблице `notifications`. Колонки `submitted_at` и `completed_at` заполняет `JdbcTasksRepository.changeStatus` при переходе в `IN_REVIEW` и `COMPLETED`. По `submitted_at` задание на проверке завершается само через 3 дня. `dispute_opened_by` и `dispute_reason` заполняет `JdbcTasksRepository.openDispute`, а любая следующая смена статуса их очищает.

| Тип | Где используется | Значения |
|---|---|---|
| `listing_status` | `goods.status`, `events.status` | `DRAFT`, `PUBLISHED`, `ARCHIVED` |
| `task_status` | `tasks.status` | `OPEN`, `REOPENED`, `IN_PROGRESS`, `IN_REVIEW`, `REWORK`, `DISPUTED`, `COMPLETED`, `CANCELLED` |
| `task_reward_kind` | `tasks.reward_kind` | `PAID`, `BARTER`, `FREE` |

## Использование из Java

Барахолка сохраняет календарь, заявки, отметки передачи, отзывы и споры в
`goods.marketplace`. В `users.marketplace` хранятся запросы «Ищу вещь» и блокировки барахолки. Основные поля карточки и её владелец
по-прежнему берутся из колонок `goods`. Операции барахолки выполняются через
`MarketplaceRepository`. Обе вещи при обмене меняются в одной транзакции, в ней же
уведомления участников записываются в таблицу `notifications`. Эта реализация рассчитана на небольшой каталог общежития:
на время операции загружаются данные барахолки и сериализуются изменения в таблицах
`goods` и `users`. Порядок обновления существующей базы приведён в README.

`Main` настраивает JDBC-соединения и подключает `JdbcUserRepository` для регистрации и входа. Если в базе не хватает таблиц `complaints`, `event_registrations`, `reviews` или `notifications`, колонок `tasks.hidden_reason`, `tasks.dispute_reason`, `events.capacity`, `events.cancel_reason` или `users.profile`, `Main` считает базу устаревшей и работает в памяти, пока её не обновят. `JdbcAccountRepository` читает и записывает `users.profile`. `JdbcUserRepository` читает и записывает `users`. `JdbcEventsRepository` и `JdbcTasksRepository` работают с таблицами `events` и `tasks` через общую реализацию `JdbcListingRepository`. `JdbcEventRegistrationRepository` работает с `event_registrations`, `JdbcReviewRepository` — с `reviews`. `JdbcGoodsRepository` сейчас не подключён: с таблицей `goods` работает `MarketplaceRepository`. Запросы к данным описаны в самих Java-репозиториях. SQL-файл отвечает за начальное создание структуры при запуске PostgreSQL.
