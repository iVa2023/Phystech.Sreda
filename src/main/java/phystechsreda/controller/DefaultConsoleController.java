package phystechsreda.controller;

import java.util.Scanner;

import phystechsreda.exception.AuthException;
import phystechsreda.model.User;
import phystechsreda.service.AuthService;

public class DefaultConsoleController implements ConsoleController {
    private final AuthService authService;
    private final Scanner scanner;

    public DefaultConsoleController(AuthService authService) {
        if (authService == null) throw new NullPointerException("Принят null в качестве сервиса аутентификации!");
        this.authService = authService;
        this.scanner = new Scanner(System.in);
    }

    @Override
    public void run() {
        System.out.println("Добро пожаловать в Физтех.Среду!");
        while (true) {
            String command = readLine("""
                Выберите действие:
                1. Зарегистрироваться
                2. Войти
                0. Выйти
            """);
            if (command == null) {
                System.err.println("Команда не может быть null!");
                return;
            }

            switch (command.strip()) {
                case "1" -> {
                    if (!handleAuth(true)) {
                        return;
                    }
                }
                case "2" -> {
                    if (!handleAuth(false)) {
                        return;
                    }
                }
                case "0" -> {
                    System.out.println("До встречи!");
                    return;
                }
                default -> System.out.println("Неизвестная команда.");
            }
        }
    }

    private boolean handleAuth(boolean isCommandRegistration) {
        String login = readLine("Логин: ");

        if (login == null) {
            System.err.println("Пароль не может быть null");
            return false;
        }

        String password = readLine("Пароль: ");

        if (password == null) {
            System.err.println("Пароль не может быть null!");
            return false;
        }

        try {
            User user;

            if (isCommandRegistration) {
                user = authService.register(login, password);
                System.out.println("Регистрация завершена. Ваш логин: " + user.login());
            } else {
                user = authService.login(login, password);
                System.out.println("Вход выполнен. Добро пожаловать, " + user.login() + "!");
            }
        } catch (AuthException e) {
            System.err.println(e.getMessage());
        }

        return true;
    }

    private String readLine(String prompt) {
        System.out.print(prompt);

        if (!scanner.hasNextLine()) {
            return null;
        }

        return scanner.nextLine();
    }
}
