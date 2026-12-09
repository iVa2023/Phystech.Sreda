package phystechsreda.model.goods;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import phystechsreda.model.common.ListingStatus;

public record GoodListing(UUID id, UUID sellerId, Details details,
                          ListingStatus status, OffsetDateTime createdAt) {
    public record Details(String title, String description, String category,
                          String condition, BigDecimal price) {
    }
}
