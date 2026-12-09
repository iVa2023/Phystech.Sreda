package phystechsreda.controller.auth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

import phystechsreda.controller.account.HomeController;
import phystechsreda.controller.common.Screen;
import phystechsreda.controller.common.Section;
import phystechsreda.controller.notifications.NotificationsController;
import phystechsreda.exception.AuthException;
import phystechsreda.model.auth.RegistrationData;
import phystechsreda.model.auth.School;
import phystechsreda.model.auth.User;
import phystechsreda.service.auth.AuthService;

public class DefaultConsoleController implements ConsoleController {
    private final AuthService authService;
    private final HomeController homeController;
    private final String[] sectionTitles;
    private final Section[] sections;
    private final NotificationsController notifications;
    private final Section moderation;
    private final Screen screen;

    public DefaultConsoleController(AuthService authService, HomeController homeController,
                                    String[] sectionTitles, Section[] sections,
                                    NotificationsController notifications, Section moderation, Screen screen) {
        if (authService == null) throw new NullPointerException("Принят null в качестве сервиса аутентификации!");
        if (homeController == null) throw new NullPointerException("Принят null в качестве контроллера аккаунта!");
        if (sectionTitles == null) throw new NullPointerException("Принят null в качестве названий разделов!");
        if (sections == null) throw new NullPointerException("Принят null в качестве разделов!");
        if (screen == null) throw new NullPointerException("Принят null в качестве экрана!");
        this.authService = authService;
        this.homeController = homeController;
        this.sectionTitles = sectionTitles;
        this.sections = sections;
        this.notifications = notifications;
        this.moderation = moderation;
        this.screen = screen;
    }

    @Override
    public void run() {
        while (true) {
            screen.open("Физтех.Среда");
            screen.line("Площадка объявлений для студентов МФТИ.");
            screen.line("Введите номер пункта и нажмите Enter.");
            screen.line("");
            int choice = screen.menu("Выйти из программы", "Зарегистрироваться", "Войти");
            if (choice == 0) {
                break;
            }
            if (choice == 1) {
                handleRegistration();
            } else {
                handleLogin();
            }
        }
        screen.open("Физтех.Среда");
        screen.line("До встречи!");
    }

    private void handleRegistration() {
        screen.open("Регистрация");
        screen.line("Заполните анкету. Чтобы вернуться в меню, введите 0.");
        screen.line("");

        String email = ask("Почта (@phystech.edu): ", authService::validateEmail);
        if (email == null) return;

        String password = ask("Пароль (8-128 символов): ", authService::validatePassword);
        if (password == null) return;

        String firstName = ask("Имя: ", authService::validateName);
        if (firstName == null) return;

        String lastName = ask("Фамилия: ", authService::validateName);
        if (lastName == null) return;

        String phone = ask("Телефон (+7XXXXXXXXXX): ", authService::validatePhone);
        if (phone == null) return;

        School[] schools = School.values();
        screen.line("Физтех-школа:");
        for (int i = 0; i < schools.length; i++) {
            screen.line(String.format("%3d  %s", i + 1, schools[i].title()));
        }
        School school = ask("Номер школы: ", line -> authService.validateSchool(toSchool(line, schools)));
        if (school == null) return;

        Integer course = ask("Курс (1-6): ", line -> authService.validateCourse(parseNumber(line)));
        if (course == null) return;

        try {
            User user = authService.register(new RegistrationData(
                    email, password, firstName, lastName, phone, school, course));
            screen.notice("Регистрация завершена. Добро пожаловать, " + user.firstName() + "!");
            openSections(user);
        } catch (AuthException e) {
            screen.notice(e.getMessage());
        }
    }

    private void handleLogin() {
        while (true) {
            screen.open("Вход");
            screen.line("Чтобы вернуться в меню, введите 0.");
            screen.line("");

            String email = screen.read("Почта: ");
            if (email == null) return;

            String password = screen.read("Пароль: ");
            if (password == null) return;

            try {
                User user = authService.login(email, password);
                screen.notice("Вход выполнен. Добро пожаловать, " + user.firstName() + "!");
                openSections(user);
                return;
            } catch (AuthException e) {
                screen.notice(e.getMessage());
            }
        }
    }

    private void openSections(User user) {
        homeController.prepare(user);
        while (true) {
            List<String> titles = new ArrayList<>(Arrays.asList(sectionTitles));
            List<Section> opened = new ArrayList<>(Arrays.asList(sections));
            if (notifications != null) {
                titles.add(notifications.menuTitle(user));
                opened.add(notifications);
            }
            if (user.moderator() && moderation != null) {
                titles.add("Модерация");
                opened.add(moderation);
            }
            screen.open("Физтех.Среда — " + user.name());
            int choice = screen.menu("Выйти из аккаунта", titles.toArray(new String[0]));
            if (choice == 0) {
                screen.notice("Вы вышли из аккаунта.");
                return;
            }
            try {
                opened.get(choice - 1).open(user);
            } catch (RuntimeException e) {
                screen.notice("В разделе произошла ошибка: " + e.getMessage());
            }
        }
    }

    private <T> T ask(String prompt, Function<String, T> validator) {
        while (true) {
            String line = screen.read(prompt);
            if (line == null) {
                return null;
            }
            try {
                return validator.apply(line);
            } catch (AuthException e) {
                screen.line(e.getMessage());
            }
        }
    }

    private School toSchool(String line, School[] schools) {
        int index = parseNumber(line) - 1;
        return index >= 0 && index < schools.length ? schools[index] : null;
    }

    private int parseNumber(String text) {
        try {
            return Integer.parseInt(text.strip());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
