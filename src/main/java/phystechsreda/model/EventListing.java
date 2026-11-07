package phystechsreda.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record EventListing(UUID id, UUID organizerId, Details details,
                           ListingStatus status, OffsetDateTime createdAt) {
    public record Details(String title, String description, String category, String location,
                          OffsetDateTime startsAt, OffsetDateTime endsAt, BigDecimal price) {
    }
}
