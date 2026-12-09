package phystechsreda.controller.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.model.auth.User;
import phystechsreda.model.notifications.Notification;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.account.InMemoryDealConfirmationChecker;
import phystechsreda.repository.account.InMemoryReviewRepository;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.service.account.DefaultAccountService;
import phystechsreda.service.auth.StubEmailVerifier;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestUsers;

class DefaultHomeControllerReviewsTest extends ConsoleTest {
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryReviewRepository reviews = new InMemoryReviewRepository();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final DefaultNotificationService notifications =
            new DefaultNotificationService(new InMemoryNotificationRepository());
    private final User user = TestUsers.user(1);
    private final User other = TestUsers.user(2);
    private final Instant now = Instant.now();

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(user));
        users.insert(TestUsers.stored(other));
    }

    @Test
    void reviewSectionShowsItems() {
        open("3");

        assertTrue(output().contains("Личный кабинет / Отзывы"));
        assertTrue(output().contains("  1  Отзывы обо мне"));
        assertTrue(output().contains("  2  Мои отзывы"));
        assertFalse(output().contains("Оставить отзыв"));
    }

    @Test
    void noReviewsAboutMe() {
        open("3", "1");

        assertTrue(output().contains("О вас пока нет отзывов."));
    }

    @Test
    void noOwnReviews() {
        open("3", "2");

        assertTrue(output().contains("Вы ещё не оставляли отзывов."));
    }

    @Test
    void reviewsAboutMeAreReadable() {
        Review review = save(other.id(), user.id(), ReviewRole.PERFORMER, false, false);

        open("3", "1");

        assertTrue(output().contains("  1  Исполнитель, автор Пользователь Номер2 — 4 из 5 — «Нормально» — "
                + date()));
        assertFalse(output().contains(review.id().toString()));
        assertFalse(output().contains("PERFORMER"));
    }

    @Test
    void ownReviewsAreReadable() {
        save(user.id(), other.id(), ReviewRole.CUSTOMER, false, false);

        open("3", "2");

        assertTrue(output().contains("  1  Пользователь Номер2 (Заказчик) — 4 из 5 — «Нормально» — " + date()));
    }

    @Test
    void reviewWithoutCommentIsReadable() {
        reviews.save(new Review(UUID.randomUUID(), other.id(), user.id(), UUID.randomUUID(),
                ReviewRole.CUSTOMER, 2, "", now, false, false));

        open("3", "1");

        assertTrue(output().contains("2 из 5 — без комментария"));
    }

    @Test
    void ownReviewCardShowsDetailsAndActions() {
        save(user.id(), other.id(), ReviewRole.CUSTOMER, false, false);

        open("3", "2", "1");

        assertTrue(output().contains(row("Автор", "Пользователь Номер1")));
        assertTrue(output().contains(row("О ком", "Пользователь Номер2")));
        assertTrue(output().contains(row("Роль в сделке", "Заказчик")));
        assertTrue(output().contains(row("Оценка", "4 из 5")));
        assertTrue(output().contains(row("Комментарий", "«Нормально»")));
        assertTrue(output().contains(row("Дата", date())));
        assertTrue(output().contains("  1  Изменить"));
        assertTrue(output().contains("  2  Попросить удалить"));
    }

    @Test
    void reviewAboutMeCannotBeEdited() {
        save(other.id(), user.id(), ReviewRole.CUSTOMER, false, false);

        open("3", "1", "1");

        assertTrue(output().contains("  1  Попросить удалить"));
        assertFalse(output().contains("  2  Попросить удалить"));
    }

    @Test
    void editReviewChangesRatingAndComment() {
        Review review = save(user.id(), other.id(), ReviewRole.CUSTOMER, false, false);

        open("3", "2", "1", "1", "2", "Опоздал");

        Review edited = reviews.findById(review.id()).orElseThrow();
        assertEquals(2, edited.rating());
        assertEquals("Опоздал", edited.comment());
        assertTrue(output().contains("Отзыв обновлён."));
        assertTrue(output().contains("  5  Отлично"));
        assertEquals("Отзыв о вас изменён: Пользователь Номер1 теперь ставит 2 из 5.", lastNotification(other));
    }

    @Test
    void editReviewKeepsCommentOnEnter() {
        Review review = save(user.id(), other.id(), ReviewRole.CUSTOMER, false, false);

        open("3", "2", "1", "1", "5", "");

        Review edited = reviews.findById(review.id()).orElseThrow();
        assertEquals(5, edited.rating());
        assertEquals("Нормально", edited.comment());
    }

    @Test
    void backFromCommentReturnsToRating() {
        Review review = save(user.id(), other.id(), ReviewRole.CUSTOMER, false, false);

        open("3", "2", "1", "1", "1", "0", "3", "");

        assertEquals(3, reviews.findById(review.id()).orElseThrow().rating());
    }

    @Test
    void backFromRatingKeepsReview() {
        Review review = save(user.id(), other.id(), ReviewRole.CUSTOMER, false, false);

        open("3", "2", "1", "1", "0");

        assertEquals(4, reviews.findById(review.id()).orElseThrow().rating());
        assertTrue(notifications.findAll(other.id()).isEmpty());
    }

    @Test
    void authorAsksForDeletion() {
        Review review = save(user.id(), other.id(), ReviewRole.CUSTOMER, false, false);

        open("3", "2", "1", "2", "1");

        assertTrue(reviews.findById(review.id()).orElseThrow().authorRequestedDeletion());
        assertTrue(output().contains("Отзыв удалится, только когда вторая сторона согласится."));
        assertTrue(output().contains("Запрос отправлен. Отзыв удалится, когда вторая сторона согласится."));
        assertEquals("Пользователь Номер1 просит удалить отзыв с оценкой 4 из 5. "
                + "Ответить можно в личном кабинете, пункт «Отзывы».", lastNotification(other));
    }

    @Test
    void deletionCanBeCancelled() {
        Review review = save(user.id(), other.id(), ReviewRole.CUSTOMER, false, false);

        open("3", "2", "1", "2", "0");

        assertFalse(reviews.findById(review.id()).orElseThrow().authorRequestedDeletion());
        assertTrue(output().contains("  0  Не удалять"));
    }

    @Test
    void targetAsksForDeletion() {
        Review review = save(other.id(), user.id(), ReviewRole.PERFORMER, false, false);

        open("3", "1", "1", "1", "1");

        assertTrue(reviews.findById(review.id()).orElseThrow().targetRequestedDeletion());
        assertEquals(1, notifications.findAll(other.id()).size());
    }

    @Test
    void otherSideRequestIsShownInList() {
        save(other.id(), user.id(), ReviewRole.PERFORMER, true, false);

        open("3", "1");

        assertTrue(output().contains("«Нормально» — " + date() + " — просят удалить"));
    }

    @Test
    void ownRequestIsShownInList() {
        save(user.id(), other.id(), ReviewRole.PERFORMER, true, false);

        open("3", "2", "1");

        assertTrue(output().contains(" — вы попросили удалить"));
        assertTrue(output().contains(row("Удаление", "вы попросили удалить, ждём согласия второй стороны")));
        assertTrue(output().contains("  1  Изменить"));
        assertFalse(output().contains("Попросить удалить"));
        assertFalse(output().contains("Согласиться на удаление"));
    }

    @Test
    void targetAgreesToDeletion() {
        Review review = save(other.id(), user.id(), ReviewRole.PERFORMER, true, false);

        open("3", "1", "1", "1", "1");

        assertTrue(output().contains(row("Удаление", "вторая сторона просит удалить отзыв")));
        assertTrue(output().contains("Отзыв удалится насовсем и перестанет влиять на рейтинг."));
        assertTrue(output().contains("Отзыв удалён: обе стороны согласились."));
        assertTrue(reviews.findById(review.id()).isEmpty());
        assertEquals("Отзыв с оценкой 4 из 5 удалён по взаимному согласию с пользователем Пользователь Номер1.",
                lastNotification(other));
    }

    @Test
    void authorAgreesToDeletion() {
        Review review = save(user.id(), other.id(), ReviewRole.CUSTOMER, false, true);

        open("3", "2", "1", "2", "1");

        assertTrue(output().contains("  2  Согласиться на удаление"));
        assertTrue(reviews.findById(review.id()).isEmpty());
    }

    @Test
    void deletedReviewIsGoneFromProfile() {
        save(other.id(), user.id(), ReviewRole.PERFORMER, true, false);

        open("3", "1", "1", "1", "1", "0", "0", "1");

        assertTrue(output().contains(row("Исполнитель", "Нет оценок")));
    }

    @Test
    void vanishedReviewShowsError() {
        Review review = save(user.id(), other.id(), ReviewRole.CUSTOMER, false, false);
        ForgetfulReviews forgetful = new ForgetfulReviews();
        forgetful.save(review);
        DefaultAccountService accounts = new DefaultAccountService(profiles, forgetful,
                new InMemoryDealConfirmationChecker());

        new DefaultHomeController(accounts, profiles, users, new StubEmailVerifier(), notifications,
                screen("3", "2", "1", "2", "1"), null).open(user);

        assertTrue(output().contains("Отзыв не найден"));
    }

    private void open(String... lines) {
        DefaultAccountService accounts = new DefaultAccountService(profiles, reviews,
                new InMemoryDealConfirmationChecker());
        new DefaultHomeController(accounts, profiles, users, new StubEmailVerifier(), notifications,
                screen(lines), null).open(user);
    }

    private Review save(UUID author, UUID target, ReviewRole role, boolean byAuthor, boolean byTarget) {
        return reviews.save(new Review(UUID.randomUUID(), author, target, UUID.randomUUID(), role, 4,
                "Нормально", now, byAuthor, byTarget));
    }

    private String lastNotification(User receiver) {
        List<Notification> all = notifications.findAll(receiver.id());
        return all.getFirst().text();
    }

    private String date() {
        return DateTimeFormatter.ofPattern("dd.MM.yyyy").format(now.atZone(ZoneId.systemDefault()));
    }

    private static String row(String name, String value) {
        return "  " + name + " ".repeat(Math.max(2, 25 - name.length())) + value;
    }

    private static class ForgetfulReviews extends InMemoryReviewRepository {
        @Override
        public Optional<Review> findById(UUID reviewId) {
            return Optional.empty();
        }
    }
}
