package phystechsreda.controller.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.account.InMemoryDealConfirmationChecker;
import phystechsreda.repository.account.InMemoryReviewRepository;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.moderation.InMemoryComplaintRepository;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.service.account.DefaultAccountService;
import phystechsreda.service.moderation.DefaultModerationService;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.service.tasks.DefaultTaskService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestUsers;

class TaskDisputesControllerTest extends ConsoleTest {
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryTasksRepository tasks = new InMemoryTasksRepository();
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryReviewRepository reviews = new InMemoryReviewRepository();
    private final DefaultTaskService service = new DefaultTaskService(tasks, profiles, users, reviews,
            new DefaultAccountService(profiles, reviews, new InMemoryDealConfirmationChecker(tasks)),
            new DefaultNotificationService(new InMemoryNotificationRepository()));
    private final DefaultModerationService moderation = new DefaultModerationService(
            new InMemoryComplaintRepository(), users, tasks, new InMemoryEventsRepository(), null,
            new DefaultNotificationService(new InMemoryNotificationRepository()));
    private final User customer = TestUsers.user(1);
    private final User executor = TestUsers.user(2);
    private final User moderator = TestUsers.moderator(3);
    private TaskListing task;

    @BeforeEach
    void createDispute() {
        users.insert(TestUsers.stored(customer));
        users.insert(TestUsers.stored(executor));
        users.insert(TestUsers.stored(moderator));
        task = tasks.create(customer.id(), new TaskListing.Details("Помочь с Java", "Разобрать лабораторную",
                "Программирование", OffsetDateTime.now().plusDays(1), null, List.of(), null,
                TaskListing.RewardKind.FREE, null, null));
        tasks.changeStatus(task.id(), TaskListing.Status.OPEN, TaskListing.Status.IN_REVIEW, executor.id());
        service.openDispute(customer, task.id(), "Работа не доделана");
    }

    private void open(String... lines) {
        new TaskDisputesController(service, moderation, screen(lines)).open(moderator);
    }

    private TaskListing saved() {
        return tasks.findById(task.id()).orElseThrow();
    }

    private LocalDateTime savedDeadline() {
        return saved().details().deadlineAt().atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    @Test
    void constructorRejectsMissingArguments() {
        assertThrows(NullPointerException.class, () -> new TaskDisputesController(null, moderation, screen()));
        assertThrows(NullPointerException.class, () -> new TaskDisputesController(service, null, screen()));
        assertThrows(NullPointerException.class, () -> new TaskDisputesController(service, moderation, null));
    }

    @Test
    void emptyListIsExplained() {
        service.decideDispute(moderator, task.id(), TaskListing.Status.COMPLETED, null);
        open("");
        assertTrue(output().contains("Модерация / Споры по заданиям"));
        assertTrue(output().contains("Открытых споров нет."));
    }

    @Test
    void disputeShowsBothSidesAndReason() {
        open("1");
        assertTrue(output().contains("Помочь с Java — открыл заказчик — Работа не доделана"));
        assertTrue(output().contains("Модерация / Спор по заданию"));
        assertTrue(output().contains("Пользователь Номер1, user01@phystech.edu"));
        assertTrue(output().contains("Пользователь Номер2, user02@phystech.edu"));
        assertTrue(output().contains("Засчитать выполнение"));
        assertTrue(output().contains("Заблокировать исполнителя"));
    }

    @Test
    void moderatorCompletesTask() {
        open("1", "1", "");
        assertTrue(output().contains("Выполнение засчитано, задание завершено."));
        assertTrue(output().contains("Открытых споров нет."));
        assertEquals(TaskListing.Status.COMPLETED, saved().status());
    }

    @Test
    void moderatorReturnsTaskWithOldDeadline() {
        LocalDateTime deadline = savedDeadline();
        open("1", "2", "1");
        assertTrue(output().contains("Какой срок дать исполнителю?"));
        assertTrue(output().contains("Задание возвращено в работу."));
        assertEquals(TaskListing.Status.IN_PROGRESS, saved().status());
        assertEquals(deadline, savedDeadline());
    }

    @Test
    void moderatorGivesThreeMoreDays() {
        open("1", "2", "2");
        assertEquals(LocalDate.now().plusDays(3).atTime(23, 59), savedDeadline());
    }

    @Test
    void moderatorGivesOneMoreWeek() {
        open("1", "2", "3");
        assertEquals(LocalDate.now().plusDays(7).atTime(23, 59), savedDeadline());
    }

    @Test
    void leavingDeadlineKeepsDispute() {
        open("1", "2", "0");
        assertEquals(TaskListing.Status.DISPUTED, saved().status());
    }

    @Test
    void moderatorCancelsTask() {
        open("1", "3");
        assertTrue(output().contains("Задание отменено."));
        assertEquals(TaskListing.Status.CANCELLED, saved().status());
        assertNull(saved().assigneeId());
    }

    @Test
    void moderatorBlocksCustomer() {
        open("1", "4", "Обман");
        assertTrue(output().contains("За что блокируете пользователя?"));
        assertTrue(output().contains("Пользователь заблокирован. Теперь примите решение по спору."));
        assertTrue(output().contains("user01@phystech.edu — заблокирован"));
        assertEquals("Обман", users.findById(customer.id()).orElseThrow().user().blockReason());
        assertEquals(TaskListing.Status.DISPUTED, saved().status());
    }

    @Test
    void moderatorBlocksExecutor() {
        open("1", "5", "Сорвал срок");
        assertEquals("Сорвал срок", users.findById(executor.id()).orElseThrow().user().blockReason());
    }

    @Test
    void emptyBlockReasonIsAskedAgain() {
        open("1", "4", "", "Обман");
        assertTrue(output().contains("Причина не может быть пустой."));
        assertTrue(users.findById(customer.id()).orElseThrow().user().blocked());
    }

    @Test
    void leavingBlockReasonBlocksNobody() {
        open("1", "4", "0");
        assertNull(users.findById(customer.id()).orElseThrow().user().blockReason());
    }

    @Test
    void blockErrorIsShown() {
        open("1", "4", "Обман", "4", "Снова");
        assertTrue(output().contains("Пользователь уже заблокирован."));
    }

    @Test
    void onlyModeratorOpensDisputes() {
        TaskDisputesController controller = new TaskDisputesController(service, moderation, screen());
        assertThrows(IllegalStateException.class, () -> controller.open(customer));
    }
}
