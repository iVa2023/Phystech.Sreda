package phystechsreda.service.account;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.AccountStatus;
import phystechsreda.model.account.ContactInfo;
import phystechsreda.model.account.DormLocation;
import phystechsreda.model.account.ModerationStanding;
import phystechsreda.model.account.PublicAccountView;
import phystechsreda.model.account.RestrictionType;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.model.account.UserRole;
import phystechsreda.model.common.SkillTag;
import phystechsreda.repository.account.DealConfirmationChecker;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.account.InMemoryReviewRepository;

class DefaultAccountServiceTest {
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryReviewRepository reviews = new InMemoryReviewRepository();
    private final FakeDeals deals = new FakeDeals();
    private final DefaultAccountService service = new DefaultAccountService(profiles, reviews, deals);
    private final UUID ivan = UUID.randomUUID();
    private final UUID anna = UUID.randomUUID();
    private final UUID deal = UUID.randomUUID();

    @Test
    void constructorRejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new DefaultAccountService(null, reviews, deals));
        assertThrows(IllegalArgumentException.class, () -> new DefaultAccountService(profiles, null, deals));
        assertThrows(IllegalArgumentException.class, () -> new DefaultAccountService(profiles, reviews, null));
    }

    @Test
    void initializeProfileSavesProfile() {
        AccountProfile profile = service.initializeProfileOnRegistration(
                ivan, "Иван Петров", "ivan@phystech.edu", "+79001234567");

        assertEquals(profile, profiles.findByUserId(ivan).orElseThrow());
        assertEquals("Иван Петров", profile.fullName());
    }

    @Test
    void viewOfUnknownUserCreatesEmptyProfile() {
        PublicAccountView view = service.getAccountView(ivan, anna);

        assertEquals("", view.profile().fullName());
        assertTrue(profiles.findByUserId(anna).isPresent());
    }

    @Test
    void ownerSeesOwnContacts() {
        service.updateContactInfo(ivan, "@ivan", "");

        PublicAccountView view = service.getAccountView(ivan, ivan);

        assertEquals(Optional.of(new ContactInfo("@ivan", "")), view.visibleContactInfo());
    }

    @Test
    void strangerDoesNotSeeContacts() {
        service.updateContactInfo(anna, "@anna", "");

        PublicAccountView view = service.getAccountView(ivan, anna);

        assertTrue(view.visibleContactInfo().isEmpty());
    }

    @Test
    void dealPartnerSeesContacts() {
        service.updateContactInfo(anna, "@anna", "");
        deals.confirmed = true;

        PublicAccountView view = service.getAccountView(ivan, anna);

        assertEquals("@anna", view.visibleContactInfo().orElseThrow().telegramHandle());
    }

    @Test
    void anonymousViewerDoesNotSeeContacts() {
        deals.confirmed = true;

        PublicAccountView view = service.getAccountView(null, anna);

        assertTrue(view.visibleContactInfo().isEmpty());
    }

    @Test
    void viewShowsRatingsByRole() {
        reviews.save(review(ivan, anna, ReviewRole.CUSTOMER, 4));
        reviews.save(review(ivan, anna, ReviewRole.PERFORMER, 5));

        PublicAccountView view = service.getAccountView(ivan, anna);

        assertEquals("4.50 из 5, оценок: 2", view.compositeRatingDisplay());
        assertEquals("4.00 из 5, оценок: 1", view.roleRatingsDisplay().get(ReviewRole.CUSTOMER));
        assertEquals("Нет оценок", view.roleRatingsDisplay().get(ReviewRole.EVENT_ORGANIZER));
        assertEquals(1, view.reviewsByRole().get(ReviewRole.PERFORMER).size());
    }

    @Test
    void updateFullNameSavesName() {
        service.updateFullName(ivan, "Иван Петров");

        assertEquals("Иван Петров", profile(ivan).fullName());
    }

    @Test
    void sameEmailKeepsVerification() {
        service.initializeProfileOnRegistration(ivan, "Иван", "ivan@phystech.edu", "");
        service.verifyPhystechEmail(ivan);

        AccountProfile profile = service.updatePhystechEmail(ivan, " IVAN@phystech.edu ");

        assertTrue(profile.emailVerified());
    }

    @Test
    void newEmailResetsVerification() {
        service.initializeProfileOnRegistration(ivan, "Иван", "ivan@phystech.edu", "");
        service.verifyPhystechEmail(ivan);

        AccountProfile profile = service.updatePhystechEmail(ivan, "petrov@phystech.edu");

        assertEquals("petrov@phystech.edu", profile.phystechEmail());
        assertFalse(profile.emailVerified());
    }

    @Test
    void verifyEmailMarksEmailVerified() {
        service.updatePhystechEmail(ivan, "ivan@phystech.edu");

        service.verifyPhystechEmail(ivan);

        assertTrue(profile(ivan).emailVerified());
    }

    @Test
    void verifyWithoutEmailFails() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.verifyPhystechEmail(ivan));

        assertEquals("Сначала укажите почту в домене @phystech.edu", error.getMessage());
    }

    @Test
    void updateContactInfoSavesContacts() {
        service.updateContactInfo(ivan, "@ivan", "+79001234567");

        assertEquals(new ContactInfo("@ivan", "+79001234567"), profile(ivan).contactInfo());
    }

    @Test
    void updateDormLocationSavesLocation() {
        service.updateDormLocation(ivan, "Корпус 6", "412");

        assertEquals(new DormLocation("Корпус 6", "412"), profile(ivan).location());
    }

    @Test
    void updateSkillsSavesSkills() {
        service.updateSkills(ivan, Set.of(SkillTag.JAVA), "Пишу код");

        assertEquals(Set.of(SkillTag.JAVA), profile(ivan).skills());
        assertEquals("Пишу код", profile(ivan).skillsDescription());
    }

    @Test
    void moderatorChangesStanding() {
        makeRole(anna, UserRole.MODERATOR);
        ModerationStanding restricted = restricted(RestrictionType.CANNOT_PUBLISH);

        service.updateModerationStanding(anna, ivan, restricted);

        assertEquals(restricted, profile(ivan).standing());
    }

    @Test
    void studentCannotChangeStanding() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.updateModerationStanding(anna, ivan, ModerationStanding.normal()));

        assertEquals("Только модератор платформы может менять статус аккаунта", error.getMessage());
    }

    @Test
    void moderatorChangesRoles() {
        makeRole(anna, UserRole.MODERATOR);

        service.updateUserRoles(anna, ivan, Set.of(UserRole.DORM_ADMIN));

        assertEquals(Set.of(UserRole.DORM_ADMIN), profile(ivan).roles());
    }

    @Test
    void studentCannotChangeRoles() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.updateUserRoles(anna, ivan, Set.of(UserRole.EVENT_ORGANIZER)));

        assertEquals("Недостаточно прав для изменения ролей", error.getMessage());
    }

    @Test
    void dormAdminGivesOrganizerRole() {
        makeRole(anna, UserRole.DORM_ADMIN);

        service.updateUserRoles(anna, ivan, Set.of(UserRole.EVENT_ORGANIZER));

        assertEquals(Set.of(UserRole.EVENT_ORGANIZER), profile(ivan).roles());
    }

    @Test
    void dormAdminCannotGiveModeratorRole() {
        makeRole(anna, UserRole.DORM_ADMIN);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.updateUserRoles(anna, ivan, Set.of(UserRole.MODERATOR)));

        assertEquals("Только модератор может менять административные роли", error.getMessage());
    }

    @Test
    void dormAdminCannotChangeOtherDormAdmin() {
        makeRole(anna, UserRole.DORM_ADMIN);
        makeRole(ivan, UserRole.DORM_ADMIN);

        assertThrows(IllegalStateException.class, () -> service.updateUserRoles(anna, ivan, null));
    }

    @Test
    void trustTokensAreAdded() {
        service.adjustTrustTokens(ivan, 3);

        AccountProfile profile = service.adjustTrustTokens(ivan, 2);

        assertEquals(5, profile.trustTokens());
    }

    @Test
    void trustTokensNeverGoBelowZero() {
        service.adjustTrustTokens(ivan, 3);

        AccountProfile profile = service.adjustTrustTokens(ivan, -10);

        assertEquals(0, profile.trustTokens());
    }

    @Test
    void userWithContactsCanParticipate() {
        service.updateContactInfo(ivan, "@ivan", "");

        assertDoesNotThrow(() -> service.assertCanParticipateInDeal(ivan, false));
    }

    @Test
    void userWithContactsAndDormCanParticipateWithHandover() {
        service.updateContactInfo(ivan, "@ivan", "");
        service.updateDormLocation(ivan, "Корпус 6", "412");

        assertDoesNotThrow(() -> service.assertCanParticipateInDeal(ivan, true));
    }

    @Test
    void restrictedUserCannotParticipate() {
        profiles.save(AccountProfile.createDefault(ivan).withStanding(restricted(RestrictionType.CANNOT_APPLY)));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.assertCanParticipateInDeal(ivan, false));

        assertEquals("Аккаунт ограничен: Спам", error.getMessage());
    }

    @Test
    void userWithoutContactsCannotParticipate() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.assertCanParticipateInDeal(ivan, false));

        assertEquals("Укажите Telegram или телефон для участия в сделках", error.getMessage());
    }

    @Test
    void handoverNeedsDormLocation() {
        service.updateContactInfo(ivan, "@ivan", "");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.assertCanParticipateInDeal(ivan, true));

        assertEquals("Укажите корпус/общежитие и комнату для передачи вещей или участия", error.getMessage());
    }

    @Test
    void leaveReviewSavesReview() {
        deals.confirmed = true;

        Review review = service.leaveReview(ivan, anna, deal, ReviewRole.PERFORMER, 5, "Отлично");

        assertEquals(review, reviews.findById(review.id()).orElseThrow());
        assertEquals(5, review.rating());
        assertEquals(anna, review.targetUserId());
    }

    @Test
    void reviewNeedsConfirmedDeal() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.leaveReview(ivan, anna, deal, ReviewRole.PERFORMER, 5, "Отлично"));

        assertEquals("Отзыв доступен только участникам завершённого задания", error.getMessage());
    }

    @Test
    void blockedUserCannotLeaveReview() {
        deals.confirmed = true;
        profiles.save(AccountProfile.createDefault(ivan)
                .withStanding(new ModerationStanding(AccountStatus.BLOCKED, "Спам", Set.of())));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.leaveReview(ivan, anna, deal, ReviewRole.PERFORMER, 5, "Отлично"));

        assertEquals("Вам запрещено оставлять отзывы", error.getMessage());
    }

    @Test
    void reviewRestrictionForbidsReview() {
        deals.confirmed = true;
        profiles.save(AccountProfile.createDefault(ivan)
                .withStanding(restricted(RestrictionType.CANNOT_LEAVE_REVIEWS)));

        assertThrows(IllegalStateException.class,
                () -> service.leaveReview(ivan, anna, deal, ReviewRole.PERFORMER, 5, "Отлично"));
    }

    @Test
    void secondReviewForSameDealIsRejected() {
        deals.confirmed = true;
        service.leaveReview(ivan, anna, deal, ReviewRole.PERFORMER, 5, "Отлично");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.leaveReview(ivan, anna, deal, ReviewRole.PERFORMER, 4, "Ещё раз"));

        assertEquals("Отзыв по этому заданию уже существует", error.getMessage());
    }

    @Test
    void authorEditsOwnReview() {
        Review review = reviews.save(review(ivan, anna, ReviewRole.CUSTOMER, 3));

        Review edited = service.editOwnReview(ivan, review.id(), 5, "Передумал");

        assertEquals(5, reviews.findById(review.id()).orElseThrow().rating());
        assertEquals("Передумал", edited.comment());
    }

    @Test
    void editUnknownReviewFails() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.editOwnReview(ivan, UUID.randomUUID(), 5, ""));

        assertEquals("Отзыв не найден", error.getMessage());
    }

    @Test
    void otherUserCannotEditReview() {
        Review review = reviews.save(review(ivan, anna, ReviewRole.CUSTOMER, 3));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.editOwnReview(anna, review.id(), 1, ""));

        assertEquals("Можно редактировать только собственные отзывы", error.getMessage());
    }

    @Test
    void firstDeletionRequestKeepsReview() {
        Review review = reviews.save(review(ivan, anna, ReviewRole.CUSTOMER, 3));

        boolean deleted = service.requestMutualReviewDeletion(ivan, review.id());

        assertFalse(deleted);
        assertTrue(reviews.findById(review.id()).orElseThrow().authorRequestedDeletion());
    }

    @Test
    void targetRequestIsSaved() {
        Review review = reviews.save(review(ivan, anna, ReviewRole.CUSTOMER, 3));

        service.requestMutualReviewDeletion(anna, review.id());

        assertTrue(reviews.findById(review.id()).orElseThrow().targetRequestedDeletion());
    }

    @Test
    void bothRequestsDeleteReview() {
        Review review = reviews.save(review(ivan, anna, ReviewRole.CUSTOMER, 3));
        service.requestMutualReviewDeletion(ivan, review.id());

        boolean deleted = service.requestMutualReviewDeletion(anna, review.id());

        assertTrue(deleted);
        assertTrue(reviews.findById(review.id()).isEmpty());
    }

    @Test
    void strangerCannotRequestDeletion() {
        Review review = reviews.save(review(ivan, anna, ReviewRole.CUSTOMER, 3));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.requestMutualReviewDeletion(UUID.randomUUID(), review.id()));

        assertEquals("Нет прав на запрос удаления этого отзыва", error.getMessage());
    }

    @Test
    void deletionOfUnknownReviewFails() {
        assertThrows(IllegalArgumentException.class,
                () -> service.requestMutualReviewDeletion(ivan, UUID.randomUUID()));
    }

    @Test
    void reviewsAboutUserAreFound() {
        Review about = reviews.save(review(ivan, anna, ReviewRole.CUSTOMER, 3));
        reviews.save(review(anna, ivan, ReviewRole.PERFORMER, 5));

        assertEquals(List.of(about), service.findReviewsAbout(anna));
    }

    @Test
    void reviewsByAuthorAreFound() {
        Review written = reviews.save(review(ivan, anna, ReviewRole.CUSTOMER, 3));
        reviews.save(review(anna, ivan, ReviewRole.PERFORMER, 5));

        assertEquals(List.of(written), service.findReviewsByAuthor(ivan));
    }

    private AccountProfile profile(UUID userId) {
        return profiles.findByUserId(userId).orElseThrow();
    }

    private void makeRole(UUID userId, UserRole role) {
        profiles.save(AccountProfile.createDefault(userId).withRoles(Set.of(role)));
    }

    private ModerationStanding restricted(RestrictionType restriction) {
        return new ModerationStanding(AccountStatus.RESTRICTED, "Спам", Set.of(restriction));
    }

    private Review review(UUID author, UUID target, ReviewRole role, int rating) {
        return new Review(UUID.randomUUID(), author, target, UUID.randomUUID(), role, rating, "Комментарий",
                null, false, false);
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
