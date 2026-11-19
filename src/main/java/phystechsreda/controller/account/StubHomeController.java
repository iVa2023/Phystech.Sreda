package phystechsreda.controller.account;

import java.util.Scanner;

import phystechsreda.model.auth.User;

public class StubHomeController implements HomeController {
    private final Scanner scanner;

    public StubHomeController(Scanner scanner) {
        if (scanner == null) throw new NullPointerException("Принят null в качестве сканера!");
        this.scanner = scanner;
    }

    @Override
    public void prepare(User user) {
    }

    @Override
    public void open(User user) {
        System.out.println();
        System.out.println("Аккаунт: " + user.firstName() + " " + user.lastName());
        System.out.println("Личный кабинет в разработке.");
        while (true) {
            System.out.print("Введите esc, чтобы выйти из аккаунта: ");
            if (!scanner.hasNextLine()) {
                return;
            }
            if (scanner.nextLine().strip().equalsIgnoreCase("esc")) {
                System.out.println("Вы вышли из аккаунта.");
                return;
            }
        }
    }
}
