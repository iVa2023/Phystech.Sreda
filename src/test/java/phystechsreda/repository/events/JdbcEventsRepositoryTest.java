package phystechsreda.repository.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.repository.common.Database;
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

    private EventListing.Details withCapacity(String title, int capacity) {
        return new EventListing.Details(title, "Приходите играть", "Игры и кино", "Клуб общежития 6",
                start, null, null, capacity);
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

    @Test
    void eventWithoutCapacityHasNoLimit() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        assertNull(repository.findById(event.id()).orElseThrow().details().capacity());
    }

    @Test
    void capacityIsSavedAndUpdated() {
        EventListing event = repository.create(organizer.id(), withCapacity("Квиз", 20));
        assertEquals(20, event.details().capacity());
        repository.update(event.id(), organizer.id(), withCapacity("Квиз", 5));
        assertEquals(5, repository.findById(event.id()).orElseThrow().details().capacity());
    }

    @Test
    void cancelledEventIsArchivedWithReason() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        repository.publish(event.id(), organizer.id());
        assertTrue(repository.cancel(event.id(), organizer.id(), "Заболел ведущий"));
        EventListing cancelled = repository.findById(event.id()).orElseThrow();
        assertEquals(ListingStatus.ARCHIVED, cancelled.status());
        assertEquals("Заболел ведущий", cancelled.cancelReason());
        assertTrue(repository.findVisible(10, 0).isEmpty());
    }

    @Test
    void onlyPublishedEventCanBeCancelled() {
        EventListing event = repository.create(organizer.id(), details("Вечер настольных игр"));
        assertFalse(repository.cancel(event.id(), organizer.id(), "Заболел ведущий"));
        repository.publish(event.id(), organizer.id());
        assertFalse(repository.cancel(event.id(), other.id(), "Заболел ведущий"));
        assertNull(repository.findById(event.id()).orElseThrow().cancelReason());
    }

    @Test
    void cancelFailsWhenDatabaseIsDown() {
        DataSource closed = Database.dataSource("jdbc:postgresql://localhost:1/sreda_test", "sreda", "sreda");
        JdbcEventsRepository closedRepository = new JdbcEventsRepository(closed);
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> closedRepository.cancel(UUID.randomUUID(), organizer.id(), "Заболел ведущий"));
        assertEquals("Не удалось отменить событие.", error.getMessage());
    }
}
