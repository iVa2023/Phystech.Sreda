package phystechsreda;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Scanner;
import java.util.UUID;
import javax.sql.DataSource;

import phystechsreda.controller.ConsoleController;
import phystechsreda.controller.DefaultConsoleController;
import phystechsreda.controller.DefaultHomeController;
import phystechsreda.controller.DefaultTaskController;
import phystechsreda.controller.HomeController;
import phystechsreda.controller.Screen;
import phystechsreda.controller.TaskController;
import phystechsreda.repository.Database;
import phystechsreda.repository.DealConfirmationChecker;
import phystechsreda.repository.InMemoryAccountRepository;
import phystechsreda.repository.InMemoryDealConfirmationChecker;
import phystechsreda.repository.InMemoryReviewRepository;
import phystechsreda.repository.InMemoryUserRepository;
import phystechsreda.repository.JdbcDealConfirmationChecker;
import phystechsreda.repository.JdbcTasksRepository;
import phystechsreda.repository.JdbcUserRepository;
import phystechsreda.repository.UserRepository;
import phystechsreda.service.Argon2PasswordHasher;
import phystechsreda.service.AuthService;
import phystechsreda.service.DefaultAccountService;
import phystechsreda.service.DefaultAuthService;
import phystechsreda.service.DefaultTaskService;
import phystechsreda.service.EmailVerifier;
import phystechsreda.service.PasswordHasher;
import phystechsreda.service.StubEmailVerifier;
import phystechsreda.service.TaskService;

public class Main {
    void main() {
        Scanner scanner = new Scanner(System.in);
        Screen screen = new Screen(scanner, System.console() != null);

        DataSource source = connectToDatabase();
        if (source == null) {
            screen.notice("База данных недоступна. Аккаунты хранятся в памяти до закрытия программы.");
        }
        UserRepository repository = source == null
                ? new InMemoryUserRepository() : new JdbcUserRepository(source);
        DealConfirmationChecker dealChecker = source == null
                ? new InMemoryDealConfirmationChecker() : new JdbcDealConfirmationChecker(source);
        PasswordHasher passwordHasher = new Argon2PasswordHasher();
        EmailVerifier emailVerifier = new StubEmailVerifier();

        AuthService authService = new DefaultAuthService(repository, passwordHasher, emailVerifier);
        var profiles = new InMemoryAccountRepository();
        var accountService = new DefaultAccountService(profiles, new InMemoryReviewRepository(), dealChecker);

        String configuredModerator = env("ACCOUNT_MODERATOR_ID", "").strip();
        UUID moderatorId = configuredModerator.isEmpty() ? null : UUID.fromString(configuredModerator);
        HomeController homeController = new DefaultHomeController(
                accountService, profiles, repository, emailVerifier, screen, moderatorId);
        TaskController taskController;
        if (source == null) {
            taskController = user -> screen.notice("Раздел заданий работает только с базой данных.");
        } else {
            TaskService taskService = new DefaultTaskService(new JdbcTasksRepository(source), profiles);
            taskController = new DefaultTaskController(taskService, screen);
        }
        ConsoleController controller = new DefaultConsoleController(
                authService, homeController, taskController, screen);

        controller.run();
    }

    private DataSource connectToDatabase() {
        String url = env("DB_URL", "jdbc:postgresql://localhost:5432/sreda");
        String user = env("DB_USER", "sreda");
        String password = env("DB_PASSWORD", "sreda");
        DataSource source = Database.dataSource(url, user, password);
        try (Connection connection = source.getConnection()) {
            return source;
        } catch (SQLException e) {
            if (System.getenv("DB_URL") != null) {
                throw new IllegalStateException("Не удалось подключиться к БД из DB_URL", e);
            }
            return null;
        }
    }

    private String env(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null ? defaultValue : value;
    }
}
