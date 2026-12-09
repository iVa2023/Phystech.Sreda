package phystechsreda.repository.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.events.EventListing;
import phystechsreda.repository.common.Database;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcEventRegistrationRepositoryTest {
    private final User organizer = TestUsers.user(1);
    private final User first = TestUsers.user(2);
    private final User second = TestUsers.user(3);
    private DataSource source;
    private JdbcEventRegistrationRepository registrations;
    private UUID event;
    private UUID otherEvent;

    @BeforeEach
    void prepareDatabase() {
        source = TestDatabase.source();
        TestDatabase.insert(source, organizer);
        TestDatabase.insert(source, first);
        TestDatabase.insert(source, second);
        JdbcEventsRepository events = new JdbcEventsRepository(source);
        event = events.create(organizer.id(), details("Квиз")).id();
        otherEvent = events.create(organizer.id(), details("Кино")).id();
        registrations = new JdbcEventRegistrationRepository(source);
    }

    private EventListing.Details details(String title) {
        OffsetDateTime start = OffsetDateTime.now().plusDays(5);
        return new EventListing.Details(title, "Приходите играть", "Игры и кино", "Клуб общежития 6",
                start, null, null, 10);
    }

    @Test
    void usersAreKeptInSignUpOrder() {
        registrations.add(event, second.id());
        registrations.add(event, first.id());
        registrations.add(otherEvent, first.id());
        assertEquals(List.of(second.id(), first.id()), registrations.findUsers(event));
    }

    @Test
    void secondRegistrationIsRejected() {
        assertTrue(registrations.add(event, first.id()));
        assertFalse(registrations.add(event, first.id()));
        assertEquals(1, registrations.findUsers(event).size());
    }

    @Test
    void removedUserLeavesList() {
        registrations.add(event, first.id());
        registrations.add(event, second.id());
        assertTrue(registrations.remove(event, first.id()));
        assertFalse(registrations.remove(event, first.id()));
        assertEquals(List.of(second.id()), registrations.findUsers(event));
    }

    @Test
    void eventsOfUserAreFound() {
        registrations.add(event, first.id());
        registrations.add(otherEvent, first.id());
        assertEquals(List.of(event, otherEvent), registrations.findEvents(first.id()));
        assertTrue(registrations.findEvents(second.id()).isEmpty());
    }

    @Test
    void deletedEventTakesRegistrationsAway() throws SQLException {
        registrations.add(event, first.id());
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM events WHERE id = ?")) {
            statement.setObject(1, event);
            statement.executeUpdate();
        }
        assertTrue(registrations.findEvents(first.id()).isEmpty());
    }

    @Test
    void databaseErrorsBecomeIllegalState() {
        JdbcEventRegistrationRepository broken = new JdbcEventRegistrationRepository(
                Database.dataSource("jdbc:postgresql://localhost:1/none", "none", "none"));
        assertThrows(IllegalStateException.class, () -> broken.add(event, first.id()));
        assertThrows(IllegalStateException.class, () -> broken.findUsers(event));
    }
}
