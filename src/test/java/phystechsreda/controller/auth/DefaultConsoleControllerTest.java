package phystechsreda.controller.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import phystechsreda.controller.account.HomeController;
import phystechsreda.controller.common.Screen;
import phystechsreda.controller.common.Section;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.service.auth.AuthService;
import phystechsreda.service.auth.DefaultAuthService;
import phystechsreda.service.auth.PasswordHasher;
import phystechsreda.service.auth.StubEmailVerifier;
import phystechsreda.controller.notifications.NotificationsController;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.service.notifications.NotificationService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestUsers;

class DefaultConsoleControllerTest extends ConsoleTest {
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final AuthService auth = new DefaultAuthService(users, new PlainHasher(), new StubEmailVerifier());
    private final FakeHome home = new FakeHome();
    private final List<String> opened = new ArrayList<>();

    @Test
    void exitPrintsGoodbye() {
        run("0");

        assertTrue(output().contains("Физтех.Среда"));
        assertTrue(output().contains("До встречи!"));
    }

    @Test
    void wrongMenuNumberIsAskedAgain() {
        run("7", "0");

        assertTrue(output().contains("Такого пункта нет. Введите номер из списка."));
    }

    @Test
    void registrationCreatesUser() {
        run("1", "new01@phystech.edu", "password1", "Иван", "Петров", "+79001234567", "1", "2");

        assertTrue(output().contains("Регистрация завершена. Добро пожаловать, Иван!"));
        assertTrue(users.findByEmail("new01@phystech.edu").isPresent());
    }

    @Test
    void registrationOpensSectionsMenu() {
        run("1", "new01@phystech.edu", "password1", "Иван", "Петров", "+79001234567", "1", "2");

        assertTrue(output().contains("Физтех.Среда — Иван Петров"));
        assertTrue(output().contains("Вы вышли из аккаунта."));
        assertEquals("new01@phystech.edu", home.prepared.email());
    }

    @Test
    void registrationShowsSchoolList() {
        run("1", "new01@phystech.edu", "password1", "Иван", "Петров", "+79001234567");

        assertTrue(output().contains("Физтех-школа:"));
        assertTrue(output().contains("  1  ФПМИ"));
        assertTrue(output().contains(" 13  ВШСИ"));
    }

    @Test
    void invalidEmailIsAskedAgain() {
        run("1", "ivan@mail.ru", "new01@phystech.edu");

        assertTrue(output().contains("Почта должна быть в домене @phystech.edu"));
        assertTrue(output().contains("Пароль (8-128 символов): "));
    }

    @Test
    void takenEmailIsAskedAgain() {
        users.insert(TestUsers.stored(TestUsers.user(1)));

        run("1", "user01@phystech.edu");

        assertTrue(output().contains("Эта почта уже зарегистрирована"));
    }

    @Test
    void shortPasswordIsAskedAgain() {
        run("1", "new01@phystech.edu", "123");

        assertTrue(output().contains("Пароль должен быть от 8 до 128 символов"));
    }

    @Test
    void invalidNameIsAskedAgain() {
        run("1", "new01@phystech.edu", "password1", "Иван1");

        assertTrue(output().contains("Имя и фамилия: только буквы и дефис, до 50 символов"));
    }

    @Test
    void invalidPhoneIsAskedAgain() {
        run("1", "new01@phystech.edu", "password1", "Иван", "Петров", "123");

        assertTrue(output().contains("Телефон должен быть в формате +7XXXXXXXXXX"));
    }

    @Test
    void invalidSchoolIsAskedAgain() {
        run("1", "new01@phystech.edu", "password1", "Иван", "Петров", "+79001234567", "99", "abc");

        assertEquals(2, count("Выберите физтех-школу из списка"));
    }

    @Test
    void invalidCourseIsAskedAgain() {
        run("1", "new01@phystech.edu", "password1", "Иван", "Петров", "+79001234567", "1", "7", "abc");

        assertEquals(2, count("Курс должен быть числом от 1 до 6"));
    }

