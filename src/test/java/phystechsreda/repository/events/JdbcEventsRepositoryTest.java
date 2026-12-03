package phystechsreda.repository.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcEventsRepositoryTest {
    private final User organizer = TestUsers.user(1);
    private final User other = TestUsers.user(2);
    private final OffsetDateTime start = OffsetDateTime.now().plusDays(5).truncatedTo(ChronoUnit.MINUTES);
    private JdbcEventsRepository repository;

    @BeforeEach
    void prepareDatabase() {
        DataSource source = TestDatabase.source();
        TestDatabase.insert(source, organizer);
        TestDatabase.insert(source, other);
        repository = new JdbcEventsRepository(source);
    }

    private EventListing.Details details(String title) {
        return new EventListing.Details(title, "Приходите играть", "Игры и кино", "Клуб общежития 6",
                start, start.plusHours(2), new BigDecimal("200.00"));
    }

    @Test
    void createdEventIsDraft() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        assertEquals(ListingStatus.DRAFT, event.status());
        assertEquals(organizer.id(), event.organizerId());
        assertNull(event.hiddenReason());
    }

    @Test
    void createdEventKeepsDetails() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        EventListing.Details details = repository.findById(event.id()).orElseThrow().details();
        assertEquals("Клуб общежития 6", details.location());
        assertEquals(new BigDecimal("200.00"), details.price());
        assertTrue(start.isEqual(details.startsAt()));
        assertTrue(start.plusHours(2).isEqual(details.endsAt()));
    }

    @Test
    void draftIsNotVisible() {
        repository.create(organizer.id(), details("Вечер настольных игр"));
        assertTrue(repository.findVisible(10, 0).isEmpty());
    }

    @Test
    void publishedEventIsVisible() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        assertTrue(repository.publish(event.id(), organizer.id()));
        assertEquals(1, repository.findVisible(10, 0).size());
    }

    @Test
    void eventCannotBePublishedTwice() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        repository.publish(event.id(), organizer.id());
        assertFalse(repository.publish(event.id(), organizer.id()));
    }

    @Test
    void otherUserCannotPublishEvent() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        assertFalse(repository.publish(event.id(), other.id()));
    }

    @Test
    void archivedEventIsNotVisible() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        repository.publish(event.id(), organizer.id());
        assertTrue(repository.withdraw(event.id(), organizer.id()));
        assertTrue(repository.findVisible(10, 0).isEmpty());
        assertEquals(ListingStatus.ARCHIVED, repository.findById(event.id()).orElseThrow().status());
    }

    @Test
    void archivedEventCannotBeUpdated() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        repository.withdraw(event.id(), organizer.id());
        assertTrue(repository.update(event.id(), organizer.id(), details("Кино")).isEmpty());
    }

    @Test
    void organizerCanUpdateDraft() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        EventListing updated = repository.update(event.id(), organizer.id(), details("Кино")).orElseThrow();
        assertEquals("Кино", updated.details().title());
        assertEquals(ListingStatus.DRAFT, updated.status());
    }

    @Test
    void hiddenEventIsNotVisible() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        repository.publish(event.id(), organizer.id());
        repository.hide(event.id(), "Спам");
        assertTrue(repository.findVisible(10, 0).isEmpty());
        assertEquals("Спам", repository.findHidden().getFirst().hiddenReason());
    }

    @Test
    void restoredEventIsVisibleAgain() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        repository.publish(event.id(), organizer.id());
        repository.hide(event.id(), "Спам");
        repository.restore(event.id());
        assertEquals(1, repository.findVisible(10, 0).size());
    }
}
