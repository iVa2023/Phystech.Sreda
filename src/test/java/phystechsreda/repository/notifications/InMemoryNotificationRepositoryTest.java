package phystechsreda.repository.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemoryNotificationRepositoryTest {
    private final InMemoryNotificationRepository notifications = new InMemoryNotificationRepository();

    @Test
    void eachUserSeesOnlyOwnNotifications() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        notifications.add(first, "Первому");
        notifications.add(second, "Второму");

        assertEquals(1, notifications.findByUser(first).size());
        assertEquals("Первому", notifications.findByUser(first).getFirst().text());
        assertEquals(1, notifications.countUnread(second));
    }

    @Test
    void markAllReadTouchesOnlyThatUser() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        notifications.add(first, "Первому");
        notifications.add(second, "Второму");

        notifications.markAllRead(first);

        assertTrue(notifications.findByUser(first).getFirst().read());
        assertEquals(1, notifications.countUnread(second));
    }
}
