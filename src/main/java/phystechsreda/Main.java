package phystechsreda;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Scanner;
import javax.sql.DataSource;

import phystechsreda.controller.ConsoleController;
import phystechsreda.controller.DefaultConsoleController;
import phystechsreda.controller.HomeController;
import phystechsreda.controller.StubHomeController;
import phystechsreda.repository.Database;
import phystechsreda.repository.InMemoryUserRepository;
import phystechsreda.repository.JdbcUserRepository;
import phystechsreda.repository.UserRepository;
import phystechsreda.service.Argon2PasswordHasher;
import phystechsreda.service.AuthService;
import phystechsreda.service.DefaultAuthService;
import phystechsreda.service.EmailVerifier;
import phystechsreda.service.PasswordHasher;
import phystechsreda.service.StubEmailVerifier;

public class Main {
     void main() {
        UserRepository repository = createRepository();
        PasswordHasher passwordHasher = new Argon2PasswordHasher();
        EmailVerifier emailVerifier = new StubEmailVerifier();

        AuthService authService = new DefaultAuthService(repository, passwordHasher, emailVerifier);

        Scanner scanner = new Scanner(System.in);
        HomeController homeController = new StubHomeController(scanner);
        ConsoleController controller = new DefaultConsoleController(authService, homeController, scanner);

        controller.run();
    }

    private UserRepository createRepository() {
        String url = env("DB_URL", "jdbc:postgresql://localhost:5432/sreda");
        String user = env("DB_USER", "sreda");
        String password = env("DB_PASSWORD", "sreda");
        DataSource source = Database.dataSource(url, user, password);
        try (Connection connection = source.getConnection()) {
            System.out.println("Подключено к базе данных.");
            return new JdbcUserRepository(source);
        } catch (SQLException e) {
            if (System.getenv("DB_URL") != null) {
                throw new IllegalStateException("Не удалось подключиться к БД из DB_URL", e);
            }
            System.out.println("База данных недоступна, аккаунты хранятся в памяти до закрытия программы.");
            return new InMemoryUserRepository();
        }
    }

    private String env(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null ? defaultValue : value;
    }
}
