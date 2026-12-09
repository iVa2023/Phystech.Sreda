package phystechsreda.model.events;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import phystechsreda.model.common.ListingStatus;

public record EventListing(UUID id, UUID organizerId, Details details, ListingStatus status,
                           OffsetDateTime createdAt, String hiddenReason, String cancelReason) {
    public record Details(String title, String description, String category, String location,
                          OffsetDateTime startsAt, OffsetDateTime endsAt, BigDecimal price, Integer capacity) {
        public Details(String title, String description, String category, String location,
                       OffsetDateTime startsAt, OffsetDateTime endsAt, BigDecimal price) {
            this(title, description, category, location, startsAt, endsAt, price, null);
        }
    }
}
