package phystechsreda.service;

import java.util.Set;
import java.util.UUID;
import phystechsreda.model.AccountProfile;
import phystechsreda.model.ModerationStanding;
import phystechsreda.model.PublicAccountView;
import phystechsreda.model.Review;
import phystechsreda.model.ReviewRole;
import phystechsreda.model.SkillTag;
import phystechsreda.model.UserRole;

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
}