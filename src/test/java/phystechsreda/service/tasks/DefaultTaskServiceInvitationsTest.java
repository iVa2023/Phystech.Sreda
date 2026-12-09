package phystechsreda.service.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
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
import phystechsreda.model.notifications.Notification;
import phystechsreda.model.tasks.Candidate;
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

class DefaultTaskServiceInvitationsTest {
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

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(customer));
        users.insert(TestUsers.stored(executor));
        users.insert(TestUsers.stored(other));
    }

    private TaskListing publish(List<String> skills, BigDecimal minRating) {
        return service.publish(customer, new TaskListing.Details("Помочь с Java", "Нужно разобрать лабораторную",
                "Программирование", OffsetDateTime.now().plusDays(3), null, skills, minRating,
                TaskListing.RewardKind.FREE, null, null));
    }

    private TaskListing saved(TaskListing task) {
        return tasks.findById(task.id()).orElseThrow();
    }

    private void setSkills(User user, Set<SkillTag> skills) {
        profiles.save(AccountProfile.createFromRegistration(user.id(), user.name(), user.email(), user.phone())
                .withSkills(skills, ""));
    }

    private void addReview(User target, int rating) {
        reviews.save(new Review(UUID.randomUUID(), UUID.randomUUID(), target.id(), UUID.randomUUID(),
                ReviewRole.PERFORMER, rating, "", null, false, false));
    }

    private List<UUID> candidates(TaskListing task) {
        List<UUID> ids = new ArrayList<>();
        for (Candidate candidate : service.findCandidates(customer, task.id())) {
            ids.add(candidate.user().id());
        }
        return ids;
    }

    private List<String> texts(User user) {
        List<String> texts = new ArrayList<>();
        for (Notification notification : notifications.findAll(user.id())) {
            texts.add(notification.text());
        }
        return texts;
    }

    private String error(Runnable action) {
        return assertThrows(RuntimeException.class, action::run).getMessage();
    }

    @Test
    void candidatesAreOtherUsers() {
        assertEquals(List.of(executor.id(), other.id()), candidates(publish(List.of(), null)));
    }

    @Test
    void blockedUsersAreNotCandidates() {
        users.block(other.id(), customer.id(), "Спам");
        assertEquals(List.of(executor.id()), candidates(publish(List.of(), null)));
    }

    @Test
    void candidatesNeedAllRequiredSkills() {
        setSkills(executor, Set.of(SkillTag.JAVA, SkillTag.PYTHON));
        setSkills(other, Set.of(SkillTag.JAVA));
        assertEquals(List.of(executor.id()), candidates(publish(List.of("JAVA", "PYTHON"), null)));
    }

    @Test
    void usersWithoutProfileHaveNoSkills() {
        assertTrue(candidates(publish(List.of("JAVA"), null)).isEmpty());
    }

    @Test
    void candidatesNeedRatingNotBelowThreshold() {
        addReview(executor, 4);
        addReview(other, 3);
        assertEquals(List.of(executor.id()), candidates(publish(List.of(), new BigDecimal("4"))));
    }

    @Test
    void usersWithoutRatingAreSkippedWhenThresholdIsSet() {
        assertTrue(candidates(publish(List.of(), new BigDecimal("3"))).isEmpty());
    }

    @Test
    void candidateKeepsRatingAndSkills() {
        setSkills(executor, Set.of(SkillTag.JAVA));
        addReview(executor, 4);
        Candidate candidate = service.findCandidates(customer, publish(List.of("JAVA"), null).id()).getFirst();
        assertEquals(executor.id(), candidate.user().id());
        assertEquals(new BigDecimal("4.00"), candidate.rating());
        assertEquals(Set.of(SkillTag.JAVA), candidate.skills());
    }

    @Test
    void invitedAndAppliedUsersAreNotCandidates() {
        TaskListing task = publish(List.of(), null);
        service.invite(customer, task.id(), executor.id());
        service.apply(other, task.id(), "");
        assertTrue(candidates(task).isEmpty());
    }

    @Test
    void onlyCustomerSeesCandidates() {
        TaskListing task = publish(List.of(), null);
        assertEquals("Это может сделать только автор задания.",
                error(() -> service.findCandidates(executor, task.id())));
    }

    @Test
    void cancelledTaskHasNoCandidates() {
        TaskListing task = publish(List.of(), null);
        service.cancel(customer, task.id());
        assertEquals("Пригласить исполнителя можно только в открытое задание.",
                error(() -> service.findCandidates(customer, task.id())));
    }

    @Test
    void hiddenTaskHasNoCandidates() {
        TaskListing task = publish(List.of(), null);
        tasks.hide(task.id(), "Спам");
        assertEquals("Пригласить исполнителя можно только в открытое задание.",
                error(() -> service.findCandidates(customer, task.id())));
    }

    @Test
    void inviteSavesInvitationAndNotifies() {
        TaskListing task = publish(List.of(), null);
        service.invite(customer, task.id(), executor.id());
        assertEquals(List.of(executor.id()), saved(task).invitations());
        assertEquals(List.of("Задание «Помочь с Java»: заказчик приглашает вас откликнуться"), texts(executor));
    }

    @Test
    void severalUsersCanBeInvited() {
        TaskListing task = publish(List.of(), null);
        service.invite(customer, task.id(), executor.id());
        service.invite(customer, task.id(), other.id());
        assertEquals(List.of(executor.id(), other.id()), saved(task).invitations());
    }

    @Test
    void customerCannotInviteSelf() {
        TaskListing task = publish(List.of(), null);
        assertEquals("Нельзя пригласить самого себя.", error(() -> service.invite(customer, task.id(), customer.id())));
    }

    @Test
    void secondInvitationIsRejected() {
        TaskListing task = publish(List.of(), null);
        service.invite(customer, task.id(), executor.id());
        assertEquals("Этот пользователь уже приглашён.",
                error(() -> service.invite(customer, task.id(), executor.id())));
    }

    @Test
    void applicantCannotBeInvited() {
        TaskListing task = publish(List.of(), null);
        service.apply(executor, task.id(), "");
        assertEquals("Этот пользователь уже откликнулся.",
                error(() -> service.invite(customer, task.id(), executor.id())));
    }

    @Test
    void blockedUserCannotBeInvited() {
        TaskListing task = publish(List.of(), null);
        users.block(executor.id(), customer.id(), "Спам");
        assertEquals("Этого пользователя нельзя пригласить.",
                error(() -> service.invite(customer, task.id(), executor.id())));
    }

    @Test
    void unknownUserCannotBeInvited() {
        TaskListing task = publish(List.of(), null);
        assertEquals("Этого пользователя нельзя пригласить.",
                error(() -> service.invite(customer, task.id(), UUID.randomUUID())));
        assertTrue(saved(task).invitations().isEmpty());
    }

    @Test
    void otherCustomerCannotInvite() {
        TaskListing task = publish(List.of(), null);
        assertEquals("Это может сделать только автор задания.",
                error(() -> service.invite(other, task.id(), executor.id())));
    }

    @Test
    void taskInWorkTakesNoInvitations() {
        TaskListing task = publish(List.of(), null);
        service.apply(executor, task.id(), "");
        service.chooseExecutor(customer, task.id(), executor.id());
        assertEquals("Пригласить исполнителя можно только в открытое задание.",
                error(() -> service.invite(customer, task.id(), other.id())));
    }

    @Test
    void invitedUserSeesTaskInWork() {
        TaskListing task = publish(List.of(), null);
        service.invite(customer, task.id(), executor.id());
        assertEquals(List.of(saved(task)), service.findWork(executor.id()));
        assertTrue(service.findWork(other.id()).isEmpty());
    }

    @Test
    void applyingTurnsInvitationIntoApplication() {
        TaskListing task = publish(List.of(), null);
        service.invite(customer, task.id(), executor.id());
        service.apply(executor, task.id(), "Сделаю");
        assertTrue(saved(task).invitations().isEmpty());
        assertEquals("Сделаю", saved(task).applicationOf(executor.id()).message());
    }

    @Test
    void declineRemovesInvitationAndNotifiesCustomer() {
        TaskListing task = publish(List.of(), null);
        service.invite(customer, task.id(), executor.id());
        service.invite(customer, task.id(), other.id());
        service.declineInvitation(executor, task.id());
        assertEquals(List.of(other.id()), saved(task).invitations());
        assertEquals(List.of("Задание «Помочь с Java»: приглашение отклонено — Пользователь Номер2"), texts(customer));
    }

    @Test
    void declineWithoutInvitationIsRejected() {
        TaskListing task = publish(List.of(), null);
        assertEquals("Вас не приглашали в это задание.", error(() -> service.declineInvitation(executor, task.id())));
    }
}
