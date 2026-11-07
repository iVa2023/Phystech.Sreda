package phystechsreda.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record GoodListing(UUID id, UUID sellerId, Details details,
                          ListingStatus status, OffsetDateTime createdAt) {
    public record Details(String title, String description, String category,
                          String condition, BigDecimal price) {
    }
}
