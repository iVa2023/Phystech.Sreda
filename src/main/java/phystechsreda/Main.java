package phystechsreda;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.util.Scanner;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;

import phystechsreda.controller.ConsoleController;
import phystechsreda.controller.DefaultConsoleController;
import phystechsreda.controller.DefaultHomeController;
import phystechsreda.controller.DefaultTaskController;
import phystechsreda.controller.GoodsController;
import phystechsreda.controller.HomeController;
import phystechsreda.controller.MarketplaceController;
import phystechsreda.controller.Screen;
import phystechsreda.controller.Section;
import phystechsreda.controller.TaskController;
import phystechsreda.model.EventListing;
import phystechsreda.model.GoodListing;
import phystechsreda.model.TaskListing;
import phystechsreda.repository.Database;
import phystechsreda.repository.DealConfirmationChecker;
import phystechsreda.repository.InMemoryAccountRepository;
import phystechsreda.repository.InMemoryDealConfirmationChecker;
import phystechsreda.repository.InMemoryEventsRepository;
import phystechsreda.repository.InMemoryGoodsRepository;
import phystechsreda.repository.InMemoryReviewRepository;
import phystechsreda.repository.InMemoryTasksRepository;
import phystechsreda.repository.InMemoryUserRepository;
import phystechsreda.repository.JdbcDealConfirmationChecker;
import phystechsreda.repository.JdbcEventsRepository;
import phystechsreda.repository.JdbcGoodsRepository;
import phystechsreda.repository.JdbcTasksRepository;
import phystechsreda.repository.JdbcUserRepository;
import phystechsreda.repository.ListingRepository;
import phystechsreda.repository.MarketplaceRepository;
import phystechsreda.repository.PublishableListingRepository;
import phystechsreda.repository.UserRepository;
import phystechsreda.service.Argon2PasswordHasher;
import phystechsreda.service.AuthService;
import phystechsreda.service.DefaultAccountService;
import phystechsreda.service.DefaultAuthService;
import phystechsreda.service.DefaultListingService;
import phystechsreda.service.DefaultTaskService;
import phystechsreda.service.EmailVerifier;
import phystechsreda.service.GoodsService;
import phystechsreda.service.ListingService;
import phystechsreda.service.PasswordHasher;
import phystechsreda.service.StubEmailVerifier;
import phystechsreda.service.TaskService;

public class Main {
    void main() {
        Scanner scanner = new Scanner(System.in);
        Screen screen = new Screen(scanner, System.console() != null);

        DataSource source = connectToDatabase();
        if (source == null) {
            screen.notice("База данных недоступна. Данные хранятся в памяти до закрытия программы.");
        }
        UserRepository repository = source == null
                ? new InMemoryUserRepository() : new JdbcUserRepository(source);
        DealConfirmationChecker dealChecker = source == null
                ? new InMemoryDealConfirmationChecker() : new JdbcDealConfirmationChecker(source);
        PublishableListingRepository<GoodListing, GoodListing.Details> goodsRepository = source == null
                ? new InMemoryGoodsRepository() : new JdbcGoodsRepository(source);
        PublishableListingRepository<EventListing, EventListing.Details> eventsRepository = source == null
                ? new InMemoryEventsRepository() : new JdbcEventsRepository(source);
        ListingRepository<TaskListing, TaskListing.Details> tasksRepository = source == null
                ? new InMemoryTasksRepository() : new JdbcTasksRepository(source);
        PasswordHasher passwordHasher = new Argon2PasswordHasher();
        EmailVerifier emailVerifier = new StubEmailVerifier();

        AuthService authService = new DefaultAuthService(repository, passwordHasher, emailVerifier);
        var profiles = new InMemoryAccountRepository();
        var accountService = new DefaultAccountService(profiles, new InMemoryReviewRepository(), dealChecker);
        ListingService listingService = new DefaultListingService(
                goodsRepository, eventsRepository, profiles);
        TaskService taskService = new DefaultTaskService(tasksRepository, profiles);

        String configuredModerator = env("ACCOUNT_MODERATOR_ID", "").strip();
        UUID moderatorId = configuredModerator.isEmpty() ? null : UUID.fromString(configuredModerator);
        MarketplaceRepository marketplace = openMarketplace(source, screen);
        GoodsController goods = marketplace == null ? null : new GoodsController(scanner, marketplace, profiles);
        MarketplaceController listings = new MarketplaceController(listingService, accountService, scanner);

        HomeController homeController = new DefaultHomeController(
                accountService, profiles, repository, emailVerifier, screen, moderatorId, goods);
        TaskController taskController = new DefaultTaskController(taskService, screen);
        Section eventsSection = user -> {
            screen.open("События");
            listings.openEventsMenu(user.id());
        };
        Section goodsSection;
        Section equipmentSection;
        if (goods == null) {
            goodsSection = user -> screen.notice("Барахолка недоступна: нужна запущенная и обновлённая база данных.");
            equipmentSection = goodsSection;
        } else {
            goodsSection = user -> {
                screen.open("Барахолка");
                goods.open(user.id());
            };
            equipmentSection = user -> {
                screen.open("Оборудование для моего события");
                goods.fromEvent(user.id());
                screen.pause();
            };
        }

        String[] sectionTitles = {
                "Личный кабинет", "Задания", "Барахолка", "События", "Оборудование для моего события"};
        Section[] sections = {
                homeController::open, taskController::open, goodsSection, eventsSection, equipmentSection};
        ConsoleController controller = new DefaultConsoleController(
                authService, homeController, sectionTitles, sections, screen);

        try (var timer = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().factory())) {
            if (marketplace != null) timer.scheduleWithFixedDelay(() -> {
                try {
                    marketplace.transact(m -> {
                        new GoodsService(m, null, false, false, false, Clock.systemDefaultZone()).tick();
                        return null;
                    });
                } catch (RuntimeException e) {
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

    private MarketplaceRepository openMarketplace(DataSource source, Screen screen) {
        if (source == null) {
            return null;
        }
        MarketplaceRepository marketplace = new MarketplaceRepository(source);
        try {
            marketplace.transact(state -> null);
            return marketplace;
        } catch (IllegalStateException e) {
            screen.notice("Барахолка недоступна: обновите базу данных, как описано в README.");
            return null;
        }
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
