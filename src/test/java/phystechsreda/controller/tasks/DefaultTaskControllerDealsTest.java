package phystechsreda.controller.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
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

class DefaultTaskControllerDealsTest extends ConsoleTest {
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
    private final User other = TestUsers.user(3);
    private final LocalDateTime deadline = LocalDate.now().plusDays(3).atTime(18, 0);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(customer));
        users.insert(TestUsers.stored(executor));
        users.insert(TestUsers.stored(other));
    }

    private void open(User user, String... lines) {
        new DefaultTaskController(service, users, moderation, screen(lines)).open(user);
    }

    private TaskListing.Details details(String room, List<String> skills, BigDecimal minRating,
                                        TaskListing.RewardKind reward, String barter) {
        return new TaskListing.Details("Помочь с Java", "Разобрать лабораторную", "Программирование",
                deadline.atZone(ZoneId.systemDefault()).toOffsetDateTime(), room, skills, minRating, reward, null,
                barter);
    }

    private TaskListing addTask(BigDecimal minRating) {
        return tasks.create(customer.id(), details(null, List.of(), minRating, TaskListing.RewardKind.FREE, null));
    }

    private TaskListing withApplication(BigDecimal minRating) {
        TaskListing task = addTask(minRating);
        tasks.saveApplications(task.id(), List.of(new TaskListing.Application(executor.id(), "Сделаю вечером")));
        return task;
    }

    private TaskListing inStatus(TaskListing.Status status, User assignee) {
        TaskListing task = withApplication(null);
        tasks.changeStatus(task.id(), TaskListing.Status.OPEN, status, assignee.id());
        return task;
    }

    private TaskListing saved(TaskListing task) {
        return tasks.findById(task.id()).orElseThrow();
    }

    private void addApplications(TaskListing task, int count) {
        List<TaskListing.Application> applications = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            applications.add(new TaskListing.Application(UUID.randomUUID(), ""));
        }
        tasks.saveApplications(task.id(), applications);
    }

    private void addPerformerReview(int rating) {
        reviews.save(new Review(UUID.randomUUID(), other.id(), executor.id(), UUID.randomUUID(),
                ReviewRole.PERFORMER, rating, "", null, false, false));
    }

    private String day(LocalDateTime dateTime) {
        return dateTime.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
    }

    private LocalDateTime savedDeadline(TaskListing task) {
        OffsetDateTime saved = saved(task).details().deadlineAt();
        return saved.atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    @Test
    void applyFromCatalogSavesMessage() {
        TaskListing task = addTask(null);
        open(executor, "1", "1", "1", "Сделаю вечером");
        assertTrue(output().contains("Что написать заказчику?"));
        assertTrue(output().contains("Отклик отправлен. Ответ заказчика смотрите в пункте «Моя работа»."));
        assertEquals("Сделаю вечером", saved(task).applicationOf(executor.id()).message());
    }

    @Test
    void applyWithoutMessage() {
        TaskListing task = addTask(null);
        open(executor, "1", "1", "1", "");
        assertTrue(output().contains("Enter — без сообщения"));
        assertEquals("", saved(task).applicationOf(executor.id()).message());
    }

    @Test
    void leavingMessageSendsNothing() {
        TaskListing task = addTask(null);
        open(executor, "1", "1", "1", "0");
        assertTrue(saved(task).applications().isEmpty());
    }

    @Test
    void applyErrorIsShownInCatalog() {
        TaskListing task = addTask(new BigDecimal("4"));
        open(executor, "1", "1", "1");
        assertTrue(output().contains("Нужен рейтинг исполнителя не ниже 4, а оценок пока нет."));
        assertTrue(saved(task).applications().isEmpty());
    }

    @Test
    void catalogCardOffersWithdraw() {
        TaskListing task = withApplication(null);
        open(executor, "1", "1", "1");
        assertTrue(output().contains("Ваш отклик"));
        assertTrue(output().contains("«Сделаю вечером»"));
        assertTrue(output().contains("Отклик отозван."));
        assertTrue(saved(task).applications().isEmpty());
    }

    @Test
    void myTasksCountApplications() {
        addApplications(addTask(null), 1);
        addApplications(addTask(null), 2);
        addApplications(addTask(null), 5);
        open(customer, "4");
        assertTrue(output().contains("Помочь с Java — Открыто — 1 отклик\n"));
        assertTrue(output().contains("Помочь с Java — Открыто — 2 отклика\n"));
        assertTrue(output().contains("Помочь с Java — Открыто — 5 откликов\n"));
    }

    @Test
    void myTasksShowTaskInWorkWithoutApplications() {
        inStatus(TaskListing.Status.IN_PROGRESS, executor);
        open(customer, "4");
        assertTrue(output().contains("Помочь с Java — В работе\n"));
    }

    @Test
    void myTasksShowReopenedTask() {
        TaskListing task = inStatus(TaskListing.Status.IN_PROGRESS, executor);
        tasks.changeStatus(task.id(), TaskListing.Status.IN_PROGRESS, TaskListing.Status.REOPENED, null);
        open(customer, "4");
        assertTrue(output().contains("Помочь с Java — Открыто снова — 1 отклик\n"));
    }

    @Test
    void editWithPassedDeadlineAsksForNewOne() {
        TaskListing task = addTask(null);
        tasks.changeDeadline(task.id(), OffsetDateTime.now().minusDays(1));
        open(customer, "4", "1", "2", "9");
        assertTrue(output().contains("Этот срок уже прошёл. Нужна дата в будущем."));
        assertTrue(saved(task).details().deadlineAt().isBefore(OffsetDateTime.now()));
    }

    @Test
    void customerChoosesExecutor() {
        TaskListing task = withApplication(null);
        open(customer, "4", "1", "1", "1");
        assertTrue(output().contains("Выберите исполнителя из тех, кто откликнулся."));
        assertTrue(output().contains("Пользователь Номер2 — нет оценок — «Сделаю вечером»"));
        assertTrue(output().contains("Исполнитель выбран: Пользователь Номер2, +79000000002. Задание в работе."));
        assertTrue(output().contains("Исполнитель выполняет задание. Его телефон указан выше."));
        assertEquals(TaskListing.Status.IN_PROGRESS, saved(task).status());
        assertEquals(executor.id(), saved(task).assigneeId());
    }

    @Test
    void applicantRatingIsShown() {
        withApplication(null);
        addPerformerReview(4);
        addPerformerReview(5);
        open(customer, "4", "1", "1");
        assertTrue(output().contains("Пользователь Номер2 — рейтинг 4.50 — «Сделаю вечером»"));
    }

    @Test
    void unknownApplicantIsShownAsUnknown() {
        addApplications(addTask(null), 1);
        open(customer, "4", "1", "1");
        assertTrue(output().contains("неизвестен — нет оценок — без сообщения"));
    }

    @Test
    void leavingApplicantsChoosesNobody() {
        TaskListing task = withApplication(null);
        open(customer, "4", "1", "1", "0");
        assertEquals(TaskListing.Status.OPEN, saved(task).status());
    }

    @Test
    void choiceErrorIsShown() {
        TaskListing task = withApplication(new BigDecimal("4"));
        open(customer, "4", "1", "1", "1");
        assertTrue(output().contains("Нужен рейтинг исполнителя не ниже 4, а оценок пока нет."));
        assertEquals(TaskListing.Status.OPEN, saved(task).status());
    }

    @Test
    void taskWithoutApplicationsHasNoChoice() {
        addTask(null);
        open(customer, "4", "1");
        assertTrue(output().contains("Откликов пока нет. Когда они появятся, выберите исполнителя."));
        assertFalse(output().contains("Выбрать исполнителя"));
        assertTrue(output().contains("Изменить"));
    }

    @Test
    void customerEditsTask() {
        TaskListing task = addTask(null);
        open(customer, "4", "1", "2", "1", "Помочь с Python", "9");
        assertTrue(output().contains("Задания / Изменение задания — проверка"));
        assertTrue(output().contains("Сохранить изменения"));
        assertTrue(output().contains("Изменения сохранены."));
        assertEquals("Помочь с Python", saved(task).details().title());
    }

    @Test
    void leavingEditSavesNothing() {
        TaskListing task = addTask(null);
        open(customer, "4", "1", "2", "0");
        assertTrue(output().contains("Изменения не сохранены."));
        assertEquals("Помочь с Java", saved(task).details().title());
    }

    @Test
    void editFormKeepsExistingValues() {
        TaskListing task = tasks.create(customer.id(), details("6-412", List.of("JAVA"), new BigDecimal("4"),
                TaskListing.RewardKind.BARTER, "настольная игра"));
        open(customer, "4", "1", "2", "9");
        assertTrue(output().contains("Задания / Изменение задания — проверка"));
        assertTrue(output().contains("6-412"));
        assertTrue(output().contains("бартер: настольная игра"));
        assertTrue(output().contains("до " + day(deadline)));
        assertEquals("настольная игра", saved(task).details().barterDescription());
        assertEquals(List.of("JAVA"), saved(task).details().requiredSkills());
    }

    @Test
    void customerCancelsTask() {
        TaskListing task = addTask(null);
        open(customer, "4", "1", "3", "1");
        assertTrue(output().contains("Снять задание с публикации?"));
        assertTrue(output().contains("Задание снято с публикации."));
        assertEquals(TaskListing.Status.CANCELLED, saved(task).status());
    }

    @Test
    void cancelCanBeDeclined() {
        TaskListing task = addTask(null);
        open(customer, "4", "1", "3", "0");
        assertTrue(output().contains("Снять задание с публикации?"));
        assertEquals(TaskListing.Status.OPEN, saved(task).status());
    }

    @Test
    void customerExtendsDeadline() {
        TaskListing task = inStatus(TaskListing.Status.IN_PROGRESS, executor);
        open(customer, "4", "1", "1", "4");
        LocalDateTime later = LocalDate.now().plusDays(7).atTime(23, 59);
        assertTrue(output().contains("Задания / Помочь с Java — новый срок"));
        assertTrue(output().contains("Срок продлён: до " + day(later) + "."));
        assertEquals(later, savedDeadline(task));
    }

    @Test
    void earlierDeadlineIsRejected() {
        TaskListing task = inStatus(TaskListing.Status.IN_PROGRESS, executor);
        open(customer, "4", "1", "1", "2");
        assertTrue(output().contains("Новый срок должен быть позже текущего."));
        assertEquals(deadline, savedDeadline(task));
    }

    @Test
    void leavingDeadlineKeepsIt() {
        TaskListing task = inStatus(TaskListing.Status.IN_PROGRESS, executor);
        open(customer, "4", "1", "1", "0");
        assertEquals(deadline, savedDeadline(task));
    }

    @Test
    void customerAcceptsWork() {
        TaskListing task = inStatus(TaskListing.Status.IN_REVIEW, executor);
        open(customer, "4", "1", "1");
        assertTrue(output().contains("Исполнитель сообщил, что работа готова."));
        assertTrue(output().contains("Работа принята, задание завершено."));
        assertTrue(output().contains("Задание завершено. Оставьте отзыв об исполнителе."));
        assertEquals(TaskListing.Status.COMPLETED, saved(task).status());
    }

    @Test
    void customerReturnsWork() {
        TaskListing task = inStatus(TaskListing.Status.IN_REVIEW, executor);
        open(customer, "4", "1", "2");
        assertTrue(output().contains("Задание возвращено на доработку."));
        assertTrue(output().contains("Исполнитель исправляет работу и снова отметит, когда она будет готова."));
        assertEquals(TaskListing.Status.REWORK, saved(task).status());
    }

    @Test
    void customerLeavesReview() {
        inStatus(TaskListing.Status.COMPLETED, executor);
        open(customer, "4", "1", "1", "5", "Спасибо");
        assertTrue(output().contains("Отлично"));
        assertTrue(output().contains("Спасибо, отзыв сохранён."));
        assertTrue(output().contains("Задание завершено.\n"));
        Review review = reviews.findByTargetUserId(executor.id()).getFirst();
        assertEquals(ReviewRole.PERFORMER, review.targetRole());
        assertEquals(5, review.rating());
        assertEquals("Спасибо", review.comment());
    }

    @Test
    void reviewWithoutComment() {
        inStatus(TaskListing.Status.COMPLETED, executor);
        open(customer, "4", "1", "1", "3", "");
        assertEquals("", reviews.findByTargetUserId(executor.id()).getFirst().comment());
    }

    @Test
    void leavingRatingSavesNoReview() {
        inStatus(TaskListing.Status.COMPLETED, executor);
        open(customer, "4", "1", "1", "0");
        assertTrue(reviews.findByTargetUserId(executor.id()).isEmpty());
    }

    @Test
    void leavingCommentSavesNoReview() {
        inStatus(TaskListing.Status.COMPLETED, executor);
        open(customer, "4", "1", "1", "5", "0");
        assertTrue(reviews.findByTargetUserId(executor.id()).isEmpty());
    }

    @Test
    void emptyWorkExplainsWhatAppearsThere() {
        open(executor, "5");
        assertTrue(output().contains("Здесь появятся задания, на которые вы откликнулись или куда вас пригласили."));
    }

    @Test
    void workShowsApplication() {
        withApplication(null);
        open(executor, "5", "1");
        assertTrue(output().contains("Помочь с Java — Открыто — ваш отклик"));
        assertTrue(output().contains("Пользователь Номер1, +79000000001"));
        assertTrue(output().contains("Заказчик ещё не выбрал исполнителя."));
        assertTrue(output().contains("Отозвать отклик"));
    }

    @Test
    void executorWithdrawsFromWork() {
        TaskListing task = withApplication(null);
        open(executor, "5", "1", "1");
        assertTrue(output().contains("Отклик на задание «Помочь с Java» отозван."));
        assertTrue(saved(task).applications().isEmpty());
    }

    @Test
    void executorMarksWorkReady() {
        TaskListing task = inStatus(TaskListing.Status.IN_PROGRESS, executor);
        open(executor, "5", "1", "1");
        assertTrue(output().contains("Помочь с Java — В работе — вы исполнитель"));
        assertTrue(output().contains("Выполните задание и отметьте, что работа готова."));
        assertTrue(output().contains("Отмечено: работа готова. Заказчик её проверит."));
        assertTrue(output().contains("Заказчик проверяет работу."));
        assertEquals(TaskListing.Status.IN_REVIEW, saved(task).status());
    }

    @Test
    void executorRefusesTask() {
        TaskListing task = inStatus(TaskListing.Status.IN_PROGRESS, executor);
        open(executor, "5", "1", "2");
        assertTrue(output().contains("Вы отказались от задания «Помочь с Java». Оно снова открыто для откликов."));
        assertEquals(TaskListing.Status.REOPENED, saved(task).status());
        assertNull(saved(task).assigneeId());
    }

    @Test
    void executorSeesRework() {
        inStatus(TaskListing.Status.REWORK, executor);
        open(executor, "5", "1");
        assertTrue(output().contains("Заказчик вернул работу на доработку."));
        assertTrue(output().contains("Работа готова"));
    }

    @Test
    void executorReviewsCustomer() {
        inStatus(TaskListing.Status.COMPLETED, executor);
        open(executor, "5", "1", "1", "4", "");
        assertTrue(output().contains("Задание завершено. Оставьте отзыв о заказчике."));
        Review review = reviews.findByTargetUserId(customer.id()).getFirst();
        assertEquals(ReviewRole.CUSTOMER, review.targetRole());
        assertEquals(4, review.rating());
    }

    @Test
    void otherExecutorWasChosen() {
        inStatus(TaskListing.Status.IN_PROGRESS, other);
        open(executor, "5", "1");
        assertTrue(output().contains("Помочь с Java — В работе — выбран другой исполнитель"));
        assertTrue(output().contains("Заказчик выбрал другого исполнителя."));
        assertFalse(output().contains("Работа готова"));
    }

    @Test
    void cancelledTaskStaysInWork() {
        TaskListing task = withApplication(null);
        tasks.withdraw(task.id(), customer.id());
        open(executor, "5", "1");
        assertTrue(output().contains("Помочь с Java — Отменено — ваш отклик"));
        assertTrue(output().contains("Задание снято с публикации."));
    }
}
