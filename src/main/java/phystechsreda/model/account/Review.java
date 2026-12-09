package phystechsreda.model.account;

import java.time.Instant;
import java.util.UUID;

public record Review(
        UUID id,
        UUID authorId,
        UUID targetUserId,
        UUID dealId,
        ReviewRole targetRole,
        int rating,
        String comment,
        Instant updatedAt,
        boolean authorRequestedDeletion,
        boolean targetRequestedDeletion) {

    public Review {
        if (id == null
                || authorId == null
                || targetUserId == null
                || dealId == null
                || targetRole == null) {
            throw new IllegalArgumentException("Required identifiers cannot be null");
        }
        if (authorId.equals(targetUserId)) {
            throw new IllegalArgumentException("Users cannot review themselves");
        }
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5");
        }
        comment = (comment == null) ? "" : comment.strip();
        updatedAt = (updatedAt == null) ? Instant.now() : updatedAt;
    }

    public boolean isMutuallyMarkedForDeletion() {
        return authorRequestedDeletion && targetRequestedDeletion;
    }
}