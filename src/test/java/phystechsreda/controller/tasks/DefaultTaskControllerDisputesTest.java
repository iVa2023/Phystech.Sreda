package phystechsreda.controller.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.account.InMemoryDealConfirmationChecker;
import phystechsreda.repository.account.InMemoryReviewRepository;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.auth.JdbcUserRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.moderation.InMemoryComplaintRepository;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.repository.tasks.JdbcTasksRepository;
import phystechsreda.service.account.DefaultAccountService;
import phystechsreda.service.moderation.DefaultModerationService;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.service.tasks.DefaultTaskService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class DefaultTaskControllerDisputesTest extends ConsoleTest {
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryTasksRepository tasks = new InMemoryTasksRepository();
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryReviewRepository reviews = new InMemoryReviewRepository();
    private final DefaultNotificationService notifications =
            new DefaultNotificationService(new InMemoryNotificationRepository());
    private final DefaultTaskService service = new DefaultTaskService(tasks, profiles, users, reviews,
            new DefaultAccountService(profiles, reviews, new InMemoryDealConfirmationChecker(tasks)), notifications);
    private final DefaultModerationService moderation = new DefaultModerationService(
            new InMemoryComplaintRepository(), users, tasks, new InMemoryEventsRepository(), null,
            new DefaultNotificationService(new InMemoryNotificationRepository()));
    private final User customer = TestUsers.user(1);
    private final User executor = TestUsers.user(2);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(customer));
        users.insert(TestUsers.stored(executor));
    }

    private void open(User user, String... lines) {
        new DefaultTaskController(service, users, moderation, screen(lines)).open(user);
    }

    private TaskListing.Details details() {
        return new TaskListing.Details("Помочь с Java", "Разобрать лабораторную", "Программирование",
                OffsetDateTime.now().plusDays(3), null, List.of(), null, TaskListing.RewardKind.FREE, null, null);
    }

    private TaskListing inStatus(TaskListing.Status status) {
        TaskListing task = tasks.create(customer.id(), details());
        tasks.changeStatus(task.id(), TaskListing.Status.OPEN, status, executor.id());
        return task;
    }

    private TaskListing overdue() {
        TaskListing task = inStatus(TaskListing.Status.IN_PROGRESS);
        tasks.changeDeadline(task.id(), OffsetDateTime.now().minusDays(1));
        return task;
    }

    private TaskListing saved(TaskListing task) {
        return tasks.findById(task.id()).orElseThrow();
    }

    private String day(OffsetDateTime time) {
        return time.atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
    }

    @Test
    void customerReportsMissedDeadline() {
        TaskListing task = overdue();
        open(customer, "4", "1", "2", "Не выходит на связь");
        assertTrue(output().contains("Срок прошёл. Продлите его или сообщите о срыве срока"));
        assertTrue(output().contains("Что случилось со сроком?"));
        assertTrue(output().contains("Спор открыт. Модератор рассмотрит его, решение придёт в уведомления."));
        assertTrue(output().contains("Спор открыл"));
        assertTrue(output().contains("Срыв срока: Не выходит на связь"));
        assertTrue(output().contains("Идёт спор. Его рассматривает модератор"));
        assertEquals(TaskListing.Status.DISPUTED, saved(task).status());
    }

    @Test
    void missedDeadlineIsNotOfferedBeforeDeadline() {
        inStatus(TaskListing.Status.IN_PROGRESS);
        open(customer, "4", "1");
        assertFalse(output().contains("Сообщить о срыве срока"));
        assertTrue(output().contains("Исполнитель выполняет задание."));
    }

    @Test
    void emptyReasonIsAskedAgain() {
        TaskListing task = overdue();
        open(customer, "4", "1", "2", "", "Пропал");
        assertTrue(output().contains("Опишите, что случилось."));
        assertEquals("Срыв срока: Пропал", saved(task).dispute().reason());
    }

    @Test
    void leavingReasonKeepsTaskInWork() {
        TaskListing task = overdue();
        open(customer, "4", "1", "2", "0");
        assertEquals(TaskListing.Status.IN_PROGRESS, saved(task).status());
    }

    @Test
    void customerSeesAutoAcceptDate() {
        TaskListing task = inStatus(TaskListing.Status.IN_REVIEW);
        open(customer, "4", "1");
        assertTrue(output().contains("Если не ответить до " + day(saved(task).autoAcceptAt())
                + ", работа будет принята автоматически."));
        assertTrue(output().contains("Открыть спор"));
    }

    @Test
    void customerOpensDisputeInReview() {
        TaskListing task = inStatus(TaskListing.Status.IN_REVIEW);
        open(customer, "4", "1", "3", "Сделано не всё");
        assertTrue(output().contains("В чём спор? Его рассмотрит модератор."));
        assertTrue(output().contains("Помочь с Java — Спор"));
        assertEquals(new TaskListing.Dispute(customer.id(), "Сделано не всё"), saved(task).dispute());
    }

    @Test
    void executorOpensDisputeInReview() {
        TaskListing task = inStatus(TaskListing.Status.IN_REVIEW);
        open(executor, "5", "1", "1", "Заказчик молчит");
        assertTrue(output().contains("Заказчик проверяет работу. Если он не ответит до "));
        assertTrue(output().contains("исполнитель"));
        assertEquals(executor.id(), saved(task).dispute().openedBy());
        assertEquals(TaskListing.Status.DISPUTED, saved(task).status());
    }

    @Test
    void disputedTaskHasNoActions() {
        TaskListing task = inStatus(TaskListing.Status.IN_REVIEW);
        service.openDispute(executor, task.id(), "Заказчик молчит");
        open(customer, "4", "1");
        assertTrue(output().contains("Причина спора"));
        assertFalse(output().contains("Принять работу"));
        assertFalse(output().contains("Открыть спор"));
    }

    @Test
    void openingSectionAcceptsOverdueWork() throws SQLException {
        DataSource source = TestDatabase.source();
        TestDatabase.insert(source, customer);
        TestDatabase.insert(source, executor);
        JdbcTasksRepository stored = new JdbcTasksRepository(source);
        JdbcUserRepository storedUsers = new JdbcUserRepository(source);
        DefaultTaskService jdbcService = new DefaultTaskService(stored, profiles, storedUsers, reviews,
                new DefaultAccountService(profiles, reviews, new InMemoryDealConfirmationChecker(stored)), notifications);
        TaskListing task = stored.create(customer.id(), details());
        stored.changeStatus(task.id(), TaskListing.Status.OPEN, TaskListing.Status.IN_PROGRESS, executor.id());
        stored.changeStatus(task.id(), TaskListing.Status.IN_PROGRESS, TaskListing.Status.IN_REVIEW, executor.id());
        try (Connection connection = source.getConnection()) {
            connection.createStatement().executeUpdate("UPDATE tasks SET submitted_at = submitted_at - INTERVAL '4 days'");
        }

        new DefaultTaskController(jdbcService, storedUsers, moderation, screen()).open(customer);

        assertEquals(TaskListing.Status.COMPLETED, stored.findById(task.id()).orElseThrow().status());
        assertEquals("Задание «Помочь с Java»: заказчик не проверил работу за 3 дня, задание завершено автоматически",
                notifications.findAll(executor.id()).getFirst().text());
    }
}
