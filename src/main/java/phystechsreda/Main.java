package phystechsreda;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Scanner;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;

import phystechsreda.controller.account.DefaultHomeController;
import phystechsreda.controller.account.HomeController;
import phystechsreda.controller.auth.ConsoleController;
import phystechsreda.controller.auth.DefaultConsoleController;
import phystechsreda.controller.common.Screen;
import phystechsreda.controller.common.Section;
import phystechsreda.controller.events.DefaultEventController;
import phystechsreda.controller.goods.GoodsController;
import phystechsreda.controller.moderation.ModerationController;
import phystechsreda.controller.moderation.TaskDisputesController;
import phystechsreda.controller.notifications.NotificationsController;
import phystechsreda.controller.tasks.DefaultTaskController;
import phystechsreda.controller.tasks.TaskController;
import phystechsreda.repository.account.AccountRepository;
import phystechsreda.repository.account.DealConfirmationChecker;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.account.InMemoryDealConfirmationChecker;
import phystechsreda.repository.account.InMemoryReviewRepository;
import phystechsreda.repository.account.JdbcAccountRepository;
import phystechsreda.repository.account.JdbcDealConfirmationChecker;
import phystechsreda.repository.account.JdbcReviewRepository;
import phystechsreda.repository.account.ReviewRepository;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.auth.JdbcUserRepository;
import phystechsreda.repository.auth.UserRepository;
import phystechsreda.repository.common.Database;
import phystechsreda.repository.events.EventRegistrationRepository;
import phystechsreda.repository.events.EventRepository;
import phystechsreda.repository.events.InMemoryEventRegistrationRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.events.JdbcEventRegistrationRepository;
import phystechsreda.repository.events.JdbcEventsRepository;
import phystechsreda.repository.goods.MarketplaceRepository;
import phystechsreda.repository.moderation.ComplaintRepository;
import phystechsreda.repository.moderation.InMemoryComplaintRepository;
import phystechsreda.repository.moderation.JdbcComplaintRepository;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.repository.notifications.JdbcNotificationRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.repository.tasks.JdbcTasksRepository;
import phystechsreda.repository.tasks.TaskRepository;
import phystechsreda.service.account.DefaultAccountService;
import phystechsreda.service.auth.Argon2PasswordHasher;
import phystechsreda.service.auth.AuthService;
import phystechsreda.service.auth.DefaultAuthService;
import phystechsreda.service.auth.EmailVerifier;
import phystechsreda.service.auth.PasswordHasher;
import phystechsreda.service.auth.StubEmailVerifier;
import phystechsreda.service.events.DefaultEventService;
import phystechsreda.service.events.EventService;
import phystechsreda.service.goods.GoodsService;
import phystechsreda.service.moderation.DefaultModerationService;
import phystechsreda.service.moderation.ModerationService;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.service.notifications.NotificationService;
import phystechsreda.service.tasks.DefaultTaskService;
import phystechsreda.service.tasks.TaskService;

