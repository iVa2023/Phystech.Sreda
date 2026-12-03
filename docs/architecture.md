## Структура проекта

Код лежит в `src/main/java/phystechsreda`. Сначала он делится на слои, а внутри каждого слоя — на папки по разделам приложения.

| Слой | Что в нём |
|---|---|
| `controller` | экраны консоли: вывод, ввод, меню |
| `service` | правила и проверки |
| `repository` | хранение данных в PostgreSQL или в памяти |
| `model` | данные, которыми обмениваются слои |
| `exception` | `AuthException` — ошибки регистрации и входа |

| Папка внутри слоя | Раздел |
|---|---|
| `common` | общее для нескольких разделов |
| `auth` | регистрация, вход и меню разделов |
| `account` | личный кабинет: профиль, отзывы, модерация |
| `tasks` | задания |
| `goods` | барахолка |
| `events` | события |
| `moderation` | жалобы, скрытие объявлений и блокировка пользователей |

```
phystechsreda
├── Main.java
├── controller
│   ├── common     Dates, Screen, Section
│   ├── auth       ConsoleController, DefaultConsoleController
│   ├── account    DefaultHomeController, HomeController, StubHomeController
│   ├── tasks      DefaultTaskController, TaskController
│   ├── goods      GoodsController
│   ├── events     DefaultEventController
│   └── moderation ModerationActions, ModerationController
├── service
│   ├── auth       Argon2PasswordHasher, AuthService, DefaultAuthService, EmailVerifier, PasswordHasher, StubEmailVerifier
│   ├── account    AccountService, DefaultAccountService
│   ├── tasks      DefaultTaskService, TaskService
│   ├── goods      GoodsCatalog, GoodsService
│   ├── events     DefaultEventService, EventService
│   └── moderation DefaultModerationService, ModerationService
├── repository
│   ├── common     Database, InMemoryListingRepository, JdbcListingRepository, ListingRepository, PublishableListingRepository
│   ├── auth       InMemoryUserRepository, JdbcUserRepository, UserRepository
│   ├── account    AccountRepository, DealConfirmationChecker, InMemoryAccountRepository, InMemoryDealConfirmationChecker, InMemoryReviewRepository, JdbcDealConfirmationChecker, ReviewRepository
│   ├── tasks      InMemoryTasksRepository, JdbcTasksRepository
│   ├── goods      JdbcGoodsRepository, MarketplaceRepository
│   ├── events     InMemoryEventsRepository, JdbcEventsRepository
│   └── moderation ComplaintRepository, InMemoryComplaintRepository, JdbcComplaintRepository
├── model
│   ├── common     ListingStatus, SkillTag
│   ├── auth       RegistrationData, School, StoredUser, User
│   ├── account    AccountProfile, AccountStatus, ContactInfo, DormLocation, ModerationStanding, PublicAccountView, RestrictionType, Review, ReviewRole, UserRole
│   ├── tasks      TaskCategory, TaskListing
│   ├── goods      GoodListing, Marketplace
│   ├── events     EventListing
│   └── moderation Complaint, ListingKind, ModeratedListing
└── exception
    └── AuthException
```

Имя пакета повторяет путь к папке: `GoodsController` лежит в `controller/goods`, его пакет — `phystechsreda.controller.goods`. `Main` остался в корне, поэтому команда запуска не изменилась.

`InMemoryListingRepository` и `JdbcListingRepository` из `repository/common` — общие родители хранилищ заданий и событий. Наследники лежат в других папках, поэтому сами классы объявлены `public`, а методы, которые наследники переопределяют, — `protected`.

Тесты лежат в `src/test/java/phystechsreda` в тех же папках, что и проверяемые классы. Общие помощники для тестов — в `src/test/java/phystechsreda/support`.

## Модели и хранилище

### User

Публичные данные пользователя. Объект можно передавать контроллеру.

| Поле | Тип |
|---|---|
| `id` | `UUID` |
| `email` | `String` |
| `firstName` | `String` |
| `lastName` | `String` |
| `phone` | `String` |
| `school` | `School` |
| `course` | `int` |
| `emailVerified` | `boolean` |

- Поля `final`, сеттеров нет: после создания объект не меняется.
- Конструктор проверяет: `id` и `school` не `null`, почта нормализована и в домене `@phystech.edu`, имя и фамилия не пустые, телефон в формате `+7XXXXXXXXXX`, курс от 1 до 6.
- При нарушении выбрасывается `IllegalArgumentException`. Это ошибка в коде, а не пользователя: ввод проверяет сервис до создания модели.
- Пароля и хеша в классе нет.

