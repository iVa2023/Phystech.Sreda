package phystechsreda.service.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;

class DefaultNotificationServiceTest {
    private final NotificationService notifications =
            new DefaultNotificationService(new InMemoryNotificationRepository());
    private final UUID user = UUID.randomUUID();

    @Test
    void notificationIsStoredStripped() {
        notifications.notify(user, "  Заявка одобрена  ");

        assertEquals("Заявка одобрена", notifications.findAll(user).getFirst().text());
        assertEquals(1, notifications.countUnread(user));
    }

    @Test
    void notificationNeedsUserAndText() {
        assertThrows(IllegalArgumentException.class, () -> notifications.notify(null, "Текст"));
        assertThrows(IllegalArgumentException.class, () -> notifications.notify(user, null));
        assertThrows(IllegalArgumentException.class, () -> notifications.notify(user, " "));
    }

    @Test
    void markAllReadClearsCounter() {
        notifications.notify(user, "Первое");
        notifications.markAllRead(user);

        assertEquals(0, notifications.countUnread(user));
        assertEquals(1, notifications.findAll(user).size());
    }

    @Test
    void serviceNeedsRepository() {
        assertThrows(IllegalArgumentException.class, () -> new DefaultNotificationService(null));
    }
}
