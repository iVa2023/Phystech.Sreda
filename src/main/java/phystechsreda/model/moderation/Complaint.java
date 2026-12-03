package phystechsreda.model.moderation;

import java.time.OffsetDateTime;
import java.util.UUID;

public record Complaint(UUID id, ListingKind kind, UUID listingId, UUID authorId,
                        String reason, OffsetDateTime createdAt) {
}