### School

Перечисление физтех-школ. Каждое значение имеет код (`FPMI`) и название для отображения (`ФПМИ`). Код хранится в данных, название показывается пользователю.

### RegistrationData

Данные формы регистрации одним объектом: почта, пароль, имя, фамилия, телефон, школа, курс. Значения не проверяются: их проверяет сервис.

### StoredUser

Внутренняя запись аккаунта: `User` и хеш пароля. Используется сервисом и репозиторием, контроллеру не передаётся. `user` не может быть `null`, хеш не может быть пустым. `toString()` не переопределён, чтобы хеш не попал в вывод.

### UserRepository и InMemoryUserRepository

```java
public interface UserRepository {
    Optional<StoredUser> findByEmail(String normalizedEmail);

    Optional<StoredUser> findByPhone(String normalizedPhone);

    Optional<StoredUser> findById(UUID id);

    StoredUser insert(StoredUser user) throws AuthException;
}
```

`findById` нужен разделу событий, чтобы показать имя организатора.

`InMemoryUserRepository` хранит записи в двух закрытых коллекциях: по почте и по телефону.

- `findByEmail()` и `findByPhone()` выполняют точный поиск, не меняют коллекции и возвращают запись или `Optional.empty()`, никогда не `null`.
- `insert()` при занятой почте выбрасывает `AuthException(EMAIL_TAKEN)`, при занятом телефоне — `AuthException(PHONE_TAKEN)`, при занятом UUID — `IllegalArgumentException`. При ошибке коллекции не меняются.
- Оба поиска и вставка `synchronized`: проверка и вставка атомарны.
- После завершения программы данные теряются.

### JdbcUserRepository

Реализация `UserRepository` для PostgreSQL через JDBC. Работает с таблицей `users` (см. `database.md`).

- На каждый запрос открывается соединение и закрывается после него (`try` с ресурсами).
- Запросы выполняются через `PreparedStatement` с параметрами `?`, а не склейкой строк: это защищает от SQL-инъекций.
- Школа хранится кодом (`School.name()`), при чтении восстанавливается через `School.valueOf()`.
- Занятые почту и телефон проверяют ограничения `UNIQUE` в базе. Ошибку с кодом `23505` репозиторий превращает в `AuthException(EMAIL_TAKEN)` или `AuthException(PHONE_TAKEN)` по имени ограничения (`users_email_key`, `users_phone_key`), поэтому сервис работает с ней так же, как с `InMemoryUserRepository`.
- Прочие ошибки базы выбрасываются как `IllegalStateException`.

`Main` при запуске пробует подключиться к базе. Если удалось, используется `JdbcUserRepository`, иначе `InMemoryUserRepository`.

## Регистрация и вход

### AuthService

```java
public interface AuthService {
    String validateEmail(String email) throws AuthException;

    String validatePassword(String password) throws AuthException;

    String validateName(String name) throws AuthException;

    String validatePhone(String phone) throws AuthException;

    School validateSchool(School school) throws AuthException;

    int validateCourse(int course) throws AuthException;

    User register(RegistrationData data) throws AuthException;

    User login(String email, String password) throws AuthException;
}
```

Методы `validate...` проверяют одно поле и возвращают нормализованное значение либо выбрасывают `AuthException` с кодом ошибки. Контроллер вызывает их сразу после ввода каждого поля: при ошибке показывает сообщение и запрашивает поле повторно. `validateEmail` и `validatePhone` дополнительно проверяют, что почта и телефон свободны. `register` повторно проверяет все поля теми же методами, поэтому правила описаны в одном месте и не дублируются в контроллере.

Правила регистрации:

| Поле | Нормализация | Проверка | Код ошибки |
|---|---|---|---|
| почта | `strip()`, нижний регистр | `[a-z0-9._%+-]+@phystech\.edu` | `INVALID_EMAIL` |
| пароль | без изменений | длина 8–128 | `INVALID_PASSWORD` |
| имя, фамилия | `strip()` | `[A-Za-zА-Яа-яЁё-]{1,50}` | `INVALID_NAME` |
| телефон | убираются пробелы, скобки, дефисы; `8…` и `7…` → `+7…` | `\+7\d{10}` | `INVALID_PHONE` |
| школа | — | выбрана из списка | `INVALID_SCHOOL` |
| курс | — | от 1 до 6 | `INVALID_COURSE` |

Занятая почта даёт `EMAIL_TAKEN`, занятый телефон — `PHONE_TAKEN`.

