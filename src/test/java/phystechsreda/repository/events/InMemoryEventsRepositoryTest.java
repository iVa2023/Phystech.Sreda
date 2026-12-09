package phystechsreda.repository.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.support.TestUsers;

class InMemoryEventsRepositoryTest {
    private final InMemoryEventsRepository repository = new InMemoryEventsRepository();
    private final UUID organizer = TestUsers.id(1);
    private final UUID other = TestUsers.id(2);

    private EventListing.Details details(String title) {
        OffsetDateTime start = OffsetDateTime.now().plusDays(5);
        return new EventListing.Details(title, "Приходите играть", "Игры и кино", "Клуб общежития 6",
                start, start.plusHours(2), null);
    }

    @Test
    void createdEventIsDraft() {
        EventListing event = repository.create(organizer, details("Вечер настольных игр"));
        assertEquals(ListingStatus.DRAFT, event.status());
        assertEquals(organizer, event.organizerId());
    }

    @Test
    void draftIsNotVisible() {
        repository.create(organizer, details("Вечер настольных игр"));
        assertTrue(repository.findVisible(10, 0).isEmpty());
    }

    @Test
    void publishedEventIsVisible() {
        EventListing event = repository.create(organizer, details("Вечер настольных игр"));
        assertTrue(repository.publish(event.id(), organizer));
        assertEquals(ListingStatus.PUBLISHED, repository.findVisible(10, 0).getFirst().status());
    }

    @Test
    void publishedEventCannotBePublishedAgain() {
        EventListing event = repository.create(organizer, details("Вечер настольных игр"));
        repository.publish(event.id(), organizer);
        assertFalse(repository.publish(event.id(), organizer));
    }

    @Test
    void otherUserCannotPublishEvent() {
        EventListing event = repository.create(organizer, details("Вечер настольных игр"));
        assertFalse(repository.publish(event.id(), other));
    }

    @Test
    void withdrawnEventIsArchived() {
        EventListing event = repository.create(organizer, details("Вечер настольных игр"));
        assertTrue(repository.withdraw(event.id(), organizer));
        assertEquals(ListingStatus.ARCHIVED, repository.findById(event.id()).orElseThrow().status());
    }

    @Test
    void archivedEventCannotBeUpdated() {
        EventListing event = repository.create(organizer, details("Вечер настольных игр"));
        repository.withdraw(event.id(), organizer);
        assertTrue(repository.update(event.id(), organizer, details("Кино")).isEmpty());
    }

    @Test
    void publishedEventCanBeUpdated() {
        EventListing event = repository.create(organizer, details("Вечер настольных игр"));
        repository.publish(event.id(), organizer);
        EventListing updated = repository.update(event.id(), organizer, details("Кино")).orElseThrow();
        assertEquals("Кино", updated.details().title());
        assertEquals(ListingStatus.PUBLISHED, updated.status());
    }

    @Test
    void hiddenEventIsNotVisible() {
        EventListing event = repository.create(organizer, details("Вечер настольных игр"));
        repository.publish(event.id(), organizer);
        repository.hide(event.id(), "Спам");
        assertTrue(repository.findVisible(10, 0).isEmpty());
        assertEquals("Спам", repository.findHidden().getFirst().hiddenReason());
    }

    @Test
    void restoredEventIsVisibleAgain() {
        EventListing event = repository.create(organizer, details("Вечер настольных игр"));
        repository.publish(event.id(), organizer);
        repository.hide(event.id(), "Спам");
        repository.restore(event.id());
        assertEquals(1, repository.findVisible(10, 0).size());
    }

    @Test
    void cancelledEventIsArchivedWithReason() {
        EventListing event = repository.create(organizer, details("Вечер настольных игр"));
        repository.publish(event.id(), organizer);
        assertTrue(repository.cancel(event.id(), organizer, "Заболел ведущий"));
        EventListing cancelled = repository.findById(event.id()).orElseThrow();
        assertEquals(ListingStatus.ARCHIVED, cancelled.status());
        assertEquals("Заболел ведущий", cancelled.cancelReason());
        assertTrue(repository.findVisible(10, 0).isEmpty());
    }

    @Test
    void onlyPublishedEventCanBeCancelled() {
        EventListing event = repository.create(organizer, details("Вечер настольных игр"));
        assertFalse(repository.cancel(event.id(), organizer, "Заболел ведущий"));
        repository.publish(event.id(), organizer);
        assertFalse(repository.cancel(event.id(), other, "Заболел ведущий"));
        assertNull(repository.findById(event.id()).orElseThrow().cancelReason());
    }
}
