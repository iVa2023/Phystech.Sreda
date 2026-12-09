package phystechsreda.service.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.account.InMemoryDealConfirmationChecker;
import phystechsreda.repository.account.InMemoryReviewRepository;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.service.account.DefaultAccountService;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.support.TestUsers;

class DefaultTaskServiceDisputesTest {
    private final InMemoryTasksRepository tasks = new InMemoryTasksRepository();
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryReviewRepository reviews = new InMemoryReviewRepository();
    private final DefaultNotificationService notifications =
            new DefaultNotificationService(new InMemoryNotificationRepository());
    private final DefaultTaskService service = new DefaultTaskService(tasks, profiles, users, reviews,
            new DefaultAccountService(profiles, reviews, new InMemoryDealConfirmationChecker(tasks)), notifications);
    private final User customer = TestUsers.user(1);
    private final User executor = TestUsers.user(2);
    private final User other = TestUsers.user(3);
    private final User moderator = TestUsers.moderator(4);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(customer));
        users.insert(TestUsers.stored(executor));
        users.insert(TestUsers.stored(other));
        users.insert(TestUsers.stored(moderator));
    }

    private TaskListing inProgress() {
        TaskListing task = service.publish(customer, new TaskListing.Details("Помочь с Java", "Разобрать лабу",
                "Программирование", OffsetDateTime.now().plusDays(3), null, List.of(), null,
                TaskListing.RewardKind.FREE, null, null));
        service.apply(executor, task.id(), "");
        service.chooseExecutor(customer, task.id(), executor.id());
        return task;
    }

    private TaskListing overdue() {
        TaskListing task = inProgress();
        tasks.changeDeadline(task.id(), OffsetDateTime.now().minusDays(1));
        return task;
    }

    private TaskListing inReview() {
        TaskListing task = inProgress();
        service.markReady(executor, task.id());
        return task;
    }

    private TaskListing disputed() {
        TaskListing task = inReview();
        service.openDispute(customer, task.id(), "Работа не доделана");
        return task;
    }

    private TaskListing saved(TaskListing task) {
        return tasks.findById(task.id()).orElseThrow();
    }

    private String latest(User user) {
        return notifications.findAll(user.id()).getFirst().text();
    }

    private String error(Runnable action) {
        return assertThrows(RuntimeException.class, action::run).getMessage();
    }

    @Test
    void customerReportsMissedDeadline() {
        TaskListing task = overdue();
        service.reportMissedDeadline(customer, task.id(), " Не выходит на связь ");
        TaskListing changed = saved(task);
        assertEquals(TaskListing.Status.DISPUTED, changed.status());
        assertEquals(executor.id(), changed.assigneeId());
        assertEquals(new TaskListing.Dispute(customer.id(), "Срыв срока: Не выходит на связь"), changed.dispute());
        assertEquals("Задание «Помочь с Java»: заказчик сообщил о срыве срока. Спор рассмотрит модератор",
                latest(executor));
    }

    @Test
    void missedDeadlineCanBeReportedDuringRework() {
        TaskListing task = inReview();
        service.returnForRework(customer, task.id());
        tasks.changeDeadline(task.id(), OffsetDateTime.now().minusHours(1));
        service.reportMissedDeadline(customer, task.id(), "Не исправил");
        assertEquals(TaskListing.Status.DISPUTED, saved(task).status());
    }

    @Test
    void deadlineMustHavePassed() {
        TaskListing task = inProgress();
        assertEquals("Срок ещё не прошёл.", error(() -> service.reportMissedDeadline(customer, task.id(), "Долго")));
        assertEquals(TaskListing.Status.IN_PROGRESS, saved(task).status());
    }

    @Test
    void missedDeadlineNeedsTaskInWork() {
        TaskListing task = inReview();
        tasks.changeDeadline(task.id(), OffsetDateTime.now().minusDays(1));
        assertEquals("Сообщить о срыве срока можно, пока задание в работе.",
                error(() -> service.reportMissedDeadline(customer, task.id(), "Долго")));
    }

    @Test
    void onlyCustomerReportsMissedDeadline() {
        TaskListing task = overdue();
        assertEquals("Это может сделать только автор задания.",
                error(() -> service.reportMissedDeadline(executor, task.id(), "Долго")));
    }

    @Test
    void missedDeadlineNeedsReason() {
        TaskListing task = overdue();
        assertEquals("Опишите, что случилось.", error(() -> service.reportMissedDeadline(customer, task.id(), "  ")));
        assertEquals("Опишите, что случилось.", error(() -> service.reportMissedDeadline(customer, task.id(), null)));
        assertEquals(TaskListing.Status.IN_PROGRESS, saved(task).status());
    }

    @Test
    void customerOpensDisputeInReview() {
        TaskListing task = disputed();
        assertEquals(TaskListing.Status.DISPUTED, saved(task).status());
        assertEquals(new TaskListing.Dispute(customer.id(), "Работа не доделана"), saved(task).dispute());
        assertEquals("Задание «Помочь с Java»: заказчик открыл спор по приёмке работы. Спор рассмотрит модератор",
                latest(executor));
    }

    @Test
    void executorOpensDisputeInReview() {
        TaskListing task = inReview();
        service.openDispute(executor, task.id(), "Заказчик молчит");
        assertEquals(executor.id(), saved(task).dispute().openedBy());
        assertEquals("Задание «Помочь с Java»: исполнитель открыл спор по приёмке работы. Спор рассмотрит модератор",
                latest(customer));
    }

    @Test
    void disputeNeedsWorkInReview() {
        TaskListing task = inProgress();
        assertEquals("Открыть спор можно, пока работа на проверке.",
                error(() -> service.openDispute(customer, task.id(), "Плохо")));
    }

    @Test
    void outsiderCannotOpenDispute() {
        TaskListing task = inReview();
        assertEquals("Открыть спор могут только заказчик и исполнитель.",
                error(() -> service.openDispute(other, task.id(), "Плохо")));
    }

    @Test
    void disputeNeedsReason() {
        TaskListing task = inReview();
        assertEquals("Опишите, что случилось.", error(() -> service.openDispute(executor, task.id(), "")));
        assertEquals(TaskListing.Status.IN_REVIEW, saved(task).status());
    }

    @Test
    void moderatorSeesDisputedTasks() {
        inProgress();
        TaskListing task = disputed();
        assertEquals(List.of(saved(task)), service.findDisputes(moderator));
    }

    @Test
    void onlyModeratorSeesDisputes() {
        assertEquals("Действие доступно только модератору.", error(() -> service.findDisputes(customer)));
        assertEquals("Действие доступно только модератору.", error(() -> service.findDisputes(null)));
    }

    @Test
    void moderatorCompletesTask() {
        TaskListing task = disputed();
        service.decideDispute(moderator, task.id(), TaskListing.Status.COMPLETED, null);
        TaskListing done = saved(task);
        assertEquals(TaskListing.Status.COMPLETED, done.status());
        assertEquals(executor.id(), done.assigneeId());
        assertNull(done.dispute());
        assertTrue(service.canReview(customer.id(), done));
        String text = "Задание «Помочь с Java»: модератор засчитал выполнение, задание завершено";
        assertEquals(text, latest(customer));
        assertEquals(text, latest(executor));
    }

    @Test
    void moderatorCompletesTaskAfterMissedDeadline() {
        TaskListing task = overdue();
        service.reportMissedDeadline(customer, task.id(), "Не сдал");
        service.decideDispute(moderator, task.id(), TaskListing.Status.COMPLETED, null);
        assertEquals(TaskListing.Status.COMPLETED, saved(task).status());
    }

    @Test
    void moderatorReturnsTaskToWorkWithNewDeadline() {
        TaskListing task = disputed();
        OffsetDateTime deadline = LocalDate.now().plusDays(7).atTime(23, 59)
                .atZone(ZoneId.systemDefault()).toOffsetDateTime();
        service.decideDispute(moderator, task.id(), TaskListing.Status.IN_PROGRESS, deadline);
        TaskListing changed = saved(task);
        assertEquals(TaskListing.Status.IN_PROGRESS, changed.status());
        assertEquals(executor.id(), changed.assigneeId());
        assertTrue(deadline.isEqual(changed.details().deadlineAt()));
        String day = deadline.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
        assertEquals("Задание «Помочь с Java»: модератор вернул задание в работу, новый срок до " + day,
                latest(executor));
    }

    @Test
    void moderatorReturnsTaskToWorkWithOldDeadline() {
        TaskListing task = disputed();
        OffsetDateTime deadline = saved(task).details().deadlineAt();
        service.decideDispute(moderator, task.id(), TaskListing.Status.IN_PROGRESS, null);
        assertEquals(deadline, saved(task).details().deadlineAt());
        assertEquals("Задание «Помочь с Java»: модератор вернул задание в работу", latest(customer));
    }

    @Test
    void moderatorCancelsTask() {
        TaskListing task = disputed();
        service.decideDispute(moderator, task.id(), TaskListing.Status.CANCELLED, null);
        TaskListing cancelled = saved(task);
        assertEquals(TaskListing.Status.CANCELLED, cancelled.status());
        assertNull(cancelled.assigneeId());
        assertEquals("Задание «Помочь с Java»: модератор отменил задание", latest(executor));
        assertEquals("Задание «Помочь с Java»: модератор отменил задание", latest(customer));
    }

    @Test
    void pastDeadlineIsRejectedInDecision() {
        TaskListing task = disputed();
        assertEquals("Этот срок уже прошёл. Нужна дата в будущем.", error(() -> service.decideDispute(moderator,
                task.id(), TaskListing.Status.IN_PROGRESS, OffsetDateTime.now().minusDays(1))));
        assertEquals(TaskListing.Status.DISPUTED, saved(task).status());
    }

    @Test
    void unknownDecisionIsRejected() {
        TaskListing task = disputed();
        assertEquals("Такого решения нет.",
                error(() -> service.decideDispute(moderator, task.id(), TaskListing.Status.REWORK, null)));
    }

    @Test
    void decidedDisputeCannotBeDecidedAgain() {
        TaskListing task = disputed();
        service.decideDispute(moderator, task.id(), TaskListing.Status.COMPLETED, null);
        assertEquals("Спор по этому заданию уже решён.",
                error(() -> service.decideDispute(moderator, task.id(), TaskListing.Status.CANCELLED, null)));
    }

    @Test
    void onlyModeratorDecides() {
        TaskListing task = disputed();
        assertEquals("Действие доступно только модератору.",
                error(() -> service.decideDispute(customer, task.id(), TaskListing.Status.COMPLETED, null)));
        assertEquals(TaskListing.Status.DISPUTED, saved(task).status());
    }

    @Test
    void reviewIsAcceptedAutomaticallyAfterThreeDays() {
        TaskListing task = inReview();
        service.tick(OffsetDateTime.now().plusDays(3).plusMinutes(1));
        assertEquals(TaskListing.Status.COMPLETED, saved(task).status());
        String text = "Задание «Помочь с Java»: заказчик не проверил работу за 3 дня, задание завершено автоматически";
        assertEquals(text, latest(customer));
        assertEquals(text, latest(executor));
    }

    @Test
    void reviewWaitsForThreeDays() {
        TaskListing task = inReview();
        service.tick(OffsetDateTime.now().plusDays(2));
        assertEquals(TaskListing.Status.IN_REVIEW, saved(task).status());
    }

    @Test
    void disputedTaskIsNotCompletedByTime() {
        TaskListing task = disputed();
        service.tick(OffsetDateTime.now().plusDays(4));
        assertEquals(TaskListing.Status.DISPUTED, saved(task).status());
    }

    @Test
    void reworkIsNotCompletedByTime() {
        TaskListing task = inReview();
        service.returnForRework(customer, task.id());
        service.tick(OffsetDateTime.now().plusDays(4));
        assertEquals(TaskListing.Status.REWORK, saved(task).status());
    }
}
