package phystechsreda.service.account;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.ModerationStanding;
import phystechsreda.model.account.PublicAccountView;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.model.account.UserRole;
import phystechsreda.model.common.SkillTag;

public interface AccountService {
    AccountProfile initializeProfileOnRegistration(
            UUID userId, String fullName, String phystechEmail, String phoneNumber);

    PublicAccountView getAccountView(UUID viewerId, UUID targetUserId);

    AccountProfile updateFullName(UUID userId, String newFullName);

    AccountProfile updatePhystechEmail(UUID userId, String newEmail);

    AccountProfile verifyPhystechEmail(UUID userId);

    AccountProfile updateContactInfo(
            UUID userId, String telegramHandle, String phoneNumber);

    AccountProfile updateDormLocation(
            UUID userId, String buildingOrBlock, String roomNumber);

    AccountProfile updateSkills(
            UUID userId, Set<SkillTag> skills, String skillsDescription);

    AccountProfile updateModerationStanding(
            UUID moderatorId, UUID targetUserId, ModerationStanding newStanding);

    AccountProfile updateUserRoles(
            UUID moderatorId, UUID targetUserId, Set<UserRole> newRoles);

    AccountProfile adjustTrustTokens(UUID userId, int delta);

    void assertCanParticipateInDeal(UUID userId, boolean requiresDormHandover);

    Review leaveReview(
            UUID authorId,
            UUID targetUserId,
            UUID dealId,
            ReviewRole targetRole,
            int rating,
            String comment);

    Review editOwnReview(
            UUID authorId, UUID reviewId, int newRating, String newComment);

    boolean requestMutualReviewDeletion(UUID requesterId, UUID reviewId);

    List<Review> findReviewsAbout(UUID userId);

    List<Review> findReviewsByAuthor(UUID authorId);
}