Вход: по почте и паролю. Неизвестная почта и неверный пароль дают одну ошибку `INVALID_CREDENTIALS`, чтобы нельзя было узнать, какие почты зарегистрированы.

### EmailVerifier

```java
public interface EmailVerifier {
    boolean confirm(String email);
}
```

Подтверждение почты. Сейчас используется заглушка `StubEmailVerifier`, которая сразу считает почту подтверждённой. Позже её заменит реализация с отправкой письма; сервис при этом не изменится.

### Консольное меню

- Во всех меню пункт выбирается номером. `0` означает «назад»: в главном меню это выход из программы, в меню разделов — выход из аккаунта, в форме — отмена или возврат на шаг. Слово `esc` принимается как то же самое.
- Ошибка в поле показывается сразу после ввода, затем поле запрашивается снова.
- После успешного входа или регистрации открывается меню разделов: личный кабинет (`DefaultHomeController`), задания (`DefaultTaskController`), барахолка (`GoodsController`) и события (`DefaultEventController`).
- Каждый раздел реализует интерфейс `Section` с одним методом `open(User user)`. `Main` собирает названия и разделы в два массива и передаёт их в `DefaultConsoleController`, поэтому новый раздел добавляется двумя строками в `Main`.
- Перед показом меню разделов вызывается `HomeController.prepare(user)`: он создаёт профиль пользователя, если его ещё нет. Профиль нужен всем разделам, а не только кабинету.
- Если раздел бросил необработанное исключение, меню разделов показывает его текст и продолжает работу.
- Личный кабинет разбит на разделы: «Мой профиль», «Изменить профиль», «Отзывы» и «Найти пользователя». Каждое действие открывается на чистом экране, после результата программа ждёт Enter и возвращается в свой раздел.
- `Main` подключает `DefaultAccountService` с репозиториями профилей и отзывов в памяти. Для проверки завершённых заданий при доступной БД используется `JdbcDealConfirmationChecker`.
- Модератор определяется по `User.moderator()`, это колонка `users.is_moderator`. Для модератора `DefaultConsoleController` добавляет в главное меню пункт «Модерация», а `prepare` даёт профилю роль `MODERATOR`.
- Все контроллеры читают ввод и рисуют экраны через один общий `Screen`, созданный в `Main`.

### Screen

Общий класс для вывода и ввода в консоли. Хранит единственный `Scanner`.

```java
public class Screen {
    public void notice(String text);

    public void open(String title);

    public void line(String text);

    public void row(String name, String value);

    public int menu(String backTitle, String... items);

    public int choose(int max);

    public <T> T ask(String enterHint, Function<String, T> validator);

    public String read(String prompt);

    public void pause();
}
```

- `open` начинает новый экран: очищает терминал, печатает заголовок и отложенное сообщение из `notice`.
- `menu` печатает пронумерованные пункты и пункт `0`, затем ждёт номер. Возвращает номер пункта или `0`. `choose` только ждёт номер от 1 до `max`.
- `ask` задаёт вопрос: читает строку и передаёт её проверяющему методу сервиса. При ошибке печатает её текст и спрашивает снова. Возвращает `null`, если пользователь ввёл `0`.
- `read` читает одну строку. Возвращает `null` на `0`, на слово `esc` и на конец ввода, поэтому конец ввода везде работает как «назад».
- `pause` ждёт Enter, чтобы пользователь успел прочитать результат.

Терминал очищается управляющей последовательностью `ESC[H ESC[2J`. `Main` включает очистку, только если программа запущена в терминале (`System.console() != null`). Иначе экраны разделяются пустой строкой.
- Конец ввода (`Ctrl+D`) корректно завершает программу.

## Задания

### TaskService

Публикация задания (сценарий У-04) и список своих заданий (часть сценария У-25).

```java
public interface TaskService {
    void checkCanPublish(User customer);

    String validateTitle(String title);

    String validateDescription(String description);

    String validateCategory(String category);

    OffsetDateTime validateDeadline(OffsetDateTime deadline);

    TaskListing.RewardKind validateRewardKind(TaskListing.RewardKind rewardKind);

    BigDecimal validatePrice(BigDecimal price);

    List<String> validateSkills(List<String> skills);

    BigDecimal validateMinRating(BigDecimal minRating);

    TaskListing publish(User customer, TaskListing.Details details);

    List<TaskListing> findByCustomer(UUID customerId);
}
```

