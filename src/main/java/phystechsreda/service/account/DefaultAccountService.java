package phystechsreda.service.account;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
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
import phystechsreda.repository.account.AccountRepository;
import phystechsreda.repository.account.DealConfirmationChecker;
import phystechsreda.repository.account.ReviewRepository;

public class DefaultAccountService implements AccountService {
    private final AccountRepository accountRepository;
    private final ReviewRepository reviewRepository;
    private final DealConfirmationChecker dealChecker;

    public DefaultAccountService(
            AccountRepository accountRepository,
            ReviewRepository reviewRepository,
            DealConfirmationChecker dealChecker) {
        if (accountRepository == null
                || reviewRepository == null
                || dealChecker == null) {
            throw new IllegalArgumentException("Dependencies cannot be null");
        }
        this.accountRepository = accountRepository;
        this.reviewRepository = reviewRepository;
        this.dealChecker = dealChecker;
    }

    @Override
    public AccountProfile initializeProfileOnRegistration(
            UUID userId, String fullName, String phystechEmail, String phoneNumber) {
        AccountProfile profile =
                AccountProfile.createFromRegistration(
                        userId, fullName, phystechEmail, phoneNumber);
        accountRepository.save(profile);
        return profile;
    }

    @Override
    public PublicAccountView getAccountView(UUID viewerId, UUID targetUserId) {
        AccountProfile profile = getOrCreateProfile(targetUserId);
        boolean canSeeContacts =
                viewerId != null
                        && (viewerId.equals(targetUserId)
                        || dealChecker.hasConfirmedDealBetween(viewerId, targetUserId));

        Optional<ContactInfo> contacts =
                canSeeContacts ? Optional.of(profile.contactInfo()) : Optional.empty();

        List<Review> allReviews = reviewRepository.findByTargetUserId(targetUserId);
        String compositeRating = PublicAccountView.formatAverage(allReviews);

        Map<ReviewRole, List<Review>> grouped =
                allReviews.stream().collect(Collectors.groupingBy(Review::targetRole));

        Map<ReviewRole, String> roleRatings = new EnumMap<>(ReviewRole.class);
        for (ReviewRole role : ReviewRole.values()) {
            List<Review> roleReviews = grouped.getOrDefault(role, List.of());
            roleRatings.put(role, PublicAccountView.formatAverage(roleReviews));
        }

        return new PublicAccountView(
                profile, contacts, compositeRating, roleRatings, grouped);
    }

    @Override
    public AccountProfile updateFullName(UUID userId, String newFullName) {
        AccountProfile current = getOrCreateProfile(userId);
        AccountProfile updated = current.withFullName(newFullName);
        accountRepository.save(updated);
        return updated;
    }

    @Override
    public AccountProfile updatePhystechEmail(UUID userId, String newEmail) {
        AccountProfile current = getOrCreateProfile(userId);
        boolean keepVerified =
                current.emailVerified()
                        && !current.phystechEmail().isEmpty()
                        && newEmail != null
                        && current.phystechEmail().equalsIgnoreCase(newEmail.strip());
        AccountProfile updated = current.withPhystechEmail(newEmail, keepVerified);
        accountRepository.save(updated);
        return updated;
    }

    @Override
    public AccountProfile verifyPhystechEmail(UUID userId) {
        AccountProfile current = getOrCreateProfile(userId);
        if (current.phystechEmail().isEmpty()) {
            throw new IllegalStateException(
                    "Сначала укажите почту в домене @phystech.edu");
        }
        AccountProfile updated =
                current.withPhystechEmail(current.phystechEmail(), true);
        accountRepository.save(updated);
        return updated;
    }

    @Override
    public AccountProfile updateContactInfo(
            UUID userId, String telegramHandle, String phoneNumber) {
        AccountProfile current = getOrCreateProfile(userId);
        AccountProfile updated =
                current.withContactInfo(new ContactInfo(telegramHandle, phoneNumber));
        accountRepository.save(updated);
        return updated;
    }

    @Override
    public AccountProfile updateDormLocation(
            UUID userId, String buildingOrBlock, String roomNumber) {
        AccountProfile current = getOrCreateProfile(userId);
        AccountProfile updated =
                current.withLocation(new DormLocation(buildingOrBlock, roomNumber));
        accountRepository.save(updated);
        return updated;
    }

    @Override
    public AccountProfile updateSkills(
            UUID userId, Set<SkillTag> skills, String skillsDescription) {
        AccountProfile current = getOrCreateProfile(userId);
        AccountProfile updated = current.withSkills(skills, skillsDescription);
        accountRepository.save(updated);
        return updated;
    }

    @Override
    public AccountProfile updateModerationStanding(
            UUID moderatorId, UUID targetUserId, ModerationStanding newStanding) {
        AccountProfile moderator = getOrCreateProfile(moderatorId);
        if (!moderator.roles().contains(UserRole.MODERATOR)) {
            throw new IllegalStateException(
                    "Только модератор платформы может менять статус аккаунта");
        }
        AccountProfile target = getOrCreateProfile(targetUserId);
        AccountProfile updated = target.withStanding(newStanding);
        accountRepository.save(updated);
        return updated;
    }

