package phystechsreda;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Scanner;
import java.util.UUID;
import javax.sql.DataSource;

import phystechsreda.controller.ConsoleController;
import phystechsreda.controller.DefaultConsoleController;
import phystechsreda.controller.DefaultHomeController;
import phystechsreda.controller.HomeController;
import phystechsreda.controller.GoodsController;
import phystechsreda.repository.MarketplaceRepository;
import phystechsreda.service.GoodsService;
import java.time.Clock;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import phystechsreda.repository.Database;
import phystechsreda.repository.DealConfirmationChecker;
import phystechsreda.repository.InMemoryAccountRepository;
import phystechsreda.repository.InMemoryDealConfirmationChecker;
import phystechsreda.repository.InMemoryReviewRepository;
import phystechsreda.repository.InMemoryUserRepository;
import phystechsreda.repository.JdbcDealConfirmationChecker;
import phystechsreda.repository.JdbcUserRepository;
import phystechsreda.repository.UserRepository;
import phystechsreda.service.Argon2PasswordHasher;
import phystechsreda.service.AuthService;
import phystechsreda.service.DefaultAccountService;
import phystechsreda.service.DefaultAuthService;
import phystechsreda.service.EmailVerifier;
import phystechsreda.service.PasswordHasher;
import phystechsreda.service.StubEmailVerifier;

public class Main {
    void main() {
        DataSource source = connectToDatabase();
        UserRepository repository = source == null
                ? new InMemoryUserRepository() : new JdbcUserRepository(source);
        DealConfirmationChecker dealChecker = source == null
                ? new InMemoryDealConfirmationChecker() : new JdbcDealConfirmationChecker(source);
        PasswordHasher passwordHasher = new Argon2PasswordHasher();
        EmailVerifier emailVerifier = new StubEmailVerifier();

        AuthService authService = new DefaultAuthService(repository, passwordHasher, emailVerifier);
        var profiles = new InMemoryAccountRepository();
        var accountService = new DefaultAccountService(profiles, new InMemoryReviewRepository(), dealChecker);

        Scanner scanner = new Scanner(System.in);
        String configuredModerator = env("ACCOUNT_MODERATOR_ID", "").strip();
        UUID moderatorId = configuredModerator.isEmpty() ? null : UUID.fromString(configuredModerator);
        var marketplace = source == null ? null : new MarketplaceRepository(source);
        var goods = marketplace == null ? null : new GoodsController(scanner, marketplace, profiles);
        HomeController homeController = new DefaultHomeController(
                accountService, profiles, repository, emailVerifier, scanner, moderatorId, goods);
        ConsoleController controller = new DefaultConsoleController(authService, homeController, scanner);

        try (var timer = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().factory())) {
            if (marketplace != null) timer.scheduleWithFixedDelay(() -> {
                try {
                    marketplace.transact(m -> {
                        new GoodsService(m, null, false, false, false, Clock.systemDefaultZone()).tick();
                        return null;
                    });
                } catch (IllegalStateException e) {
                    System.err.println(e.getMessage());
                }
            }, 0, 1, TimeUnit.MINUTES);
            try {
                controller.run();
            } finally {
                timer.shutdownNow();
            }
        }
    }

    private DataSource connectToDatabase() {
        String url = env("DB_URL", "jdbc:postgresql://localhost:5432/sreda");
        String user = env("DB_USER", "sreda");
        String password = env("DB_PASSWORD", "sreda");
        DataSource source = Database.dataSource(url, user, password);
        try (Connection connection = source.getConnection()) {
            System.out.println("Подключено к базе данных.");
            return source;
        } catch (SQLException e) {
            if (System.getenv("DB_URL") != null) {
                throw new IllegalStateException("Не удалось подключиться к БД из DB_URL", e);
            }
            System.out.println("База данных недоступна, аккаунты хранятся в памяти до закрытия программы.");
            return null;
        }
    }

    private String env(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null ? defaultValue : value;
    }
}