`checkCanPublish` проверяет предусловия публикации: почта подтверждена, публикация не ограничена модератором (`ModerationStanding.canPublish()`), указан контакт (`ContactInfo.isCompleteForDeals()`). Профиль читается из `AccountRepository`. Если пользователь ещё не открывал личный кабинет и профиля нет, действуют данные регистрации, где телефон обязателен. При нарушении выбрасывается `IllegalStateException` с текстом для пользователя.

Методы `validate...` проверяют одно поле и возвращают нормализованное значение либо выбрасывают `IllegalArgumentException` с текстом для пользователя. Контроллер вызывает их сразу после ввода каждого поля. `publish` повторно проверяет все поля теми же методами и сохраняет задание через `ListingRepository.create`; новое задание получает статус «Открыто».

| Поле | Обязательное | Проверка |
|---|---|---|
| название | да | от 1 до 200 символов |
| описание | да | не пустое |
| категория | да | одно из названий `TaskCategory` |
| срок | да | дата и время в будущем |
| вознаграждение | да | оплата, бартер или бесплатно |
| цена | нет | только для оплаты: целое число рублей больше нуля; без цены — договорная |
| описание бартера | нет | только для бартера |
| комната | нет | — |
| навыки | нет | значения из `SkillTag` |
| порог рейтинга | нет | число от 1 до 5 |

### Раздел «Задания» в консоли

`DefaultTaskController` показывает меню: все задания, найти задание, опубликовать задание и мои задания.

«Все задания» — каталог открытых заданий других пользователей. Список отдаёт `TaskService.findOpenTasks(viewerId, word, category, reward)`: без своих заданий, без скрытых модератором и без заданий заблокированных пользователей. `null` в любом фильтре значит «не важно». «Найти задание» спрашивает слово, категорию и вид вознаграждения, а потом показывает тот же список с фильтрами. В карточке задания есть «Пожаловаться», у модератора — «Скрыть объявление».

Публикация идёт по шагам, один вопрос на экран:

1. название;
2. описание;
3. категория — выбор из списка `TaskCategory`;
4. срок — «сегодня», «завтра», «через три дня», «через неделю» или своя дата. Свою дату можно ввести как `25.11` или `25.11 18:00`: без года берётся текущий год, без времени — 23:59;
5. вознаграждение — деньги с ценой, деньги с договорной ценой, бартер или бесплатно.

`0` на любом шаге возвращает на предыдущий, на первом шаге закрывает форму. Ответы хранятся в черновике (`Draft` внутри контроллера).

После пятого шага открывается экран проверки со всеми полями. Номер строки открывает её для изменения. На этом же экране заполняются необязательные поля: комната, нужные навыки (номерами из списка `SkillTag`) и минимальный рейтинг исполнителя с подсказкой о рейтинговой системе. Пункт `9` публикует задание, `0` закрывает форму без сохранения. Если сервис отклонил задание, ошибка показывается на экране проверки, черновик остаётся.

«Мои задания» показывают по две строки на задание: название, затем статус, категорию, вознаграждение и срок. Если задание скрыл модератор, третьей строкой выводится причина.

Без базы данных задания хранятся в памяти (`InMemoryTasksRepository`) до закрытия программы.

## Барахолка

`GoodsController` показывает меню из пяти пунктов: все вещи, найти вещь, добавить вещь, мои вещи, заявки и сделки. Вещи и сделки выбираются по номеру в списке, идентификаторы на экран не выводятся.

- Поиск вещей выполняет `GoodsCatalog.search(word, category, need)`: слово в названии или описании, категория и что нужно — аренда (`Offer.RENT`) или покупка (`Offer.SALE`).
- Вещь добавляется по шагам с экраном проверки, как задание. Черновик формы хранится в `ItemDraft` внутри контроллера.
- Каждое действие выполняется в одной транзакции `MarketplaceRepository.transact`: контроллер создаёт `GoodsCatalog` для текущего пользователя и вызывает его метод.
- Для меню `GoodsCatalog` отдаёт готовые списки: `catalog()` — чужие видимые вещи, `ownItems()` — свои вещи, `deals()` — заявки и сделки, где пользователь владелец или заявитель. `state(item)` возвращает состояние вещи словами, `busyDates(item)` — занятые дни аренды, `person(id)` — имя, телефон и рейтинг участника.
- На экране сделки показываются подсказка, что делать дальше, и только те действия, которые сейчас доступны этому участнику: принять или отклонить заявку, отметить залог, передачу и возврат, отменить сделку, оставить отзыв. Правила проверяет `GoodsService`.
- `GoodsService` умеет больше, чем показано в меню: обмен вещами, продление аренды, закрытие дат, отметку поломки, запросы «Ищу вещь», избранное, подписки, жалобы и модерацию. Эти методы остались в сервисе, но в меню пока не выведены.