    @Override
    public AccountProfile updateUserRoles(
            UUID moderatorId, UUID targetUserId, Set<UserRole> newRoles) {
        AccountProfile moderator = getOrCreateProfile(moderatorId);
        if (!moderator.roles().contains(UserRole.MODERATOR)
                && !moderator.roles().contains(UserRole.DORM_ADMIN)) {
            throw new IllegalStateException("Недостаточно прав для изменения ролей");
        }
        AccountProfile target = getOrCreateProfile(targetUserId);
        if (!moderator.roles().contains(UserRole.MODERATOR)
                && (target.roles().contains(UserRole.MODERATOR)
                    || target.roles().contains(UserRole.DORM_ADMIN)
                    || (newRoles != null && (newRoles.contains(UserRole.MODERATOR)
                        || newRoles.contains(UserRole.DORM_ADMIN))))) {
            throw new IllegalStateException("Только модератор может менять административные роли");
        }
        AccountProfile updated = target.withRoles(newRoles);
        accountRepository.save(updated);
        return updated;
    }

    @Override
    public AccountProfile adjustTrustTokens(UUID userId, int delta) {
        AccountProfile current = getOrCreateProfile(userId);
        int updatedBalance = (int) Math.clamp((long) current.trustTokens() + delta, 0, Integer.MAX_VALUE);
        AccountProfile updated = current.withTrustTokens(updatedBalance);
        accountRepository.save(updated);
        return updated;
    }

    @Override
    public void assertCanParticipateInDeal(
            UUID userId, boolean requiresDormHandover) {
        AccountProfile profile = getOrCreateProfile(userId);
        if (!profile.standing().canApply()) {
            throw new IllegalStateException(
                    "Аккаунт ограничен: " + profile.standing().reason());
        }
        if (!profile.contactInfo().isCompleteForDeals()) {
            throw new IllegalStateException(
                    "Укажите Telegram или телефон для участия в сделках");
        }
        if (requiresDormHandover && !profile.location().isSpecified()) {
            throw new IllegalStateException(
                    "Укажите корпус/общежитие и комнату для передачи вещей или участия");
        }
    }

    @Override
    public synchronized Review leaveReview(
            UUID authorId,
            UUID targetUserId,
            UUID dealId,
            ReviewRole targetRole,
            int rating,
            String comment) {
        AccountProfile authorProfile = getOrCreateProfile(authorId);
        if (authorProfile.standing().status() == AccountStatus.BLOCKED
                || authorProfile
                .standing()
                .activeRestrictions()
                .contains(RestrictionType.CANNOT_LEAVE_REVIEWS)) {
            throw new IllegalStateException("Вам запрещено оставлять отзывы");
        }
        if (!dealChecker.hasConfirmedDeal(dealId, authorId, targetUserId)) {
            throw new IllegalStateException("Отзыв доступен только участникам завершённого задания");
        }
        boolean alreadyReviewed = reviewRepository.findByTargetUserId(targetUserId).stream()
                .anyMatch(review -> review.authorId().equals(authorId) && review.dealId().equals(dealId));
        if (alreadyReviewed) {
            throw new IllegalStateException("Отзыв по этому заданию уже существует");
        }
        Review review =
                new Review(
                        UUID.randomUUID(),
                        authorId,
                        targetUserId,
                        dealId,
                        targetRole,
                        rating,
                        comment,
                        Instant.now(),
                        false,
                        false);
        reviewRepository.save(review);
        return review;
    }

    @Override
    public Review editOwnReview(
            UUID authorId, UUID reviewId, int newRating, String newComment) {
        Review existing =
                reviewRepository
                        .findById(reviewId)
                        .orElseThrow(() -> new IllegalArgumentException("Отзыв не найден"));
        if (!existing.authorId().equals(authorId)) {
            throw new IllegalStateException(
                    "Можно редактировать только собственные отзывы");
        }
        Review updated =
                new Review(
                        existing.id(),
                        existing.authorId(),
                        existing.targetUserId(),
                        existing.dealId(),
                        existing.targetRole(),
                        newRating,
                        newComment,
                        Instant.now(),
                        existing.authorRequestedDeletion(),
                        existing.targetRequestedDeletion());
        reviewRepository.save(updated);
        return updated;
    }

    @Override
    public boolean requestMutualReviewDeletion(UUID requesterId, UUID reviewId) {
        Review existing =
                reviewRepository
                        .findById(reviewId)
                        .orElseThrow(() -> new IllegalArgumentException("Отзыв не найден"));

        boolean byAuthor = existing.authorRequestedDeletion();
        boolean byTarget = existing.targetRequestedDeletion();

        if (requesterId.equals(existing.authorId())) {
            byAuthor = true;
        } else if (requesterId.equals(existing.targetUserId())) {
            byTarget = true;
        } else {
            throw new IllegalStateException("Нет прав на запрос удаления этого отзыва");
        }

        Review updated =
                new Review(
                        existing.id(),
                        existing.authorId(),
                        existing.targetUserId(),
                        existing.dealId(),
                        existing.targetRole(),
                        existing.rating(),
                        existing.comment(),
                        existing.updatedAt(),
                        byAuthor,
                        byTarget);

        if (updated.isMutuallyMarkedForDeletion()) {
            reviewRepository.deleteById(reviewId);
            return true;
        } else {
            reviewRepository.save(updated);
            return false;
        }
    }

    @Override
    public List<Review> findReviewsAbout(UUID userId) {
        return reviewRepository.findByTargetUserId(userId);
    }

    @Override
    public List<Review> findReviewsByAuthor(UUID authorId) {
        return reviewRepository.findByAuthorId(authorId);
    }

    private AccountProfile getOrCreateProfile(UUID userId) {
        return accountRepository
                .findByUserId(userId)
                .orElseGet(
                        () -> {
                            AccountProfile created = AccountProfile.createDefault(userId);
                            accountRepository.save(created);
                            return created;
                        });
    }
}
