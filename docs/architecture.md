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

- Главное меню предлагает `1` для регистрации, `2` для входа и слово `esc` для выхода из программы.
- В форме регистрации и входа `esc` возвращает в главное меню без сохранения. В личном кабинете `esc` отменяет действие, а из меню кабинета возвращает в главное меню.
- Ошибка в поле показывается сразу после ввода, затем поле запрашивается снова.
- После успешного входа или регистрации `DefaultHomeController.open(user)` открывает личный кабинет. Когда пользователь выходит из аккаунта, управление возвращается в главное меню.
- `Main` подключает `DefaultAccountService` с репозиториями профилей и отзывов в памяти. Для проверки завершённых заданий при доступной БД используется `JdbcDealConfirmationChecker`.
- UUID первого модератора задаётся через `ACCOUNT_MODERATOR_ID`. UUID виден в пункте «Мой профиль и рейтинг».
- Оба контроллера читают ввод через один общий `Scanner`, созданный в `Main`.
- Конец ввода (`Ctrl+D`) корректно завершает программу.
