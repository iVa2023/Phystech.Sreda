package phystechsreda.model.events;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import phystechsreda.model.common.ListingStatus;

public record EventListing(UUID id, UUID organizerId, Details details,
                           ListingStatus status, OffsetDateTime createdAt, String hiddenReason) {
    public record Details(String title, String description, String category, String location,
                          OffsetDateTime startsAt, OffsetDateTime endsAt, BigDecimal price) {
    }
}