public class Main {
    void main() {
        Scanner scanner = new Scanner(System.in);
        Screen screen = new Screen(scanner, System.console() != null);

        DataSource source = connectToDatabase();
        if (source != null && !isUpToDate(source)) {
            source = null;
            screen.notice("База данных устарела. Пересоздайте её командами из README. Пока данные хранятся в памяти.");
        } else if (source == null) {
            screen.notice("База данных недоступна. Данные хранятся в памяти до закрытия программы.");
        }
        UserRepository repository = source == null
                ? new InMemoryUserRepository() : new JdbcUserRepository(source);
        EventRepository eventsRepository = source == null
                ? new InMemoryEventsRepository() : new JdbcEventsRepository(source);
        EventRegistrationRepository registrations = source == null
                ? new InMemoryEventRegistrationRepository() : new JdbcEventRegistrationRepository(source);
        TaskRepository tasksRepository = source == null
                ? new InMemoryTasksRepository() : new JdbcTasksRepository(source);
        DealConfirmationChecker dealChecker = source == null
                ? new InMemoryDealConfirmationChecker(tasksRepository, eventsRepository, registrations)
                : new JdbcDealConfirmationChecker(source);
        ReviewRepository reviews = source == null
                ? new InMemoryReviewRepository() : new JdbcReviewRepository(source);
        PasswordHasher passwordHasher = new Argon2PasswordHasher();
        EmailVerifier emailVerifier = new StubEmailVerifier();

        AuthService authService = new DefaultAuthService(repository, passwordHasher, emailVerifier);
        AccountRepository profiles = source == null
                ? new InMemoryAccountRepository() : new JdbcAccountRepository(source);
        var accountService = new DefaultAccountService(profiles, reviews, dealChecker);
        NotificationService notifications = new DefaultNotificationService(source == null
                ? new InMemoryNotificationRepository() : new JdbcNotificationRepository(source));
        EventService eventService = new DefaultEventService(eventsRepository, registrations, profiles, repository,
                reviews, accountService, notifications);
        TaskService taskService = new DefaultTaskService(tasksRepository, profiles, repository, reviews, accountService,
                notifications);
        ComplaintRepository complaints = source == null
                ? new InMemoryComplaintRepository() : new JdbcComplaintRepository(source);

        MarketplaceRepository marketplace = openMarketplace(source, screen);
        ModerationService moderationService = new DefaultModerationService(
                complaints, repository, tasksRepository, eventsRepository, marketplace, notifications);
        GoodsController goods = marketplace == null
                ? null : new GoodsController(screen, marketplace, profiles, moderationService);

        HomeController homeController = new DefaultHomeController(
                accountService, profiles, repository, emailVerifier, notifications, screen, goods);
        TaskController taskController = new DefaultTaskController(taskService, repository, moderationService, screen);
        Section eventsSection = new DefaultEventController(eventService, repository, goods, moderationService, screen);
        Section moderationSection = new ModerationController(moderationService, goods,
                new TaskDisputesController(taskService, moderationService, screen), screen);
        Section goodsSection = goods;
        if (goods == null) {
            goodsSection = user -> screen.notice("Барахолка недоступна: нужна запущенная и обновлённая база данных.");
        }

        String[] sectionTitles = {"Личный кабинет", "Задания", "Барахолка", "События"};
        Section[] sections = {homeController::open, taskController::open, goodsSection, eventsSection};
        ConsoleController controller = new DefaultConsoleController(
                authService, homeController, sectionTitles, sections,
                new NotificationsController(notifications, screen), moderationSection, screen);

        try (var timer = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().factory())) {
            timer.scheduleWithFixedDelay(() -> {
                try {
                    taskService.tick(OffsetDateTime.now());
                } catch (RuntimeException e) {
                    System.err.println(e.getMessage());
                }
            }, 0, 1, TimeUnit.MINUTES);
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

    private boolean isUpToDate(DataSource source) {
        try (Connection connection = source.getConnection();
             var statement = connection.createStatement()) {
            statement.executeQuery("SELECT hidden_reason FROM tasks LIMIT 0").close();
            statement.executeQuery("SELECT id FROM complaints LIMIT 0").close();
            statement.executeQuery("SELECT capacity FROM events LIMIT 0").close();
            statement.executeQuery("SELECT event_id FROM event_registrations LIMIT 0").close();
            statement.executeQuery("SELECT id FROM reviews LIMIT 0").close();
            statement.executeQuery("SELECT id FROM notifications LIMIT 0").close();
            statement.executeQuery("SELECT cancel_reason FROM events LIMIT 0").close();
            statement.executeQuery("SELECT profile FROM users LIMIT 0").close();
            statement.executeQuery("SELECT dispute_reason FROM tasks LIMIT 0").close();
            return true;
        } catch (SQLException e) {
            return false;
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
