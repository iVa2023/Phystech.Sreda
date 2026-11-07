package phystechsreda.controller;

import java.util.Scanner;
import java.util.function.Function;

import phystechsreda.exception.AuthException;
import phystechsreda.model.RegistrationData;
import phystechsreda.model.School;
import phystechsreda.model.User;
import phystechsreda.service.AuthService;

public class DefaultConsoleController implements ConsoleController {
    private static final String BACK = "esc";

    private final AuthService authService;
    private final HomeController homeController;
    private final Scanner scanner;
    private boolean inputClosed;

    public DefaultConsoleController(AuthService authService, HomeController homeController, Scanner scanner) {
        if (authService == null) throw new NullPointerException("Принят null в качестве сервиса аутентификации!");
        if (homeController == null) throw new NullPointerException("Принят null в качестве контроллера аккаунта!");
        if (scanner == null) throw new NullPointerException("Принят null в качестве сканера!");
        this.authService = authService;
        this.homeController = homeController;
        this.scanner = scanner;
    }

    @Override
    public void run() {
        System.out.println("Добро пожаловать в Физтех.Среду!");
        System.out.println("Введите esc и нажмите Enter, чтобы вернуться назад или выйти из главного меню.");
        while (!inputClosed) {
            String command = readLine("""

                Выберите действие:
                1. Зарегистрироваться
                2. Войти
                esc. Выйти
                """);
            if (command == null || isBack(command)) {
                break;
            }

            switch (command.strip()) {
                case "1" -> handleRegistration();
                case "2" -> handleLogin();
                default -> System.out.println("Неизвестная команда.");
            }
        }
        System.out.println();
        System.out.println("До встречи!");
    }

    private void handleRegistration() {
        System.out.println("Регистрация. Введите esc, чтобы вернуться в главное меню.");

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
        System.out.println("Физтех-школа:");
        for (int i = 0; i < schools.length; i++) {
            System.out.println((i + 1) + ". " + schools[i].title());
        }
        School school = ask("Номер школы: ", line -> authService.validateSchool(toSchool(line, schools)));
        if (school == null) return;

        Integer course = ask("Курс (1-6): ", line -> authService.validateCourse(parseNumber(line)));
        if (course == null) return;

        try {
            User user = authService.register(new RegistrationData(
                    email, password, firstName, lastName, phone, school, course));
            System.out.println("Регистрация завершена. Ваша почта: " + user.email());
            if (user.emailVerified()) {
                System.out.println("Почта подтверждена.");
            }
            homeController.open(user);
        } catch (AuthException e) {
            System.out.println(e.getMessage());
        }
    }

    private void handleLogin() {
        System.out.println("Вход. Введите esc, чтобы вернуться в главное меню.");

        String email = readLine("Почта: ");
        if (email == null || isBack(email)) return;

        String password = readLine("Пароль: ");
        if (password == null || isBack(password)) return;

        try {
            User user = authService.login(email, password);
            System.out.println("Вход выполнен. Добро пожаловать, " + user.firstName() + "!");
            homeController.open(user);
        } catch (AuthException e) {
            System.out.println(e.getMessage());
        }
    }

    private <T> T ask(String prompt, Function<String, T> validator) {
        while (true) {
            String line = readLine(prompt);
            if (line == null || isBack(line)) {
                return null;
            }
            try {
                return validator.apply(line);
            } catch (AuthException e) {
                System.out.println(e.getMessage());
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

    private boolean isBack(String line) {
        return line.strip().equalsIgnoreCase(BACK);
    }

    private String readLine(String prompt) {
        System.out.print(prompt);

        if (!scanner.hasNextLine()) {
            inputClosed = true;
            return null;
        }

        return scanner.nextLine();
    }
}
