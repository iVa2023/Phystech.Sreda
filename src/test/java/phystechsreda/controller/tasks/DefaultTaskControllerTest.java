package phystechsreda.controller.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.School;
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

class DefaultTaskControllerTest extends ConsoleTest {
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
    private final User author = TestUsers.user(1);
    private final User reader = TestUsers.user(2);
    private final User moderator = TestUsers.moderator(3);
    private final LocalDateTime deadline = LocalDate.now().plusDays(3).atTime(18, 0);
    private final LocalDate futureDay = LocalDate.now().plusDays(10);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(author));
        users.insert(TestUsers.stored(reader));
        users.insert(TestUsers.stored(moderator));
    }

    private void open(User user, String... lines) {
        new DefaultTaskController(service, users, moderation, screen(lines)).open(user);
    }

    private TaskListing addTask(String title, String category, TaskListing.RewardKind reward,
                                BigDecimal price, String barter) {
        return tasks.create(author.id(), new TaskListing.Details(title, "Нужно разобрать лабораторную", category,
                deadline.atZone(ZoneId.systemDefault()).toOffsetDateTime(), null, List.of(), null,
                reward, price, barter));
    }

    private TaskListing addPaidTask(String title) {
        return addTask(title, "Программирование", TaskListing.RewardKind.PAID, new BigDecimal("300"), null);
    }

    private TaskListing addFreeTask(String title) {
        return addTask(title, "Учёба", TaskListing.RewardKind.FREE, null, null);
    }

    private String deadlineText() {
        return deadline.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
    }

    private String day(LocalDate date) {
        return date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));
    }

    private TaskListing.Details savedTask() {
        return tasks.findByAuthor(author.id()).getFirst().details();
    }

    private LocalDateTime savedDeadline() {
        return savedTask().deadlineAt().atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    @Test
    void constructorRejectsMissingArguments() {
        assertThrows(NullPointerException.class, () -> new DefaultTaskController(null, users, moderation, screen()));
        assertThrows(NullPointerException.class, () -> new DefaultTaskController(service, null, moderation, screen()));
        assertThrows(NullPointerException.class, () -> new DefaultTaskController(service, users, moderation, null));
    }

    @Test
    void menuShowsAllSections() {
        open(reader);
        assertTrue(output().contains("Все задания"));
        assertTrue(output().contains("Опубликовать задание"));
        assertTrue(output().contains("Мои задания"));
        assertTrue(output().contains("Моя работа"));
    }

    @Test
    void emptyCatalogSaysNothingFound() {
        open(reader, "1");
        assertTrue(output().contains("Ничего не найдено."));
    }

    @Test
    void catalogShowsTitleRewardAndDeadline() {
        addPaidTask("Помочь с Java");
        open(reader, "1");
        assertTrue(output().contains("Помочь с Java — оплата 300 руб. — до " + deadlineText()));
    }

    @Test
    void catalogHidesOwnTasks() {
        addPaidTask("Помочь с Java");
        open(author, "1");
        assertTrue(output().contains("Ничего не найдено."));
    }

    @Test
    void freeTaskIsShownAsFree() {
        addFreeTask("Решить матан");
        open(reader, "1");
        assertTrue(output().contains("Решить матан — бесплатно — до "));
    }

    @Test
    void barterTaskShowsOffer() {
        addTask("Решить матан", "Учёба", TaskListing.RewardKind.BARTER, null, "настольная игра");
        open(reader, "1");
        assertTrue(output().contains("Решить матан — бартер: настольная игра — до "));
    }

    @Test
    void barterTaskWithoutOfferIsShownAsBarter() {
        addTask("Решить матан", "Учёба", TaskListing.RewardKind.BARTER, null, null);
        open(reader, "1");
        assertTrue(output().contains("Решить матан — бартер — до "));
    }

    @Test
    void paidTaskWithoutPriceIsNegotiable() {
        addTask("Помочь с Java", "Программирование", TaskListing.RewardKind.PAID, null, null);
        open(reader, "1");
        assertTrue(output().contains("Помочь с Java — оплата, цена договорная — до "));
    }

    @Test
    void taskCardShowsAllDetails() {
        tasks.create(author.id(), new TaskListing.Details("Помочь с Java", "Разобрать лабораторную",
                "Программирование", deadline.atZone(ZoneId.systemDefault()).toOffsetDateTime(), "6-412",
                List.of("JAVA", "PYTHON"), new BigDecimal("4"), TaskListing.RewardKind.FREE, null, null));
        open(reader, "1", "1");
        assertTrue(output().contains("Разобрать лабораторную"));
        assertTrue(output().contains("6-412"));
        assertTrue(output().contains("Java, Python"));
        assertTrue(output().contains("не ниже 4"));
        assertTrue(output().contains("Пользователь Номер1, +79000000001"));
        assertTrue(output().contains("Откликнуться"));
        assertTrue(output().contains("Пожаловаться"));
    }

    @Test
    void taskCardWithoutOptionsSkipsThem() {
        addPaidTask("Помочь с Java");
        open(reader, "1", "1");
        assertTrue(output().contains("Заказчик"));
        assertFalse(output().contains("Комната"));
        assertFalse(output().contains("Нужные навыки"));
    }

    @Test
    void unknownCustomerIsShownAsUnknown() {
        tasks.create(TestUsers.id(9), new TaskListing.Details("Помочь с Java", "Разобрать лабораторную",
                "Программирование", deadline.atZone(ZoneId.systemDefault()).toOffsetDateTime(), null,
                List.of(), null, TaskListing.RewardKind.FREE, null, null));
        open(reader, "1", "1");
        assertTrue(output().contains("неизвестен"));
    }

    @Test
    void readerCanComplainAboutTask() {
        addPaidTask("Помочь с Java");
        open(reader, "1", "1", "2", "Обман");
        assertTrue(output().contains("Жалоба отправлена модератору."));
        assertEquals(1, moderation.findOpenComplaints(moderator.id()).size());
    }

    @Test
    void moderatorCanHideTask() {
        TaskListing task = addPaidTask("Помочь с Java");
        open(moderator, "1", "1", "2", "Запрещено");
        assertTrue(output().contains("Скрыть объявление"));
        assertTrue(output().contains("Объявление скрыто из каталога."));
        assertEquals("Запрещено", tasks.findById(task.id()).orElseThrow().hiddenReason());
    }

    @Test
    void searchFindsTaskByWord() {
        addPaidTask("Помочь с Java");
        addPaidTask("Починить кран");
        open(reader, "2", "java", "1", "1");
        assertTrue(output().contains("Помочь с Java — "));
        assertFalse(output().contains("Починить кран"));
    }

    @Test
    void searchFiltersByCategory() {
        addPaidTask("Помочь с Java");
        addFreeTask("Решить матан");
        open(reader, "2", "", "3", "1");
        assertTrue(output().contains("Помочь с Java — "));
        assertFalse(output().contains("Решить матан"));
    }

    @Test
    void searchFindsPaidTasks() {
        addPaidTask("Помочь с Java");
        addFreeTask("Решить матан");
        open(reader, "2", "", "1", "2");
        assertTrue(output().contains("Помочь с Java — "));
        assertFalse(output().contains("Решить матан"));
    }

    @Test
    void searchFindsBarterTasks() {
        addPaidTask("Помочь с Java");
        addTask("Решить матан", "Учёба", TaskListing.RewardKind.BARTER, null, "настольная игра");
        open(reader, "2", "", "1", "3");
        assertTrue(output().contains("Решить матан — "));
        assertFalse(output().contains("Помочь с Java"));
    }

    @Test
    void searchFindsFreeTasks() {
        addPaidTask("Помочь с Java");
        addFreeTask("Решить матан");
        open(reader, "2", "", "1", "4");
        assertTrue(output().contains("Решить матан — "));
        assertFalse(output().contains("Помочь с Java"));
    }

    @Test
    void goingBackFromSearchShowsNoResults() {
        addPaidTask("Помочь с Java");
        open(reader, "2", "", "1", "0", "0", "0");
        assertTrue(output().contains("Задания / Поиск — шаг 3 из 3"));
        assertFalse(output().contains("Помочь с Java"));
    }

    @Test
    void unverifiedUserCannotPublish() {
        User unverified = new User(TestUsers.id(4), "user04@phystech.edu", "Иван Петров", "+79000000004",
                School.FPMI, 2, false);
        open(unverified, "3");
        assertTrue(output().contains("Подтвердите почту, чтобы публиковать задания."));
    }

    @Test
    void formPublishesPaidTask() {
        open(author, "3", "Помочь с Java", "Нужно разобрать лабораторную", "2", "2", "1", "300", "9");
        assertTrue(output().contains("Готово: задание «Помочь с Java» опубликовано."));
        TaskListing.Details details = savedTask();
        assertEquals("Программирование", details.category());
        assertEquals(TaskListing.RewardKind.PAID, details.rewardKind());
        assertEquals(new BigDecimal("300"), details.price());
    }

    @Test
    void tomorrowDeadlineEndsBeforeMidnight() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "9");
        assertEquals(LocalDate.now().plusDays(1).atTime(23, 59), savedDeadline());
    }

    @Test
    void reviewShowsDefaultOptions() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4");
        assertTrue(output().contains("Задания / Новое задание — проверка"));
        assertTrue(output().contains("не указана"));
        assertTrue(output().contains("подойдёт любой исполнитель"));
        assertTrue(output().contains("подойдёт любой"));
    }

    @Test
    void leavingReviewDoesNotPublish() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "0");
        assertTrue(output().contains("Задание не опубликовано."));
        assertTrue(tasks.findByAuthor(author.id()).isEmpty());
    }

    @Test
    void goingBackThroughAllStepsCancelsPublishing() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "1", "2", "0", "0", "0", "0", "0");
        assertTrue(output().contains("Задание не опубликовано."));
        assertTrue(tasks.findByAuthor(author.id()).isEmpty());
    }

    @Test
    void emptyTitleIsRejected() {
        open(author, "3", "");
        assertTrue(output().contains("Название не может быть пустым."));
    }

    @Test
    void customDeadlineIsSaved() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "5", day(futureDay) + " 18:00", "4", "9");
        assertEquals(futureDay.atTime(18, 0), savedDeadline());
    }

    @Test
    void customDeadlineWithoutTimeEndsBeforeMidnight() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "5", day(futureDay), "4", "9");
        assertEquals(futureDay.atTime(23, 59), savedDeadline());
    }

    @Test
    void pastCustomDeadlineIsRejected() {
        String today = LocalDate.now().format(DateTimeFormatter.ofPattern("dd.MM"));
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "5", today + " 00:00");
        assertTrue(output().contains("Этот срок уже прошёл. Нужна дата в будущем."));
    }

    @Test
    void unreadableDeadlineIsRejected() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "5", "завтра");
        assertTrue(output().contains("Не получилось прочитать дату. Введите её как в примерах."));
    }

    @Test
    void leavingCustomDeadlineReturnsToDeadlineMenu() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "5", "0", "2", "4", "9");
        assertEquals(LocalDate.now().plusDays(1).atTime(23, 59), savedDeadline());
    }

    @Test
    void negotiablePriceIsSavedWithoutPrice() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "2", "9");
        assertTrue(output().contains("оплата, цена договорная"));
        assertEquals(TaskListing.RewardKind.PAID, savedTask().rewardKind());
        assertNull(savedTask().price());
    }

    @Test
    void wrongPriceIsRejected() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "1", "много");
        assertTrue(output().contains("Нужно число больше нуля. Например: 300"));
    }

    @Test
    void leavingPriceReturnsToRewardMenu() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "1", "0", "4", "9");
        assertEquals(TaskListing.RewardKind.FREE, savedTask().rewardKind());
    }

    @Test
    void barterOfferIsSaved() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "3", "настольная игра", "9");
        assertEquals(TaskListing.RewardKind.BARTER, savedTask().rewardKind());
        assertEquals("настольная игра", savedTask().barterDescription());
    }

    @Test
    void barterWithoutOfferIsSaved() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "3", "", "9");
        assertEquals(TaskListing.RewardKind.BARTER, savedTask().rewardKind());
        assertNull(savedTask().barterDescription());
    }

    @Test
    void leavingBarterReturnsToRewardMenu() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "3", "0", "4", "9");
        assertEquals(TaskListing.RewardKind.FREE, savedTask().rewardKind());
    }

    @Test
    void reviewCanChangeTitle() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "1", "Помочь с Python", "9");
        assertEquals("Помочь с Python", savedTask().title());
    }

    @Test
    void reviewCanChangeDescription() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "2", "Проверить код", "9");
        assertEquals("Проверить код", savedTask().description());
    }

    @Test
    void reviewCanChangeCategory() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "3", "1", "9");
        assertEquals("Учёба", savedTask().category());
    }

    @Test
    void reviewCanChangeDeadline() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "4", "4", "9");
        assertEquals(LocalDate.now().plusDays(7).atTime(23, 59), savedDeadline());
    }

    @Test
    void reviewCanChangeReward() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "5", "1", "500", "9");
        assertEquals(new BigDecimal("500"), savedTask().price());
    }

    @Test
    void reviewCanSetRoom() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "6", "6-412", "9");
        assertEquals("6-412", savedTask().room());
    }

    @Test
    void leavingRoomKeepsItEmpty() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "6", "0", "9");
        assertNull(savedTask().room());
    }

    @Test
    void reviewCanSetSkills() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "7", "1  4", "9");
        assertTrue(output().contains("Java, Математика"));
        assertEquals(List.of("JAVA", "MATH_TUTORING"), savedTask().requiredSkills());
    }

    @Test
    void wrongSkillNumberIsRejected() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "7", "99");
        assertTrue(output().contains("Нужны номера из списка через пробел. Например: 1 4"));
    }

    @Test
    void reviewCanSetMinRating() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "8", "4", "9");
        assertEquals(new BigDecimal("4.5"), savedTask().minRating());
    }

    @Test
    void reviewCanResetMinRating() {
        open(author, "3", "Помочь с Java", "Разобрать лабу", "2", "2", "4", "8", "2", "8", "1", "9");
        assertNull(savedTask().minRating());
    }

    @Test
    void myTasksAreEmptyAtFirst() {
        open(author, "4");
        assertTrue(output().contains("У вас пока нет заданий."));
    }

    @Test
    void myTasksShowStatusAndApplications() {
        addPaidTask("Помочь с Java");
        open(author, "4");
        assertTrue(output().contains("Помочь с Java — Открыто — 0 откликов"));
    }

    @Test
    void myTaskScreenShowsStatusAndReward() {
        addPaidTask("Помочь с Java");
        open(author, "4", "1");
        assertTrue(output().contains("Открыто"));
        assertTrue(output().contains("Программирование"));
        assertTrue(output().contains("оплата 300 руб."));
        assertTrue(output().contains("до " + deadlineText()));
    }

    @Test
    void myTasksShowCancelledTask() {
        TaskListing task = addPaidTask("Помочь с Java");
        tasks.withdraw(task.id(), author.id());
        open(author, "4");
        assertTrue(output().contains("Помочь с Java — Отменено"));
        assertFalse(output().contains("Отменено — 0 откликов"));
    }

    @Test
    void myTasksShowModeratorReason() {
        TaskListing task = addPaidTask("Помочь с Java");
        tasks.hide(task.id(), "Спам");
        open(author, "4", "1");
        assertTrue(output().contains("скрыто модератором: Спам"));
        assertTrue(output().contains("Скрыто модератором"));
    }
}
