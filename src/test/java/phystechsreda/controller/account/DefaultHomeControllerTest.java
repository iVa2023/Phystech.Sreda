package phystechsreda.controller.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.ContactInfo;
import phystechsreda.model.account.DormLocation;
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
import phystechsreda.service.account.DefaultAccountService;
import phystechsreda.service.auth.EmailVerifier;
import phystechsreda.service.auth.StubEmailVerifier;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestUsers;

class DefaultHomeControllerTest extends ConsoleTest {
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryReviewRepository reviews = new InMemoryReviewRepository();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final FakeDeals deals = new FakeDeals();
    private final DefaultAccountService accounts = new DefaultAccountService(profiles, reviews, deals);
    private final User user = TestUsers.user(1);
    private final User other = TestUsers.user(2);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(user));
        users.insert(TestUsers.stored(other));
    }

    @Test
    void constructorRejectsMissingDependencies() {
        assertThrows(NullPointerException.class,
                () -> new DefaultHomeController(null, profiles, users, new StubEmailVerifier(), screen(), null));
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
        profiles.save(AccountProfile.createFromRegistration(user.id(), "Иван Петров", "", ""));

        controller(new StubEmailVerifier()).prepare(user);

        assertEquals("Иван Петров", profile().fullName());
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
    void mainMenuShowsItems() {
        open();

        assertTrue(output().contains("Личный кабинет"));
        assertTrue(output().contains("  1  Мой профиль"));
        assertTrue(output().contains("  4  Найти пользователя"));
        assertTrue(output().contains("  0  Назад"));
    }

    @Test
    void myProfileShowsPrivateData() {
        open("1");

        assertTrue(output().contains("Профиль: Пользователь Номер1"));
        assertTrue(output().contains("ID аккаунта: " + user.id()));
        assertTrue(output().contains("Почта профиля: user01@phystech.edu — Подтверждена"));
        assertTrue(output().contains("Роли: [Студент / Обычный пользователь]"));
        assertTrue(output().contains("Статус: Активен"));
        assertTrue(output().contains("Токены доверия: 0"));
    }

    @Test
    void myProfileShowsOwnContacts() {
        open("1");

        assertTrue(output().contains("Контакты: Telegram , телефон +79000000001"));
    }

    @Test
    void myProfileWithoutReviewsShowsNoRatings() {
        open("1");

        assertTrue(output().contains("Общий рейтинг: Нет оценок"));
        assertTrue(output().contains("Заказчик — Нет оценок"));
    }

    @Test
    void myProfileShowsReviews() {
        Review review = new Review(UUID.randomUUID(), other.id(), user.id(), UUID.randomUUID(),
                ReviewRole.PERFORMER, 5, "Отлично", null, false, false);
        reviews.save(review);

        open("1");

        assertTrue(output().contains("Общий рейтинг: 5.00 / 5.00 (1)"));
        assertTrue(output().contains("Исполнитель — 5.00 / 5.00 (1)"));
        assertTrue(output().contains("  " + review.id() + " | 5/5 | Отлично"));
    }

    @Test
    void profileWaitsForEnter() {
        open("1");

        assertTrue(output().contains("Enter — продолжить "));
    }

    @Test
    void findUserShowsPublicProfile() {
        open("4", "user02@phystech.edu");

        assertTrue(output().contains("Профиль: Пользователь Номер2"));
        assertFalse(output().contains("ID аккаунта:"));
        assertFalse(output().contains("Контакты:"));
    }

    @Test
    void findUserIgnoresEmailCase() {
        open("4", "USER02@Phystech.edu");

        assertTrue(output().contains("Профиль: Пользователь Номер2"));
    }

    @Test
    void dealPartnerSeesContacts() {
        deals.confirmed = true;

        open("4", "user02@phystech.edu");

        assertTrue(output().contains("Контакты: Telegram , телефон +79000000002"));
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
        open("2", "6", "java, python", "Пишу код");

        assertEquals(Set.of(SkillTag.JAVA, SkillTag.PYTHON), profile().skills());
        assertEquals("Пишу код", profile().skillsDescription());
        assertTrue(output().contains("Навыки сохранены."));
    }

    @Test
    void changeSkillsShowsAllOptions() {
        open("2", "6");

        assertTrue(output().contains("Навыки — [JAVA, PYTHON, CPP,"));
    }

    @Test
    void emptySkillsLineClearsSkills() {
        DefaultHomeController controller = controller(new StubEmailVerifier(), "2", "6", "", "");
        controller.prepare(user);
        accounts.updateSkills(user.id(), Set.of(SkillTag.JAVA), "Java");

        controller.open(user);

        assertTrue(profile().skills().isEmpty());
    }

    @Test
    void unknownSkillShowsError() {
        open("2", "6", "кулинария");

        assertTrue(output().contains("No enum constant"));
    }

    @Test
    void dealCheckPassesWithPhone() {
        open("2", "7", "нет");

        assertTrue(output().contains("Условия для участия выполнены."));
    }

    @Test
    void dealCheckNeedsDormForHandover() {
        open("2", "7", "да");

        assertTrue(output().contains("Укажите корпус/общежитие и комнату для передачи вещей или участия"));
    }

    @Test
    void dealCheckRejectsOtherAnswer() {
        open("2", "7", "может быть");

        assertTrue(output().contains("Введите да или нет."));
    }

    @Test
    void reviewSectionShowsItems() {
        open("3");

        assertTrue(output().contains("Личный кабинет / Отзывы"));
        assertTrue(output().contains("  3  Запросить или подтвердить удаление отзыва"));
    }

    @Test
    void leaveReviewSavesReview() {
        deals.confirmed = true;

        open("3", "1", "user02@phystech.edu", UUID.randomUUID().toString(), "performer", "5", "Отлично");

        assertTrue(output().contains("Отзыв сохранён. ID: "));
        assertEquals(1, reviews.findByTargetUserId(other.id()).size());
    }

    @Test
    void leaveReviewShowsRoles() {
        open("3", "1", "user02@phystech.edu", UUID.randomUUID().toString());

        assertTrue(output().contains("Роль получателя — [CUSTOMER, PERFORMER, EVENT_ORGANIZER, ITEM_OWNER_RENTER]"));
    }

    @Test
    void leaveReviewWithoutDealFails() {
        open("3", "1", "user02@phystech.edu", UUID.randomUUID().toString(), "customer", "5", "Отлично");

        assertTrue(output().contains("Отзыв доступен только участникам завершённого задания"));
        assertTrue(reviews.findByTargetUserId(other.id()).isEmpty());
    }

    @Test
    void editReviewChangesRating() {
        Review review = saveReview(user.id(), other.id(), false);

        open("3", "2", review.id().toString(), "4", "Лучше");

        assertTrue(output().contains("Отзыв обновлён."));
        assertEquals(4, reviews.findById(review.id()).orElseThrow().rating());
    }

    @Test
    void wrongReviewIdShowsError() {
        open("3", "2", "123");

        assertTrue(output().contains("Invalid UUID string: 123"));
    }

    @Test
    void firstDeletionRequestWaitsForOtherSide() {
        Review review = saveReview(user.id(), other.id(), false);

        open("3", "3", review.id().toString());

        assertTrue(output().contains("Запрос сохранён. Требуется согласие второй стороны."));
        assertTrue(reviews.findById(review.id()).isPresent());
    }

    @Test
    void secondDeletionRequestDeletesReview() {
        Review review = saveReview(other.id(), user.id(), true);

        open("3", "3", review.id().toString());

        assertTrue(output().contains("Отзыв удалён."));
        assertTrue(reviews.findById(review.id()).isEmpty());
    }

    private void open(String... lines) {
        controller(new StubEmailVerifier(), lines).open(user);
    }

    private DefaultHomeController controller(EmailVerifier verifier, String... lines) {
        return new DefaultHomeController(accounts, profiles, users, verifier, screen(lines), null);
    }

    private AccountProfile profile() {
        return profiles.findByUserId(user.id()).orElseThrow();
    }

    private Review saveReview(UUID author, UUID target, boolean authorWantsDeletion) {
        Review review = new Review(UUID.randomUUID(), author, target, UUID.randomUUID(),
                ReviewRole.CUSTOMER, 3, "Нормально", null, authorWantsDeletion, false);
        reviews.save(review);
        return review;
    }

    private static class FakeDeals implements DealConfirmationChecker {
        private boolean confirmed;

        @Override
        public boolean hasConfirmedDealBetween(UUID firstUserId, UUID secondUserId) {
            return confirmed;
        }

        @Override
        public boolean hasConfirmedDeal(UUID dealId, UUID firstUserId, UUID secondUserId) {
            return confirmed;
        }
    }
}
