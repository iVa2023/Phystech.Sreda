package phystechsreda.repository.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.support.TestUsers;

class InMemoryEventRegistrationRepositoryTest {
    private final InMemoryEventRegistrationRepository registrations = new InMemoryEventRegistrationRepository();
    private final UUID event = UUID.randomUUID();
    private final UUID otherEvent = UUID.randomUUID();
    private final UUID first = TestUsers.id(1);
    private final UUID second = TestUsers.id(2);

    @Test
    void usersAreKeptInSignUpOrder() {
        registrations.add(event, second);
        registrations.add(event, first);
        registrations.add(otherEvent, first);
        assertEquals(List.of(second, first), registrations.findUsers(event));
    }

    @Test
    void secondRegistrationIsRejected() {
        assertTrue(registrations.add(event, first));
        assertFalse(registrations.add(event, first));
        assertEquals(1, registrations.findUsers(event).size());
    }

    @Test
    void removedUserLeavesList() {
        registrations.add(event, first);
        registrations.add(event, second);
        assertTrue(registrations.remove(event, first));
        assertEquals(List.of(second), registrations.findUsers(event));
    }

    @Test
    void removingMissingRegistrationReturnsFalse() {
        assertFalse(registrations.remove(event, first));
    }

    @Test
    void eventsOfUserAreFound() {
        registrations.add(event, first);
        registrations.add(otherEvent, first);
        registrations.add(otherEvent, second);
        assertEquals(List.of(event, otherEvent), registrations.findEvents(first));
        assertEquals(List.of(otherEvent), registrations.findEvents(second));
    }
}
