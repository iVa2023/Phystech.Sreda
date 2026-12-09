package phystechsreda.model.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.support.TestUsers;

class EventRegistrationsTest {
    private final UUID first = TestUsers.id(1);
    private final UUID second = TestUsers.id(2);
    private final UUID third = TestUsers.id(3);

    @Test
    void withoutCapacityEveryoneIsParticipant() {
        EventRegistrations registrations = new EventRegistrations(null, List.of(first, second, third));
        assertEquals(3, registrations.participants().size());
        assertTrue(registrations.waitingList().isEmpty());
        assertFalse(registrations.full());
    }

    @Test
    void firstPeopleTakePlaces() {
        EventRegistrations registrations = new EventRegistrations(2, List.of(first, second, third));
        assertEquals(List.of(first, second), registrations.participants());
        assertEquals(List.of(third), registrations.waitingList());
        assertTrue(registrations.full());
    }

    @Test
    void eventWithFreePlacesIsNotFull() {
        EventRegistrations registrations = new EventRegistrations(2, List.of(first));
        assertFalse(registrations.full());
        assertTrue(registrations.waitingList().isEmpty());
    }

    @Test
    void eventIsFullWhenPlacesEnd() {
        assertTrue(new EventRegistrations(2, List.of(first, second)).full());
    }

    @Test
    void waitingPlaceCountsFromOne() {
        EventRegistrations registrations = new EventRegistrations(1, List.of(first, second, third));
        assertEquals(0, registrations.waitingPlace(first));
        assertEquals(1, registrations.waitingPlace(second));
        assertEquals(2, registrations.waitingPlace(third));
        assertEquals(0, registrations.waitingPlace(TestUsers.id(9)));
    }
}