    @Test
    void cancelOnEmailReturnsToMenu() {
        run("1", "0");

        assertFalse(output().contains("Пароль (8-128 символов): "));
        assertTrue(output().contains("До встречи!"));
    }

    @Test
    void cancelOnPasswordReturnsToMenu() {
        run("1", "new01@phystech.edu", "0");

        assertFalse(output().contains("Имя: "));
    }

    @Test
    void cancelOnFirstNameReturnsToMenu() {
        run("1", "new01@phystech.edu", "password1", "0");

        assertFalse(output().contains("Фамилия: "));
    }

    @Test
    void cancelOnLastNameReturnsToMenu() {
        run("1", "new01@phystech.edu", "password1", "Иван", "0");

        assertFalse(output().contains("Телефон (+7XXXXXXXXXX): "));
    }

    @Test
    void cancelOnPhoneReturnsToMenu() {
        run("1", "new01@phystech.edu", "password1", "Иван", "Петров", "0");

        assertFalse(output().contains("Физтех-школа:"));
    }

    @Test
    void cancelOnSchoolReturnsToMenu() {
        run("1", "new01@phystech.edu", "password1", "Иван", "Петров", "+79001234567", "0");

        assertFalse(output().contains("Курс (1-6): "));
    }

    @Test
    void cancelOnCourseDoesNotRegister() {
        run("1", "new01@phystech.edu", "password1", "Иван", "Петров", "+79001234567", "1", "0");

        assertTrue(users.findByEmail("new01@phystech.edu").isEmpty());
    }

    @Test
    void loginWithCorrectPassword() {
        addUser(TestUsers.user(1));

        run("2", "user01@phystech.edu", "password1");

        assertTrue(output().contains("Вход выполнен. Добро пожаловать, Пользователь!"));
        assertEquals(TestUsers.id(1), home.prepared.id());
    }

    @Test
    void loginWithWrongPasswordShowsError() {
        addUser(TestUsers.user(1));

        run("2", "user01@phystech.edu", "wrongpass");

        assertTrue(output().contains("Неверная почта или пароль"));
        assertNull(home.prepared);
    }

    @Test
    void loginCanBeRetriedAfterError() {
        addUser(TestUsers.user(1));

        run("2", "user01@phystech.edu", "wrongpass", "user01@phystech.edu", "password1");

        assertTrue(output().contains("Вход выполнен. Добро пожаловать, Пользователь!"));
    }

    @Test
    void blockedUserCannotLogin() {
        addUser(TestUsers.user(1).withBlockReason("Спам"));

        run("2", "user01@phystech.edu", "password1");

        assertTrue(output().contains("Аккаунт заблокирован модератором. Причина: Спам"));
        assertNull(home.prepared);
    }

    @Test
    void cancelOnLoginEmailReturnsToMenu() {
        run("2", "0");

        assertFalse(output().contains("Пароль: "));
    }

    @Test
    void cancelOnLoginPasswordReturnsToMenu() {
        addUser(TestUsers.user(1));

        run("2", "user01@phystech.edu", "0");

        assertNull(home.prepared);
    }

    @Test
    void userSeesSectionTitles() {
        addUser(TestUsers.user(1));

        run("2", "user01@phystech.edu", "password1");

        assertTrue(output().contains("  1  Личный кабинет"));
        assertTrue(output().contains("  2  Задания"));
        assertTrue(output().contains("  0  Выйти из аккаунта"));
    }

    @Test
    void chosenSectionIsOpened() {
        addUser(TestUsers.user(1));

        run("2", "user01@phystech.edu", "password1", "1");

        assertEquals(List.of("Личный кабинет"), opened);
    }

    @Test
    void sectionErrorIsShown() {
        addUser(TestUsers.user(1));

        run("2", "user01@phystech.edu", "password1", "2");

        assertTrue(output().contains("В разделе произошла ошибка: Раздел сломан"));
    }

