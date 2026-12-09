package phystechsreda.service.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.AccountStatus;
import phystechsreda.model.account.ModerationStanding;
import phystechsreda.model.account.RestrictionType;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.model.auth.School;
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

class DefaultTaskServiceDealsTest {
    private final InMemoryTasksRepository tasks = new InMemoryTasksRepository();
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryReviewRepository reviews = new InMemoryReviewRepository();
    private final DefaultNotificationService notifications =
            new DefaultNotificationService(new InMemoryNotificationRepository());
    private final DefaultAccountService accounts = new DefaultAccountService(profiles, reviews,
            new InMemoryDealConfirmationChecker(tasks));
    private final DefaultTaskService service = new DefaultTaskService(tasks, profiles, users, reviews, accounts,
            notifications);
    private final User customer = TestUsers.user(1);
    private final User executor = TestUsers.user(2);
    private final User other = TestUsers.user(3);
    private final OffsetDateTime deadline = OffsetDateTime.now().plusDays(3);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(customer));
        users.insert(TestUsers.stored(executor));
        users.insert(TestUsers.stored(other));
    }

    private TaskListing.Details details(String title, BigDecimal minRating) {
        return new TaskListing.Details(title, "Нужно разобрать лабораторную", "Программирование", deadline,
                null, List.of(), minRating, TaskListing.RewardKind.FREE, null, null);
    }

    private TaskListing publish(BigDecimal minRating) {
        return service.publish(customer, details("Помочь с Java", minRating));
    }

    private TaskListing applied() {
        TaskListing task = publish(null);
        service.apply(executor, task.id(), "Сделаю вечером");
        return task;
    }

    private TaskListing inProgress() {
        TaskListing task = applied();
        service.chooseExecutor(customer, task.id(), executor.id());
        return task;
    }

    private TaskListing inReview() {
        TaskListing task = inProgress();
        service.markReady(executor, task.id());
        return task;
    }

    private TaskListing completed() {
        TaskListing task = inReview();
        service.accept(customer, task.id());
        return task;
    }

    private TaskListing saved(TaskListing task) {
        return tasks.findById(task.id()).orElseThrow();
    }

    private void addReview(User target, ReviewRole role, int rating) {
        reviews.save(new Review(UUID.randomUUID(), other.id(), target.id(), UUID.randomUUID(), role, rating, "",
                null, false, false));
    }

    private void setStanding(User user, ModerationStanding standing) {
        profiles.save(AccountProfile.createFromRegistration(user.id(), user.name(), user.email(), user.phone())
                .withStanding(standing));
    }

    private String error(Runnable action) {
        return assertThrows(RuntimeException.class, action::run).getMessage();
    }

    @Test
    void unknownTaskIsNotFound() {
        assertEquals("Задание не найдено.", error(() -> service.findById(UUID.randomUUID())));
    }

    @Test
    void findWorkRequiresUser() {
        assertThrows(IllegalArgumentException.class, () -> service.findWork(null));
    }

    @Test
    void findWorkReturnsAppliedTasks() {
        TaskListing task = applied();
        assertEquals(List.of(saved(task)), service.findWork(executor.id()));
        assertTrue(service.findWork(other.id()).isEmpty());
    }

    @Test
    void applicationKeepsStrippedMessage() {
        TaskListing task = publish(null);
        service.apply(executor, task.id(), "  Сделаю вечером ");
        TaskListing.Application application = saved(task).applicationOf(executor.id());
        assertEquals("Сделаю вечером", application.message());
    }

    @Test
    void applicationWithoutMessageIsAllowed() {
        TaskListing task = publish(null);
        service.apply(executor, task.id(), null);
        assertEquals("", saved(task).applicationOf(executor.id()).message());
    }

    @Test
    void applicationsOfSeveralUsersAreKept() {
        TaskListing task = applied();
        service.apply(other, task.id(), "");
        assertEquals(2, saved(task).applications().size());
        assertEquals(TaskListing.Status.OPEN, saved(task).status());
    }

    @Test
    void checkCanApplyRequiresUser() {
        TaskListing task = publish(null);
        assertThrows(IllegalArgumentException.class, () -> service.checkCanApply(null, task.id()));
    }

    @Test
    void unverifiedUserCannotApply() {
        TaskListing task = publish(null);
        User unverified = new User(TestUsers.id(4), "user04@phystech.edu", "Иван Петров", "+79000000004",
                School.FPMI, 2, false);
        assertEquals("Подтвердите почту, чтобы откликаться на задания.",
                error(() -> service.apply(unverified, task.id(), "")));
    }

    @Test
    void customerCannotApplyToOwnTask() {
        TaskListing task = publish(null);
        assertEquals("Нельзя откликнуться на своё задание.", error(() -> service.apply(customer, task.id(), "")));
    }

    @Test
    void cancelledTaskTakesNoApplications() {
        TaskListing task = publish(null);
        service.cancel(customer, task.id());
        assertEquals("На это задание уже нельзя откликнуться.", error(() -> service.apply(executor, task.id(), "")));
    }

    @Test
    void hiddenTaskTakesNoApplications() {
        TaskListing task = publish(null);
        tasks.hide(task.id(), "Спам");
        assertEquals("На это задание уже нельзя откликнуться.", error(() -> service.apply(executor, task.id(), "")));
    }

    @Test
    void secondApplicationIsRejected() {
        TaskListing task = applied();
        assertEquals("Вы уже откликнулись на это задание.", error(() -> service.apply(executor, task.id(), "")));
        assertEquals(1, saved(task).applications().size());
    }

    @Test
    void restrictedUserCannotApply() {
        TaskListing task = publish(null);
        setStanding(executor, new ModerationStanding(AccountStatus.RESTRICTED, "Спам",
                Set.of(RestrictionType.CANNOT_APPLY)));
        assertEquals("Отклики на задания для этого аккаунта ограничены.",
                error(() -> service.apply(executor, task.id(), "")));
    }

    @Test
    void userWithoutContactsCannotApply() {
        TaskListing task = publish(null);
        profiles.save(AccountProfile.createDefault(executor.id()));
        assertEquals("Укажите Telegram или телефон в личном кабинете, чтобы откликаться на задания.",
                error(() -> service.apply(executor, task.id(), "")));
    }

    @Test
    void ratingThresholdBlocksUserWithoutReviews() {
        TaskListing task = publish(new BigDecimal("4"));
        assertEquals("Нужен рейтинг исполнителя не ниже 4, а оценок пока нет.",
                error(() -> service.apply(executor, task.id(), "")));
    }

    @Test
    void lowRatingShowsMissingPoints() {
        TaskListing task = publish(new BigDecimal("4.5"));
        addReview(executor, ReviewRole.PERFORMER, 3);
        addReview(executor, ReviewRole.PERFORMER, 4);
        assertEquals("Нужен рейтинг исполнителя не ниже 4.5, а сейчас 3.50: не хватает 1.00.",
                error(() -> service.apply(executor, task.id(), "")));
    }

    @Test
    void ratingEqualToThresholdIsEnough() {
        TaskListing task = publish(new BigDecimal("4.5"));
        addReview(executor, ReviewRole.PERFORMER, 4);
        addReview(executor, ReviewRole.PERFORMER, 5);
        service.apply(executor, task.id(), "");
        assertEquals(1, saved(task).applications().size());
    }

    @Test
    void customerReviewsDoNotCountForThreshold() {
        TaskListing task = publish(new BigDecimal("3"));
        addReview(executor, ReviewRole.CUSTOMER, 5);
        assertEquals("Нужен рейтинг исполнителя не ниже 3, а оценок пока нет.",
                error(() -> service.apply(executor, task.id(), "")));
    }

    @Test
    void performerRatingIsAverageOfPerformerReviews() {
        assertNull(service.performerRating(executor.id()));
        addReview(executor, ReviewRole.PERFORMER, 4);
        addReview(executor, ReviewRole.PERFORMER, 5);
        addReview(executor, ReviewRole.CUSTOMER, 1);
        assertEquals(new BigDecimal("4.50"), service.performerRating(executor.id()));
    }

    @Test
    void applicationCanBeWithdrawn() {
        TaskListing task = applied();
        service.withdrawApplication(executor, task.id());
        assertTrue(saved(task).applications().isEmpty());
    }

    @Test
    void withdrawWithoutApplicationIsRejected() {
        TaskListing task = publish(null);
        assertEquals("Вы не откликались на это задание.",
                error(() -> service.withdrawApplication(executor, task.id())));
    }

    @Test
    void withdrawAfterChoiceIsRejected() {
        TaskListing task = inProgress();
        assertEquals("Отозвать отклик можно, пока исполнитель не выбран.",
                error(() -> service.withdrawApplication(executor, task.id())));
    }

    @Test
    void chosenExecutorStartsWork() {
        TaskListing task = inProgress();
        assertEquals(TaskListing.Status.IN_PROGRESS, saved(task).status());
        assertEquals(executor.id(), saved(task).assigneeId());
    }

    @Test
    void onlyAuthorChoosesExecutor() {
        TaskListing task = applied();
        assertEquals("Это может сделать только автор задания.",
                error(() -> service.chooseExecutor(other, task.id(), executor.id())));
    }

    @Test
    void executorMustHaveApplied() {
        TaskListing task = applied();
        assertEquals("Этот пользователь не откликался на задание.",
                error(() -> service.chooseExecutor(customer, task.id(), other.id())));
    }

    @Test
    void executorIsChosenOnlyOnce() {
        TaskListing task = inProgress();
        assertEquals("Выбрать исполнителя можно только в открытом задании.",
                error(() -> service.chooseExecutor(customer, task.id(), executor.id())));
    }

    @Test
    void choiceChecksRatingAgain() {
        TaskListing task = applied();
        service.update(customer, task.id(), details("Помочь с Java", new BigDecimal("4")));
        assertEquals("Нужен рейтинг исполнителя не ниже 4, а оценок пока нет.",
                error(() -> service.chooseExecutor(customer, task.id(), executor.id())));
        assertEquals(TaskListing.Status.OPEN, saved(task).status());
    }

    @Test
    void refusalReopensTaskAndRemovesApplication() {
        TaskListing task = applied();
        service.apply(other, task.id(), "");
        service.chooseExecutor(customer, task.id(), executor.id());
        service.refuse(executor, task.id());
        TaskListing reopened = saved(task);
        assertEquals(TaskListing.Status.REOPENED, reopened.status());
        assertNull(reopened.assigneeId());
        assertNull(reopened.applicationOf(executor.id()));
        assertEquals(1, reopened.applications().size());
    }

    @Test
    void reopenedTaskTakesApplicationsAgain() {
        TaskListing task = inProgress();
        service.refuse(executor, task.id());
        service.apply(executor, task.id(), "Попробую ещё раз");
        assertEquals("Попробую ещё раз", saved(task).applicationOf(executor.id()).message());
    }

    @Test
    void onlyExecutorRefuses() {
        TaskListing task = inProgress();
        assertEquals("Это может сделать только исполнитель задания.", error(() -> service.refuse(other, task.id())));
    }

    @Test
    void refusalDuringReviewIsRejected() {
        TaskListing task = inReview();
        assertEquals("Отказаться можно, пока задание в работе.", error(() -> service.refuse(executor, task.id())));
    }

    @Test
    void refusalDuringReworkIsAllowed() {
        TaskListing task = inReview();
        service.returnForRework(customer, task.id());
        service.refuse(executor, task.id());
        assertEquals(TaskListing.Status.REOPENED, saved(task).status());
    }

    @Test
    void deadlineIsExtended() {
        TaskListing task = inProgress();
        OffsetDateTime later = deadline.plusDays(4);
        service.extendDeadline(customer, task.id(), later);
        assertEquals(later, saved(task).details().deadlineAt());
        assertEquals(TaskListing.Status.IN_PROGRESS, saved(task).status());
    }

    @Test
    void earlierDeadlineIsRejected() {
        TaskListing task = inProgress();
        assertEquals("Новый срок должен быть позже текущего.",
                error(() -> service.extendDeadline(customer, task.id(), deadline.minusDays(1))));
    }

    @Test
    void pastDeadlineIsRejected() {
        TaskListing task = inProgress();
        assertEquals("Этот срок уже прошёл. Нужна дата в будущем.",
                error(() -> service.extendDeadline(customer, task.id(), OffsetDateTime.now().minusDays(1))));
    }

    @Test
    void openTaskDeadlineIsNotExtended() {
        TaskListing task = publish(null);
        assertEquals("Продлить срок можно, пока задание в работе.",
                error(() -> service.extendDeadline(customer, task.id(), deadline.plusDays(4))));
    }

    @Test
    void onlyAuthorExtendsDeadline() {
        TaskListing task = inProgress();
        assertEquals("Это может сделать только автор задания.",
                error(() -> service.extendDeadline(executor, task.id(), deadline.plusDays(4))));
    }

    @Test
    void readyWorkGoesToReview() {
        TaskListing task = inReview();
        assertEquals(TaskListing.Status.IN_REVIEW, saved(task).status());
        assertEquals(executor.id(), saved(task).assigneeId());
    }

    @Test
    void onlyExecutorMarksReady() {
        TaskListing task = inProgress();
        assertEquals("Это может сделать только исполнитель задания.",
                error(() -> service.markReady(customer, task.id())));
    }

    @Test
    void workIsMarkedReadyOnlyOnce() {
        TaskListing task = inReview();
        assertEquals("Отметить готовность можно, пока задание в работе.",
                error(() -> service.markReady(executor, task.id())));
    }

    @Test
    void acceptedWorkCompletesTask() {
        TaskListing task = completed();
        assertEquals(TaskListing.Status.COMPLETED, saved(task).status());
    }

    @Test
    void workIsAcceptedOnlyAfterReady() {
        TaskListing task = inProgress();
        assertEquals("Принять работу можно, когда исполнитель отметил, что она готова.",
                error(() -> service.accept(customer, task.id())));
    }

    @Test
    void reworkCanBeReadyAgain() {
        TaskListing task = inReview();
        service.returnForRework(customer, task.id());
        assertEquals(TaskListing.Status.REWORK, saved(task).status());
        service.markReady(executor, task.id());
        assertEquals(TaskListing.Status.IN_REVIEW, saved(task).status());
    }

    @Test
    void reworkNeedsReadyWork() {
        TaskListing task = inProgress();
        assertEquals("Вернуть на доработку можно, когда исполнитель отметил, что работа готова.",
                error(() -> service.returnForRework(customer, task.id())));
    }

    @Test
    void openTaskCanBeEdited() {
        TaskListing task = applied();
        service.update(customer, task.id(), details("Помочь с Python", null));
        assertEquals("Помочь с Python", saved(task).details().title());
        assertEquals(1, saved(task).applications().size());
    }

    @Test
    void editChecksFields() {
        TaskListing task = publish(null);
        assertEquals("Название не может быть пустым.",
                error(() -> service.update(customer, task.id(), details(" ", null))));
    }

    @Test
    void taskInWorkCannotBeEdited() {
        TaskListing task = inProgress();
        assertEquals("Изменить можно только открытое задание без исполнителя.",
                error(() -> service.update(customer, task.id(), details("Помочь с Python", null))));
    }

    @Test
    void onlyAuthorEditsTask() {
        TaskListing task = publish(null);
        assertEquals("Это может сделать только автор задания.",
                error(() -> service.update(other, task.id(), details("Помочь с Python", null))));
    }

    @Test
    void openTaskCanBeCancelled() {
        TaskListing task = applied();
        service.cancel(customer, task.id());
        assertEquals(TaskListing.Status.CANCELLED, saved(task).status());
    }

    @Test
    void taskInWorkCannotBeCancelled() {
        TaskListing task = inProgress();
        assertEquals("Снять с публикации можно только открытое задание без исполнителя.",
                error(() -> service.cancel(customer, task.id())));
    }

    @Test
    void customerReviewsExecutor() {
        TaskListing task = completed();
        assertTrue(service.canReview(customer.id(), saved(task)));
        service.leaveReview(customer, task.id(), 5, "Спасибо");
        Review review = reviews.findByTargetUserId(executor.id()).getFirst();
        assertEquals(ReviewRole.PERFORMER, review.targetRole());
        assertEquals(5, review.rating());
        assertEquals(task.id(), review.dealId());
        assertFalse(service.canReview(customer.id(), saved(task)));
    }

    @Test
    void executorReviewsCustomer() {
        TaskListing task = completed();
        service.leaveReview(executor, task.id(), 4, "");
        Review review = reviews.findByTargetUserId(customer.id()).getFirst();
        assertEquals(ReviewRole.CUSTOMER, review.targetRole());
        assertEquals(4, review.rating());
    }

    @Test
    void reviewNeedsCompletedTask() {
        TaskListing task = inReview();
        assertFalse(service.canReview(customer.id(), saved(task)));
        assertEquals("Отзыв можно оставить после завершения задания.",
                error(() -> service.leaveReview(customer, task.id(), 5, "")));
    }

    @Test
    void outsiderCannotReview() {
        TaskListing task = completed();
        assertFalse(service.canReview(other.id(), saved(task)));
        assertEquals("Отзыв могут оставить только заказчик и исполнитель.",
                error(() -> service.leaveReview(other, task.id(), 5, "")));
    }

    @Test
    void ratingOutOfRangeIsRejected() {
        TaskListing task = completed();
        assertEquals("Оценка — число от 1 до 5.", error(() -> service.leaveReview(customer, task.id(), 6, "")));
    }

    @Test
    void secondReviewIsRejected() {
        TaskListing task = completed();
        service.leaveReview(customer, task.id(), 5, "");
        assertEquals("Отзыв по этому заданию уже существует",
                error(() -> service.leaveReview(customer, task.id(), 4, "")));
    }
}
