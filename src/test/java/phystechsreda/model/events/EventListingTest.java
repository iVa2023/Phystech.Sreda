package phystechsreda.model.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.common.ListingStatus;

class EventListingTest {
    private final OffsetDateTime start = OffsetDateTime.now().plusDays(5);

    @Test
    void eventKeepsDetailsAndStatus() {
        EventListing.Details details = new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб общежития 6", start, start.plusHours(2), BigDecimal.TEN);
        EventListing event = new EventListing(UUID.randomUUID(), UUID.randomUUID(), details,
                ListingStatus.DRAFT, OffsetDateTime.now(), null, null);
        assertEquals("Кино", event.details().title());
        assertEquals(ListingStatus.DRAFT, event.status());
        assertNull(event.cancelReason());
    }

    @Test
    void cancelledEventKeepsReason() {
        EventListing.Details details = new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб общежития 6", start, null, null);
        EventListing event = new EventListing(UUID.randomUUID(), UUID.randomUUID(), details,
                ListingStatus.ARCHIVED, OffsetDateTime.now(), null, "Заболел ведущий");
        assertEquals("Заболел ведущий", event.cancelReason());
    }

    @Test
    void detailsWithSameDataAreEqual() {
        EventListing.Details first = new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб общежития 6", start, null, null);
        EventListing.Details second = new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб общежития 6", start, null, null);
        assertEquals(first, second);
    }

    @Test
    void shortDetailsHaveNoCapacity() {
        EventListing.Details details = new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб общежития 6", start, null, null);
        assertNull(details.capacity());
    }

    @Test
    void detailsKeepCapacity() {
        EventListing.Details details = new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб общежития 6", start, null, null, 20);
        assertEquals(20, details.capacity());
    }
}