    @Test
    void regularUserDoesNotSeeModeration() {
        addUser(TestUsers.user(1));

        run("2", "user01@phystech.edu", "password1");

        assertFalse(output().contains("Модерация"));
    }

    @Test
    void moderatorSeesModeration() {
        addUser(TestUsers.moderator(1));

        run("2", "moderator01@phystech.edu", "password1");

        assertTrue(output().contains("  3  Модерация"));
    }

    @Test
    void moderatorOpensModeration() {
        addUser(TestUsers.moderator(1));

        run("2", "moderator01@phystech.edu", "password1", "3");

        assertEquals(List.of("Модерация"), opened);
    }

    @Test
    void moderatorWithoutModerationSectionSeesNoItem() {
        addUser(TestUsers.moderator(1));
        Section[] sections = {user -> opened.add("Личный кабинет")};
        Screen screen = screen("2", "moderator01@phystech.edu", "password1", "2");

        new DefaultConsoleController(auth, home, new String[]{"Личный кабинет"}, sections, null, null, screen).run();

        assertFalse(output().contains("Модерация"));
        assertTrue(output().contains("Такого пункта нет. Введите номер из списка."));
    }

    @Test
    void notificationsItemShowsRedFlagForUnread() {
        User user = TestUsers.user(1);
        addUser(user);
        NotificationService notifications = new DefaultNotificationService(new InMemoryNotificationRepository());
        notifications.notify(user.id(), "Вас выбрали исполнителем");
        Section[] sections = {current -> opened.add("Личный кабинет")};
        Screen screen = screen("2", "user01@phystech.edu", "password1", "2", "");

        new DefaultConsoleController(auth, home, new String[]{"Личный кабинет"}, sections,
                new NotificationsController(notifications, screen), null, screen).run();

        assertTrue(output().contains("2  Уведомления  \u001B[1;31m(!) новых: 1\u001B[0m"));
        assertTrue(output().contains("Вас выбрали исполнителем"));
        assertEquals(0, notifications.countUnread(user.id()));
    }

    @Test
    void constructorRejectsMissingDependencies() {
        String[] titles = {"Личный кабинет"};
        Section[] sections = {user -> opened.add("Личный кабинет")};
        Screen screen = screen();

        assertThrows(NullPointerException.class,
                () -> new DefaultConsoleController(null, home, titles, sections, null, null, screen));
        assertThrows(NullPointerException.class,
                () -> new DefaultConsoleController(auth, null, titles, sections, null, null, screen));
        assertThrows(NullPointerException.class,
                () -> new DefaultConsoleController(auth, home, null, sections, null, null, screen));
        assertThrows(NullPointerException.class,
                () -> new DefaultConsoleController(auth, home, titles, null, null, null, screen));
        assertThrows(NullPointerException.class,
                () -> new DefaultConsoleController(auth, home, titles, sections, null, null, null));
    }

    private void run(String... lines) {
        String[] titles = {"Личный кабинет", "Задания"};
        Section[] sections = {user -> opened.add("Личный кабинет"), this::brokenSection};
        Section moderation = user -> opened.add("Модерация");
        new DefaultConsoleController(auth, home, titles, sections, null, moderation, screen(lines)).run();
    }

    private void brokenSection(User user) {
        throw new IllegalStateException("Раздел сломан");
    }

    private void addUser(User user) {
        users.insert(new StoredUser(user, "hashed:password1"));
    }

    private int count(String text) {
        int count = 0;
        int index = output().indexOf(text);
        while (index >= 0) {
            count++;
            index = output().indexOf(text, index + 1);
        }
        return count;
    }

    private static class PlainHasher implements PasswordHasher {
        @Override
        public String hash(String password) {
            return "hashed:" + password;
        }

        @Override
        public boolean matches(String password, String encodedHash) {
            return encodedHash.equals("hashed:" + password);
        }
    }

    private static class FakeHome implements HomeController {
        private User prepared;

        @Override
        public void prepare(User user) {
            prepared = user;
        }

        @Override
        public void open(User user) {
        }
    }
}
