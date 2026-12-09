package phystechsreda.model.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.common.ListingStatus;

class GoodListingTest {

    @Test
    void listingKeepsItsValues() {
        UUID id = UUID.randomUUID();
        UUID seller = UUID.randomUUID();
        OffsetDateTime created = OffsetDateTime.now();
        GoodListing.Details details = new GoodListing.Details("Чайник", "Электрический", "Техника", "Новая",
                BigDecimal.TEN);

        GoodListing listing = new GoodListing(id, seller, details, ListingStatus.DRAFT, created);

        assertEquals(id, listing.id());
        assertEquals(seller, listing.sellerId());
        assertEquals("Чайник", listing.details().title());
        assertEquals("Электрический", listing.details().description());
        assertEquals("Техника", listing.details().category());
        assertEquals("Новая", listing.details().condition());
        assertEquals(BigDecimal.TEN, listing.details().price());
        assertEquals(ListingStatus.DRAFT, listing.status());
        assertEquals(created, listing.createdAt());
    }

    @Test
    void listingsWithSameValuesAreEqual() {
        UUID id = UUID.randomUUID();
        OffsetDateTime created = OffsetDateTime.now();
        GoodListing.Details details = new GoodListing.Details("Чайник", "Электрический", "Техника", "Новая", null);

        assertEquals(new GoodListing(id, id, details, ListingStatus.PUBLISHED, created),
                new GoodListing(id, id, details, ListingStatus.PUBLISHED, created));
    }
}
