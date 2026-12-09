package phystechsreda.controller.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.AccountStatus;
import phystechsreda.model.account.ContactInfo;
import phystechsreda.model.account.DormLocation;
import phystechsreda.model.account.ModerationStanding;
import phystechsreda.model.account.RestrictionType;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.model.account.UserRole;
import phystechsreda.model.auth.School;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.SkillTag;
import phystechsreda.repository.account.DealConfirmationChecker;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.account.InMemoryReviewRepository;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.service.account.DefaultAccountService;
import phystechsreda.service.auth.EmailVerifier;
import phystechsreda.service.auth.StubEmailVerifier;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestUsers;

class DefaultHomeControllerTest extends ConsoleTest {
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryReviewRepository reviews = new InMemoryReviewRepository();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final FakeDeals deals = new FakeDeals();
    private final DefaultAccountService accounts = new DefaultAccountService(profiles, reviews, deals);
    private final DefaultNotificationService notifications =
            new DefaultNotificationService(new InMemoryNotificationRepository());
    private final User user = TestUsers.user(1);
    private final User other = TestUsers.user(2);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(user));
        users.insert(TestUsers.stored(other));
    }

    @Test
    void constructorRejectsMissingDependencies() {
        assertThrows(NullPointerException.class, () -> new DefaultHomeController(
                null, profiles, users, new StubEmailVerifier(), notifications, screen(), null));
        assertThrows(NullPointerException.class, () -> new DefaultHomeController(
                accounts, profiles, users, new StubEmailVerifier(), null, screen(), null));
    }

    @Test
    void prepareCreatesProfileFromUser() {
        controller(new StubEmailVerifier()).prepare(user);

        assertEquals("Пользователь Номер1", profile().fullName());
        assertEquals("user01@phystech.edu", profile().phystechEmail());
        assertEquals("+79000000001", profile().contactInfo().phoneNumber());
        assertTrue(profile().emailVerified());
    }

    @Test
    void prepareKeepsExistingProfile() {
        profiles.save(AccountProfile.createFromRegistration(user.id(), "Иван Петров", "", "")
                .withContactInfo(new ContactInfo("@ivan", "")));

        controller(new StubEmailVerifier()).prepare(user);

        assertEquals("Иван Петров", profile().fullName());
        assertEquals("@ivan", profile().contactInfo().telegramHandle());
    }

    @Test
    void prepareKeepsUnverifiedEmailUnverified() {
        User unverified = new User(TestUsers.id(5), "user05@phystech.edu", "Иван Петров",
                "+79000000005", School.LFI, 1, false);

        controller(new StubEmailVerifier()).prepare(unverified);

        assertFalse(profiles.findByUserId(TestUsers.id(5)).orElseThrow().emailVerified());
    }

    @Test
    void prepareGivesModeratorRole() {
        User moderator = TestUsers.moderator(3);

        controller(new StubEmailVerifier()).prepare(moderator);

        Set<UserRole> roles = profiles.findByUserId(moderator.id()).orElseThrow().roles();
        assertEquals(Set.of(UserRole.STUDENT, UserRole.MODERATOR), roles);
    }

    @Test
    void prepareAddsModeratorRoleToStoredProfile() {
        User moderator = TestUsers.moderator(3);
        profiles.save(AccountProfile.createFromRegistration(moderator.id(), "Павел Зайцев", "", "")
                .withRoles(Set.of(UserRole.EVENT_ORGANIZER)));

        controller(new StubEmailVerifier()).prepare(moderator);

        Set<UserRole> roles = profiles.findByUserId(moderator.id()).orElseThrow().roles();
        assertEquals(Set.of(UserRole.EVENT_ORGANIZER, UserRole.MODERATOR), roles);
    }

    @Test
    void prepareTakesModeratorRoleAway() {
        profiles.save(AccountProfile.createFromRegistration(user.id(), "Иван Петров", "", "")
                .withRoles(Set.of(UserRole.STUDENT, UserRole.MODERATOR)));

        controller(new StubEmailVerifier()).prepare(user);

        assertEquals(Set.of(UserRole.STUDENT), profile().roles());
    }

    @Test
    void mainMenuShowsItems() {
        open();

        assertTrue(output().contains("Личный кабинет"));
        assertTrue(output().contains("  1  Мой профиль"));
        assertTrue(output().contains("  3  Отзывы"));
        assertTrue(output().contains("  4  Найти пользователя"));
        assertTrue(output().contains("  0  Назад"));
    }

    @Test
    void myProfileShowsPrivateData() {
        open("1");

        assertTrue(output().contains(row("Имя", "Пользователь Номер1")));
        assertTrue(output().contains(row("Почта профиля", "user01@phystech.edu — подтверждена")));
        assertTrue(output().contains(row("Общежитие", "не указано")));
        assertTrue(output().contains(row("Роли", "Студент / Обычный пользователь")));
        assertTrue(output().contains(row("Статус", "Активен")));
        assertTrue(output().contains(row("Ограничения", "нет")));
        assertTrue(output().contains(row("Токены доверия", "0")));
    }

    @Test
    void myProfileHasNoIds() {
        open("1");

        assertFalse(output().contains(user.id().toString()));
        assertFalse(output().contains("ID"));
    }

    @Test
    void myProfileShowsOwnContacts() {
        open("1");

        assertTrue(output().contains(row("Контакты", "телефон +79000000001")));
    }

    @Test
    void myProfileShowsTelegramAndPhone() {
        prepare();
        accounts.updateContactInfo(user.id(), "@ivan", "+79001234567");

        open("1");

        assertTrue(output().contains(row("Контакты", "Telegram @ivan, телефон +79001234567")));
    }

    @Test
    void myProfileShowsMissingContacts() {
        prepare();
        accounts.updateContactInfo(user.id(), "", "");

        open("1");

        assertTrue(output().contains(row("Контакты", "не указаны")));
    }

    @Test
    void myProfileShowsSkillsAndDorm() {
        prepare();
        accounts.updateSkills(user.id(), Set.of(SkillTag.PYTHON, SkillTag.JAVA), "Пишу код");
        accounts.updateDormLocation(user.id(), "Корпус 6", "412");

        open("1");

        assertTrue(output().contains(row("Навыки", "Java, Python")));
        assertTrue(output().contains(row("О себе", "Пишу код")));
        assertTrue(output().contains(row("Общежитие", "Корпус 6, комната 412")));
    }

    @Test
    void myProfileShowsEmptySkills() {
        open("1");

        assertTrue(output().contains(row("Навыки", "не указаны")));
        assertTrue(output().contains(row("О себе", "не указано")));
    }

    @Test
    void myProfileShowsRestrictions() {
        prepare();
        profiles.save(profile().withStanding(new ModerationStanding(AccountStatus.RESTRICTED, "Спам",
                Set.of(RestrictionType.CANNOT_PUBLISH, RestrictionType.CANNOT_LEAVE_REVIEWS))));

        open("1");

        assertTrue(output().contains(row("Статус", "Ограничен")));
        assertTrue(output().contains(row("Причина", "Спам")));
        assertTrue(output().contains(row("Ограничения", "Запрет на публикацию, Запрет на публикацию отзывов")));
    }

    @Test
    void myProfileWithoutReviewsShowsNoRatings() {
        open("1");

        assertTrue(output().contains("Рейтинг за задания и события"));
        assertTrue(output().contains(row("Общий", "Нет оценок")));
        assertTrue(output().contains(row("Заказчик", "Нет оценок")));
        assertTrue(output().contains(row("Исполнитель", "Нет оценок")));
        assertTrue(output().contains(row("Организатор мероприятий", "Нет оценок")));
    }

    @Test
    void profileHasNoSecondMarketplaceRating() {
        open("1");

        assertFalse(output().contains("Арендодатель"));
        assertFalse(output().contains("Барахолка"));
    }

    @Test
    void myProfileShowsRatingsAndReviews() {
        Instant now = Instant.now();
        saveReview(other.id(), user.id(), ReviewRole.PERFORMER, 5, "Отлично", now);
        saveReview(TestUsers.id(3), user.id(), ReviewRole.PERFORMER, 4, "", now);
        saveReview(other.id(), user.id(), ReviewRole.CUSTOMER, 3, "Нормально", now);

        open("1");

        assertTrue(output().contains(row("Общий", "4.00 из 5, оценок: 3")));
        assertTrue(output().contains(row("Исполнитель", "4.50 из 5, оценок: 2")));
        assertTrue(output().contains(row("Заказчик", "3.00 из 5, оценок: 1")));
        assertTrue(output().contains("      5 из 5 — «Отлично» — Пользователь Номер2, " + date(now)));
        assertTrue(output().contains("      4 из 5 — без комментария — неизвестный пользователь, " + date(now)));
    }

    @Test
    void profileShowsOnlyLatestReviews() {
        Instant now = Instant.now();
        for (int day = 1; day <= 4; day++) {
            saveReview(TestUsers.id(10 + day), user.id(), ReviewRole.PERFORMER, 5, "День " + day,
                    now.minus(day, ChronoUnit.DAYS));
        }

        open("1");

        assertTrue(output().contains("«День 3»"));
        assertFalse(output().contains("«День 4»"));
    }

    @Test
    void reviewAuthorNameComesFromProfile() {
        profiles.save(AccountProfile.createFromRegistration(other.id(), "Мария Соколова", "", ""));
        saveReview(other.id(), user.id(), ReviewRole.CUSTOMER, 5, "Спасибо", Instant.now());

        open("1");

        assertTrue(output().contains("«Спасибо» — Мария Соколова"));
    }

    @Test
    void profileWaitsForEnter() {
        open("1");

        assertTrue(output().contains("Enter — продолжить "));
    }

    @Test
    void findUserShowsPublicProfile() {
        open("4", "user02@phystech.edu");

        assertTrue(output().contains(row("Имя", "Пользователь Номер2")));
        assertTrue(output().contains(row("Общий", "Нет оценок")));
        assertFalse(output().contains("Почта профиля"));
        assertFalse(output().contains("Контакты"));
        assertFalse(output().contains("Токены доверия"));
    }

    @Test
    void findUserShowsRatings() {
        saveReview(user.id(), other.id(), ReviewRole.PERFORMER, 4, "Хорошо", Instant.now());

        open("4", "user02@phystech.edu");

        assertTrue(output().contains(row("Исполнитель", "4.00 из 5, оценок: 1")));
        assertTrue(output().contains("4 из 5 — «Хорошо» — Пользователь Номер1"));
    }

    @Test
    void findUserIgnoresEmailCase() {
        open("4", "USER02@Phystech.edu");

        assertTrue(output().contains(row("Имя", "Пользователь Номер2")));
    }

    @Test
    void dealPartnerSeesContacts() {
        deals.confirmed = true;

        open("4", "user02@phystech.edu");

        assertTrue(output().contains(row("Контакты", "телефон +79000000002")));
    }

    @Test
    void findUnknownUserShowsError() {
        open("4", "nobody@phystech.edu");

        assertTrue(output().contains("Пользователь не найден."));
    }

    @Test
    void editSectionShowsItems() {
        open("2");

        assertTrue(output().contains("Личный кабинет / Изменить профиль"));
        assertTrue(output().contains("  1  Изменить имя"));
        assertTrue(output().contains("  7  Проверить допуск к сделке"));
    }

    @Test
    void changeNameSavesName() {
        open("2", "1", "Иван Петров");

        assertEquals("Иван Петров", profile().fullName());
        assertTrue(output().contains("Имя сохранено."));
    }

    @Test
    void blankNameIsRejected() {
        open("2", "1", "   ");

        assertTrue(output().contains("Укажите имя."));
        assertEquals("Пользователь Номер1", profile().fullName());
    }

    @Test
    void cancelledInputSkipsPause() {
        open("2", "1", "0");

        assertFalse(output().contains("Enter — продолжить "));
    }

    @Test
    void changeEmailSavesLowerCaseEmail() {
        open("2", "2", "New@Phystech.edu");

        assertEquals("new@phystech.edu", profile().phystechEmail());
        assertFalse(profile().emailVerified());
        assertTrue(output().contains("Почта профиля сохранена. Для входа используется адрес регистрации."));
    }

    @Test
    void changeEmailRejectsOtherDomain() {
        open("2", "2", "ivan@mail.ru");

        assertTrue(output().contains("Укажите корректную почту @phystech.edu."));
        assertEquals("user01@phystech.edu", profile().phystechEmail());
    }

    @Test
    void verifyEmailConfirmsNewEmail() {
        open("2", "2", "new@phystech.edu", "", "3");

        assertTrue(profile().emailVerified());
        assertTrue(output().contains("Почта профиля подтверждена."));
    }

    @Test
    void verifyEmailFailsWhenVerifierRejects() {
        controller(email -> false, "2", "3").open(user);

        assertTrue(output().contains("Не удалось подтвердить почту профиля."));
    }

    @Test
    void changeContactsSavesTelegramAndPhone() {
        open("2", "4", "@ivan", "+79991234567");

        assertEquals(new ContactInfo("@ivan", "+79991234567"), profile().contactInfo());
        assertTrue(output().contains("Контакты сохранены."));
    }

    @Test
    void changeContactsAllowsEmptyPhone() {
        open("2", "4", "@ivan", "");

        assertEquals(new ContactInfo("@ivan", ""), profile().contactInfo());
    }

    @Test
    void changeContactsRejectsWrongPhone() {
        open("2", "4", "@ivan", "123");

        assertTrue(output().contains("Телефон должен быть в формате +7XXXXXXXXXX."));
    }

    @Test
    void changeDormSavesLocation() {
        open("2", "5", "Корпус 6", "412");

        assertEquals(new DormLocation("Корпус 6", "412"), profile().location());
        assertTrue(output().contains("Адрес сохранён."));
    }

    @Test
    void changeSkillsSavesSkillsAndDescription() {
        open("2", "6", "1 2", "Пишу код");

        assertEquals(Set.of(SkillTag.JAVA, SkillTag.PYTHON), profile().skills());
        assertEquals("Пишу код", profile().skillsDescription());
        assertTrue(output().contains("Навыки сохранены."));
    }

    @Test
    void changeSkillsShowsNumberedList() {
        open("2", "6");

        assertTrue(output().contains("  1  Java"));
        assertTrue(output().contains(" 10  3D-печать"));
        assertTrue(output().contains("Введите номера через пробел. Например: 1 4"));
        assertFalse(output().contains("JAVA"));
    }

    @Test
    void changeSkillsShowsCurrentValues() {
        prepare();
        accounts.updateSkills(user.id(), Set.of(SkillTag.PHOTOGRAPHY), "Снимаю");

        open("2", "6", "8");

        assertTrue(output().contains("Что вы умеете? Сейчас: Фотография."));
        assertTrue(output().contains("Расскажите, что умеете. Сейчас: Снимаю."));
    }

    @Test
    void emptySkillsLineClearsSkills() {
        prepare();
        accounts.updateSkills(user.id(), Set.of(SkillTag.JAVA), "Java");

        open("2", "6", "", "");

        assertTrue(profile().skills().isEmpty());
        assertEquals("", profile().skillsDescription());
    }

    @Test
    void wrongSkillNumberIsAskedAgain() {
        open("2", "6", "11", "один", "3", "Пишу на C++");

        assertTrue(output().contains("Нужны номера из списка через пробел. Например: 1 4"));
        assertEquals(Set.of(SkillTag.CPP), profile().skills());
    }

    @Test
    void backFromDescriptionReturnsToSkills() {
        open("2", "6", "1", "0", "2", "Python");

        assertEquals(Set.of(SkillTag.PYTHON), profile().skills());
        assertEquals("Python", profile().skillsDescription());
    }

    @Test
    void backFromSkillsKeepsProfile() {
        prepare();
        accounts.updateSkills(user.id(), Set.of(SkillTag.JAVA), "Java");

        open("2", "6", "0");

        assertEquals(Set.of(SkillTag.JAVA), profile().skills());
        assertFalse(output().contains("Enter — продолжить "));
    }

    @Test
    void dealCheckPassesWithPhone() {
        open("2", "7", "1");

        assertTrue(output().contains("  1  Задание или событие"));
        assertTrue(output().contains("Условия для участия выполнены."));
    }

    @Test
    void dealCheckNeedsDormForHandover() {
        open("2", "7", "2");

        assertTrue(output().contains("Укажите корпус/общежитие и комнату для передачи вещей или участия"));
    }

    @Test
    void dealCheckCanBeCancelled() {
        open("2", "7", "0");

        assertFalse(output().contains("Условия для участия выполнены."));
        assertFalse(output().contains("Enter — продолжить "));
    }

    private void open(String... lines) {
        controller(new StubEmailVerifier(), lines).open(user);
    }

    private void prepare() {
        controller(new StubEmailVerifier()).prepare(user);
    }

    private DefaultHomeController controller(EmailVerifier verifier, String... lines) {
        return new DefaultHomeController(accounts, profiles, users, verifier, notifications, screen(lines), null);
    }

    private AccountProfile profile() {
        return profiles.findByUserId(user.id()).orElseThrow();
    }

    private void saveReview(UUID author, UUID target, ReviewRole role, int rating, String comment, Instant time) {
        reviews.save(new Review(UUID.randomUUID(), author, target, UUID.randomUUID(), role, rating, comment,
                time, false, false));
    }

    private static String row(String name, String value) {
        return "  " + name + " ".repeat(Math.max(2, 25 - name.length())) + value;
    }

    private static String date(Instant time) {
        return DateTimeFormatter.ofPattern("dd.MM.yyyy").format(time.atZone(ZoneId.systemDefault()));
    }

    private static class FakeDeals implements DealConfirmationChecker {
        private boolean confirmed;

        @Override
        public boolean hasConfirmedDealBetween(UUID firstUserId, UUID secondUserId) {
            return confirmed;
        }
    }
}