## События

`EventService` и `DefaultEventService` отвечают за события: создание черновика, изменение, публикацию, архив, список своих событий и список ближайших. В список ближайших попадают опубликованные события, которые ещё не закончились, по порядку начала. Сервис проверяет права организатора и поля события.

`DefaultEventController` показывает четыре пункта: все события, найти событие, создать событие, мои события. Каталог и поиск используют `EventService.findUpcomingEvents(word, category, onlyFree)`.

- Событие создаётся по шагам: название, описание, категория, место, начало, длительность, стоимость участия. На экране проверки событие сохраняется черновиком или публикуется.
- Из карточки своего события доступны изменение, публикация черновика, архив и аренда вещи для события. Аренду выполняет `GoodsController.rentForEvent`: пользователь выбирает вещь из сдаваемых в аренду и срок, заявка привязывается к событию.
- Без базы данных события хранятся в памяти (`InMemoryEventsRepository`), а аренда вещей недоступна.

Даты в барахолке и событиях читает и печатает класс `Dates`: дату можно ввести как `25.11`, дату со временем — как `25.11 19:00`; без года берётся текущий год.

## Модерация

Модератор — пользователь с `User.moderator() == true`. Все его действия проверяет `ModerationService` (`DefaultModerationService`).

| Метод | Что делает |
|---|---|
| `complain(authorId, kind, listingId, reason)` | сохраняет жалобу; на своё объявление и второй раз на то же объявление жаловаться нельзя |
| `findOpenComplaints(moderatorId)` | открытые жалобы |
| `findListing(kind, listingId)` | название, описание, автор и причина скрытия объявления в виде `ModeratedListing` |
| `hide(moderatorId, kind, listingId, reason)` | скрывает объявление и закрывает жалобы на него |
| `restore(moderatorId, kind, listingId)` | возвращает объявление в каталог |
| `closeComplaints(moderatorId, listingId, resolution)` | закрывает жалобы с решением, например «Жалоба отклонена» |
| `findHidden(moderatorId)` | все скрытые задания, события и вещи |
| `findUser(moderatorId, email)`, `findUser(userId)` | поиск пользователя |
| `block(moderatorId, userId, reason)`, `unblock(moderatorId, userId)` | блокировка с причиной и разблокировка |

- `ListingKind` — вид объявления: `TASK`, `GOOD` или `EVENT`. По нему сервис выбирает хранилище.
- Задания и события скрываются через `ListingRepository.hide(id, reason)` и `restore(id)`: причина хранится в колонке `hidden_reason`. Каталоги показывают только объявления без причины.
- Вещи скрываются старым методом барахолки `GoodsService.moderate`: он ставит `moderatorHidden` и теперь сохраняет причину в `Item.hiddenReason`.
- Жалобы хранит `ComplaintRepository`: `JdbcComplaintRepository` с таблицей `complaints` или `InMemoryComplaintRepository` без базы.
- Блокировка хранится в `users` (`UserRepository.block` и `unblock`). `DefaultAuthService.login` не пускает заблокированного и показывает причину (`AuthException` с кодом `ACCOUNT_BLOCKED`). Сервисы заданий и событий не показывают объявления заблокированных, барахолка — по `users.blocked_at`.
- `ModerationController` — раздел «Модерация»: жалобы, скрытые объявления, пользователи. `ModerationActions` — пункт «Пожаловаться» или «Скрыть объявление» в карточках трёх разделов.
- Модератор не может заблокировать себя и другого модератора.

## Тесты

Тесты на JUnit 5 лежат в `src/test/java/phystechsreda` в тех же папках, что и классы. Покрытие считает плагин JaCoCo при `mvn test`, отчёт — `target/site/jacoco/index.html`. `Main` исключён из отчёта.

- `support/ConsoleTest` — родитель тестов консоли. `screen("1", "2", …)` создаёт `Screen`, который читает эти строки вместо клавиатуры, `output()` возвращает всё, что программа напечатала.
- `support/TestUsers` — готовые пользователи и модераторы с постоянными id.
- `support/TestDatabase` — подключение к тестовой базе (`docker compose --profile test up -d`, порт 5433, адрес можно сменить переменной `TEST_DB_URL`). Перед каждым тестом таблицы очищаются. Если база не запущена, тест пропускается.

