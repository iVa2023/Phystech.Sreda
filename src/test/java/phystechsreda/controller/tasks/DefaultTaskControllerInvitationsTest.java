package phystechsreda.controller.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.SkillTag;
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

class DefaultTaskControllerInvitationsTest extends ConsoleTest {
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
    private final User other = TestUsers.user(3);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(customer));
        users.insert(TestUsers.stored(executor));
        users.insert(TestUsers.stored(other));
    }

    private void open(User user, String... lines) {
        new DefaultTaskController(service, users, moderation, screen(lines)).open(user);
    }

    private TaskListing addTask(List<String> skills) {
        return tasks.create(customer.id(), new TaskListing.Details("Помочь с Java", "Разобрать лабораторную",
                "Программирование", OffsetDateTime.now().plusDays(3), null, skills, null,
                TaskListing.RewardKind.FREE, null, null));
    }

    private TaskListing invited() {
        TaskListing task = addTask(List.of());
        service.invite(customer, task.id(), executor.id());
        return task;
    }

    private TaskListing saved(TaskListing task) {
        return tasks.findById(task.id()).orElseThrow();
    }

    @Test
    void customerInvitesCandidate() {
        TaskListing task = addTask(List.of());
        open(customer, "4", "1", "1", "1");
        assertTrue(output().contains("Можно и самому пригласить исполнителя."));
        assertTrue(output().contains("Задания / Помочь с Java — приглашение"));
        assertTrue(output().contains("1  Пользователь Номер2 — нет оценок — навыки не указаны"));
        assertTrue(output().contains("2  Пользователь Номер3 — нет оценок — навыки не указаны"));
        assertTrue(output().contains("Приглашение отправлено: Пользователь Номер2."));
        assertTrue(output().contains("Приглашены"));
        assertEquals(List.of(executor.id()), saved(task).invitations());
    }

    @Test
    void candidateRowShowsRatingAndSkills() {
        profiles.save(AccountProfile.createFromRegistration(executor.id(), executor.name(), executor.email(),
                executor.phone()).withSkills(Set.of(SkillTag.PYTHON, SkillTag.JAVA), ""));
        reviews.save(new Review(UUID.randomUUID(), other.id(), executor.id(), UUID.randomUUID(),
                ReviewRole.PERFORMER, 5, "", null, false, false));
        addTask(List.of("JAVA"));
        open(customer, "4", "1", "1", "0");
        assertTrue(output().contains("Пользователь Номер2 — рейтинг 5.00 — Java, Python"));
        assertFalse(output().contains("Пользователь Номер3 —"));
    }

    @Test
    void missingCandidatesAreExplained() {
        TaskListing task = addTask(List.of("JAVA"));
        open(customer, "4", "1", "1", "");
        assertTrue(output().contains("Подходящих исполнителей пока нет"));
        assertTrue(saved(task).invitations().isEmpty());
    }

    @Test
    void leavingCandidatesInvitesNobody() {
        TaskListing task = addTask(List.of());
        open(customer, "4", "1", "1", "0");
        assertTrue(saved(task).invitations().isEmpty());
    }

    @Test
    void hiddenTaskOffersNoInvitation() {
        TaskListing task = addTask(List.of());
        tasks.hide(task.id(), "Спам");
        open(customer, "4", "1");
        assertFalse(output().contains("Пригласить исполнителя"));
    }

    @Test
    void invitedUserSeesInvitationInWork() {
        invited();
        open(executor, "5", "1");
        assertTrue(output().contains("Помочь с Java — Открыто — вас пригласили"));
        assertTrue(output().contains("Заказчик приглашает вас выполнить это задание."));
        assertTrue(output().contains("Откликнуться"));
        assertTrue(output().contains("Отказаться от приглашения"));
        assertFalse(output().contains("Отозвать отклик"));
    }

    @Test
    void invitedUserApplies() {
        TaskListing task = invited();
        open(executor, "5", "1", "1", "Сделаю завтра");
        assertTrue(output().contains("Отклик отправлен."));
        assertTrue(output().contains("Отозвать отклик"));
        assertTrue(saved(task).invitations().isEmpty());
        assertEquals("Сделаю завтра", saved(task).applicationOf(executor.id()).message());
    }

    @Test
    void invitedUserDeclines() {
        TaskListing task = invited();
        open(executor, "5", "1", "2", "");
        assertTrue(output().contains("Вы отказались от приглашения в задание «Помочь с Java»."));
        assertTrue(output().contains("Здесь появятся задания, на которые вы откликнулись или куда вас пригласили."));
        assertTrue(saved(task).invitations().isEmpty());
    }

    @Test
    void invitationAfterChoiceShowsOtherExecutor() {
        TaskListing task = invited();
        service.apply(other, task.id(), "");
        service.chooseExecutor(customer, task.id(), other.id());
        open(executor, "5", "1");
        assertTrue(output().contains("Помочь с Java — В работе — выбран другой исполнитель"));
        assertTrue(output().contains("Заказчик выбрал другого исполнителя."));
        assertFalse(output().contains("Отказаться от приглашения"));
    }

    @Test
    void invitationToCancelledTaskStaysInWork() {
        TaskListing task = invited();
        service.cancel(customer, task.id());
        open(executor, "5", "1");
        assertTrue(output().contains("Помочь с Java — Отменено — вас пригласили"));
        assertFalse(output().contains("Откликнуться"));
    }
}
