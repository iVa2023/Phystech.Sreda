package phystechsreda.service.tasks;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.AccountStatus;
import phystechsreda.model.account.ModerationStanding;
import phystechsreda.model.account.RestrictionType;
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

class DefaultTaskServiceTest {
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
    private final User viewer = TestUsers.user(2);
    private final OffsetDateTime deadline = OffsetDateTime.now().plusDays(3);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(customer));
        users.insert(TestUsers.stored(viewer));
    }

    private TaskListing.Details details(String title, TaskListing.RewardKind reward, BigDecimal price,
                                        String barter) {
        return new TaskListing.Details(title, "Нужно разобрать лабораторную", "Программирование", deadline,
                null, List.of(), null, reward, price, barter);
    }

    private TaskListing.Details paid(String title) {
        return details(title, TaskListing.RewardKind.PAID, new BigDecimal("300"), null);
    }

    private TaskListing.Details inCategory(String title, String category) {
        return new TaskListing.Details(title, "Нужно помочь", category, deadline,
                null, List.of(), null, TaskListing.RewardKind.FREE, null, null);
    }

    private AccountProfile profile(User user, String phone) {
        return AccountProfile.createFromRegistration(user.id(), user.name(), user.email(), phone);
    }

    @Test
    void constructorRejectsMissingRepository() {
        assertThrows(IllegalArgumentException.class, () -> new DefaultTaskService(null, profiles, users, reviews, accounts, notifications));
        assertThrows(IllegalArgumentException.class, () -> new DefaultTaskService(tasks, profiles, users, null, accounts, notifications));
        assertThrows(IllegalArgumentException.class, () -> new DefaultTaskService(tasks, profiles, users, reviews, null, notifications));
        assertThrows(IllegalArgumentException.class, () -> new DefaultTaskService(tasks, profiles, users, reviews, accounts, null));
    }

    @Test
    void checkCanPublishRejectsMissingCustomer() {
        assertThrows(IllegalArgumentException.class, () -> service.checkCanPublish(null));
    }

    @Test
    void unverifiedUserCannotPublish() {
        User unverified = new User(TestUsers.id(4), "user04@phystech.edu", "Иван Петров", "+79000000004",
                School.FPMI, 2, false);
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.checkCanPublish(unverified));
        assertEquals("Подтвердите почту, чтобы публиковать задания.", error.getMessage());
    }

    @Test
    void userWithoutProfileCanPublish() {
        assertDoesNotThrow(() -> service.checkCanPublish(customer));
    }

    @Test
    void userWithPhoneInProfileCanPublish() {
        profiles.save(profile(customer, customer.phone()));
        assertDoesNotThrow(() -> service.checkCanPublish(customer));
    }

    @Test
    void restrictedUserCannotPublish() {
        ModerationStanding standing = new ModerationStanding(AccountStatus.RESTRICTED, "Спам",
                Set.of(RestrictionType.CANNOT_PUBLISH));
        profiles.save(profile(customer, customer.phone()).withStanding(standing));
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.checkCanPublish(customer));
        assertEquals("Публикация заданий для вашего аккаунта ограничена.", error.getMessage());
    }

    @Test
    void userWithoutContactsCannotPublish() {
        profiles.save(profile(customer, ""));
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.checkCanPublish(customer));
        assertEquals("Укажите Telegram или телефон в личном кабинете, чтобы публиковать задания.",
                error.getMessage());
    }

    @Test
    void titleIsStripped() {
        assertEquals("Помочь с Java", service.validateTitle("  Помочь с Java  "));
    }

    @Test
    void blankTitleIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateTitle("   "));
        assertEquals("Название не может быть пустым.", error.getMessage());
    }

    @Test
    void longTitleIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateTitle("а".repeat(201)));
        assertEquals("Слишком длинно: в названии до 200 символов.", error.getMessage());
    }

    @Test
    void descriptionIsStripped() {
        assertEquals("Разобрать лабу", service.validateDescription(" Разобрать лабу "));
    }

    @Test
    void emptyDescriptionIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateDescription(""));
        assertEquals("Опишите задание хотя бы парой слов.", error.getMessage());
    }

    @Test
    void knownCategoryIsAccepted() {
        assertEquals("Учёба", service.validateCategory("Учёба"));
    }

    @Test
    void unknownCategoryIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateCategory("Музыка"));
        assertEquals("Выберите категорию из списка.", error.getMessage());
    }

    @Test
    void futureDeadlineIsAccepted() {
        assertEquals(deadline, service.validateDeadline(deadline));
    }

    @Test
    void missingDeadlineIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateDeadline(null));
        assertEquals("Не получилось прочитать дату. Введите её как в примерах.", error.getMessage());
    }

    @Test
    void pastDeadlineIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateDeadline(OffsetDateTime.now().minusHours(1)));
        assertEquals("Этот срок уже прошёл. Нужна дата в будущем.", error.getMessage());
    }

    @Test
    void rewardKindIsReturned() {
        assertEquals(TaskListing.RewardKind.FREE, service.validateRewardKind(TaskListing.RewardKind.FREE));
    }

    @Test
    void missingRewardKindIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateRewardKind(null));
        assertEquals("Выберите вознаграждение из списка.", error.getMessage());
    }

    @Test
    void missingPriceMeansNegotiable() {
        assertNull(service.validatePrice(null));
    }

    @Test
    void positivePriceIsAccepted() {
        assertEquals(new BigDecimal("300"), service.validatePrice(new BigDecimal("300")));
    }

    @Test
    void zeroPriceIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validatePrice(BigDecimal.ZERO));
        assertEquals("Нужно число больше нуля. Например: 300", error.getMessage());
    }

    @Test
    void hugePriceIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.validatePrice(new BigDecimal("10000000000")));
    }

    @Test
    void skillsAreNormalizedWithoutRepeats() {
        assertEquals(List.of("JAVA", "PYTHON"), service.validateSkills(List.of(" java ", "JAVA", "python")));
    }

    @Test
    void unknownSkillIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateSkills(List.of("guitar")));
        assertEquals("Неизвестный навык: guitar", error.getMessage());
    }

    @Test
    void missingSkillsListIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.validateSkills(null));
    }

    @Test
    void missingMinRatingIsAllowed() {
        assertNull(service.validateMinRating(null));
    }

    @Test
    void minRatingInRangeIsAccepted() {
        assertEquals(new BigDecimal("4.5"), service.validateMinRating(new BigDecimal("4.5")));
    }

    @Test
    void minRatingAboveFiveIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateMinRating(new BigDecimal("6")));
        assertEquals("Порог рейтинга: число от 1 до 5.", error.getMessage());
    }

    @Test
    void publishedTaskIsOpenAndSaved() {
        TaskListing task = service.publish(customer, paid("Помочь с Java"));
        assertEquals(TaskListing.Status.OPEN, task.status());
        assertEquals(customer.id(), task.customerId());
        assertEquals(1, tasks.findByAuthor(customer.id()).size());
    }

    @Test
    void publishKeepsPriceOfPaidTask() {
        TaskListing task = service.publish(customer, paid("Помочь с Java"));
        assertEquals(new BigDecimal("300"), task.details().price());
    }

    @Test
    void publishRejectsMissingDetails() {
        assertThrows(IllegalArgumentException.class, () -> service.publish(customer, null));
    }

    @Test
    void publishChecksTitle() {
        assertThrows(IllegalArgumentException.class, () -> service.publish(customer, paid(" ")));
    }

    @Test
    void publishChecksCustomer() {
        assertThrows(IllegalArgumentException.class, () -> service.publish(null, paid("Помочь с Java")));
    }

    @Test
    void barterTaskKeepsOfferWithoutPrice() {
        TaskListing task = service.publish(customer,
                details("Решить матан", TaskListing.RewardKind.BARTER, new BigDecimal("300"), " настольная игра "));
        assertNull(task.details().price());
        assertEquals("настольная игра", task.details().barterDescription());
    }

    @Test
    void blankBarterOfferIsDropped() {
        TaskListing task = service.publish(customer,
                details("Решить матан", TaskListing.RewardKind.BARTER, null, "  "));
        assertNull(task.details().barterDescription());
    }

    @Test
    void freeTaskHasNoPriceAndNoOffer() {
        TaskListing task = service.publish(customer,
                details("Решить матан", TaskListing.RewardKind.FREE, new BigDecimal("300"), "настольная игра"));
        assertNull(task.details().price());
        assertNull(task.details().barterDescription());
    }

    @Test
    void blankRoomIsDropped() {
        TaskListing.Details details = new TaskListing.Details("Помочь с Java", "Разобрать лабу", "Программирование",
                deadline, "  ", List.of("java"), new BigDecimal("4"), TaskListing.RewardKind.FREE, null, null);
        TaskListing task = service.publish(customer, details);
        assertNull(task.details().room());
        assertEquals(List.of("JAVA"), task.details().requiredSkills());
    }

    @Test
    void findByCustomerRequiresId() {
        assertThrows(IllegalArgumentException.class, () -> service.findByCustomer(null));
    }

    @Test
    void findByCustomerReturnsOwnTasks() {
        service.publish(customer, paid("Помочь с Java"));
        service.publish(viewer, paid("Починить кран"));
        List<TaskListing> found = service.findByCustomer(customer.id());
        assertEquals(1, found.size());
        assertEquals("Помочь с Java", found.getFirst().details().title());
    }

    @Test
    void openTasksWithoutFiltersAreAllShown() {
        service.publish(customer, paid("Помочь с Java"));
        service.publish(customer, paid("Починить кран"));
        assertEquals(2, service.findOpenTasks(viewer.id(), null, null, null).size());
    }

    @Test
    void openTasksSkipViewerOwnTasks() {
        service.publish(customer, paid("Помочь с Java"));
        assertTrue(service.findOpenTasks(customer.id(), null, null, null).isEmpty());
    }

    @Test
    void openTasksSkipBlockedCustomers() {
        service.publish(customer, paid("Помочь с Java"));
        users.block(customer.id(), TestUsers.id(3), "Спам");
        assertTrue(service.findOpenTasks(viewer.id(), null, null, null).isEmpty());
    }

    @Test
    void openTasksSkipHiddenTasks() {
        TaskListing task = service.publish(customer, paid("Помочь с Java"));
        tasks.hide(task.id(), "Спам");
        assertTrue(service.findOpenTasks(viewer.id(), null, null, null).isEmpty());
    }

    @Test
    void openTasksFilterByWordIgnoringCase() {
        service.publish(customer, paid("Помочь с Java"));
        service.publish(customer, paid("Починить кран"));
        List<TaskListing> found = service.findOpenTasks(viewer.id(), "JAVA", null, null);
        assertEquals(1, found.size());
        assertEquals("Помочь с Java", found.getFirst().details().title());
    }

    @Test
    void openTasksFilterByWordInDescription() {
        service.publish(customer, paid("Помочь с Java"));
        assertEquals(1, service.findOpenTasks(viewer.id(), "лабораторную", null, null).size());
    }

    @Test
    void openTasksFilterByCategory() {
        service.publish(customer, inCategory("Решить матан", "Учёба"));
        service.publish(customer, inCategory("Починить кран", "Ремонт и техника"));
        List<TaskListing> found = service.findOpenTasks(viewer.id(), null, "Учёба", null);
        assertEquals(1, found.size());
        assertEquals("Решить матан", found.getFirst().details().title());
    }

    @Test
    void openTasksFilterByReward() {
        service.publish(customer, paid("Помочь с Java"));
        service.publish(customer, inCategory("Решить матан", "Учёба"));
        List<TaskListing> found = service.findOpenTasks(viewer.id(), null, null, TaskListing.RewardKind.FREE);
        assertEquals(1, found.size());
        assertEquals("Решить матан", found.getFirst().details().title());
    }
}
