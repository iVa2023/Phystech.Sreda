package phystechsreda.service.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

class DefaultTaskServiceNotificationsTest {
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
    private final User invited = TestUsers.user(4);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(customer));
        users.insert(TestUsers.stored(executor));
        users.insert(TestUsers.stored(other));
        users.insert(TestUsers.stored(invited));
    }

    private TaskListing.Details details(String title) {
        return new TaskListing.Details(title, "Разобрать лабу", "Программирование", OffsetDateTime.now().plusDays(3),
                null, List.of(), null, TaskListing.RewardKind.FREE, null, null);
    }

    private TaskListing withApplicants() {
        TaskListing task = service.publish(customer, details("Помочь с Java"));
        service.apply(executor, task.id(), "");
        service.apply(other, task.id(), "");
        service.invite(customer, task.id(), invited.id());
        return task;
    }

    private TaskListing inProgress() {
        TaskListing task = withApplicants();
        service.chooseExecutor(customer, task.id(), executor.id());
        return task;
    }

    private TaskListing inReview() {
        TaskListing task = inProgress();
        service.markReady(executor, task.id());
        return task;
    }

    private String latest(User user) {
        return notifications.findAll(user.id()).getFirst().text();
    }

    @Test
    void applicationNotifiesCustomer() {
        TaskListing task = service.publish(customer, details("Помочь с Java"));
        service.apply(executor, task.id(), "Сделаю");
        assertEquals("Задание «Помочь с Java»: новый отклик — Пользователь Номер2", latest(customer));
    }

    @Test
    void withdrawnApplicationNotifiesCustomer() {
        TaskListing task = withApplicants();
        service.withdrawApplication(executor, task.id());
        assertEquals("Задание «Помочь с Java»: отклик отозван — Пользователь Номер2", latest(customer));
    }

    @Test
    void choiceNotifiesChosenAndOthers() {
        inProgress();
        assertEquals("Задание «Помочь с Java»: вас выбрали исполнителем", latest(executor));
        assertEquals("Задание «Помочь с Java»: заказчик выбрал другого исполнителя", latest(other));
        assertEquals("Задание «Помочь с Java»: заказчик выбрал другого исполнителя", latest(invited));
        assertEquals(1, notifications.findAll(executor.id()).size());
    }

    @Test
    void changedTaskNotifiesApplicantsAndInvited() {
        TaskListing task = withApplicants();
        service.update(customer, task.id(), details("Помочь с Python"));
        assertEquals("Задание «Помочь с Java»: заказчик изменил условия задания", latest(executor));
        assertEquals("Задание «Помочь с Java»: заказчик изменил условия задания", latest(other));
        assertEquals("Задание «Помочь с Java»: заказчик изменил условия задания", latest(invited));
    }

    @Test
    void withdrawnTaskNotifiesApplicantsAndInvited() {
        TaskListing task = withApplicants();
        service.cancel(customer, task.id());
        assertEquals("Задание «Помочь с Java»: заказчик снял задание с публикации", latest(executor));
        assertEquals("Задание «Помочь с Java»: заказчик снял задание с публикации", latest(invited));
    }

    @Test
    void refusalNotifiesCustomer() {
        TaskListing task = inProgress();
        service.refuse(executor, task.id());
        assertEquals("Задание «Помочь с Java»: исполнитель отказался, задание снова открыто для откликов",
                latest(customer));
    }

    @Test
    void readyWorkNotifiesCustomer() {
        inReview();
        assertEquals("Задание «Помочь с Java»: исполнитель сообщил, что работа готова. Проверьте её",
                latest(customer));
    }

    @Test
    void acceptedWorkNotifiesExecutor() {
        TaskListing task = inReview();
        service.accept(customer, task.id());
        assertEquals("Задание «Помочь с Java»: заказчик принял работу, задание завершено", latest(executor));
    }

    @Test
    void reworkNotifiesExecutor() {
        TaskListing task = inReview();
        service.returnForRework(customer, task.id());
        assertEquals("Задание «Помочь с Java»: заказчик вернул работу на доработку", latest(executor));
    }

    @Test
    void extendedDeadlineNotifiesExecutor() {
        TaskListing task = inProgress();
        OffsetDateTime later = LocalDate.now().plusDays(7).atTime(23, 59)
                .atZone(ZoneId.systemDefault()).toOffsetDateTime();
        service.extendDeadline(customer, task.id(), later);
        String day = later.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
        assertEquals("Задание «Помочь с Java»: срок продлён до " + day, latest(executor));
    }

    @Test
    void reviewNotifiesTarget() {
        TaskListing task = inReview();
        service.accept(customer, task.id());
        service.leaveReview(customer, task.id(), 5, "Спасибо");
        assertEquals("Задание «Помочь с Java»: вам оставили отзыв, оценка 5", latest(executor));
    }

    @Test
    void customerGetsNoNotificationAboutOwnActions() {
        TaskListing task = service.publish(customer, details("Помочь с Java"));
        service.invite(customer, task.id(), invited.id());
        assertTrue(notifications.findAll(customer.id()).isEmpty());
    }
}
