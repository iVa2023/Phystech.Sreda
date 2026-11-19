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

    StoredUser insert(StoredUser user) throws AuthException;
}
```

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
- После успешного входа или регистрации открывается меню разделов: личный кабинет (`DefaultHomeController`), задания (`DefaultTaskController`), барахолка (`GoodsController`), события (`MarketplaceController`) и оборудование для своего события (`GoodsController.fromEvent`).
- Каждый раздел реализует интерфейс `Section` с одним методом `open(User user)`. `Main` собирает названия и разделы в два массива и передаёт их в `DefaultConsoleController`, поэтому новый раздел добавляется двумя строками в `Main`.
- Перед показом меню разделов вызывается `HomeController.prepare(user)`: он создаёт профиль пользователя, если его ещё нет. Профиль нужен всем разделам, а не только кабинету.
- Если раздел бросил необработанное исключение, меню разделов показывает его текст и продолжает работу.
- Личный кабинет разбит на разделы: «Мой профиль», «Изменить профиль», «Отзывы», «Найти пользователя» и «Модерация» (её видят модератор и администратор общежития). Каждое действие открывается на чистом экране, после результата программа ждёт Enter и возвращается в свой раздел.
- `Main` подключает `DefaultAccountService` с репозиториями профилей и отзывов в памяти. Для проверки завершённых заданий при доступной БД используется `JdbcDealConfirmationChecker`.
- UUID первого модератора задаётся через `ACCOUNT_MODERATOR_ID`. UUID виден в пункте «Мой профиль и рейтинг».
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

`DefaultTaskController` показывает меню: опубликовать задание и мои задания.

Публикация идёт по шагам, один вопрос на экран:

1. название;
2. описание;
3. категория — выбор из списка `TaskCategory`;
4. срок — «сегодня», «завтра», «через три дня», «через неделю» или своя дата. Свою дату можно ввести как `25.11` или `25.11 18:00`: без года берётся текущий год, без времени — 23:59;
5. вознаграждение — деньги с ценой, деньги с договорной ценой, бартер или бесплатно.

`0` на любом шаге возвращает на предыдущий, на первом шаге закрывает форму. Ответы хранятся в черновике (`Draft` внутри контроллера).

После пятого шага открывается экран проверки со всеми полями. Номер строки открывает её для изменения. На этом же экране заполняются необязательные поля: комната, нужные навыки (номерами из списка `SkillTag`) и минимальный рейтинг исполнителя с подсказкой о рейтинговой системе. Пункт `9` публикует задание, `0` закрывает форму без сохранения. Если сервис отклонил задание, ошибка показывается на экране проверки, черновик остаётся.

«Мои задания» показывают по две строки на задание: название, затем статус, категорию, вознаграждение и срок.

Без базы данных задания хранятся в памяти (`InMemoryTasksRepository`) до закрытия программы.
