package phystechsreda.model.moderation;

import java.util.UUID;

public record ModeratedListing(ListingKind kind, UUID id, String title, String description,
                               UUID authorId, String hiddenReason) {
}
