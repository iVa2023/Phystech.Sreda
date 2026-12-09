package phystechsreda.repository.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.notifications.Notification;
import phystechsreda.repository.common.Database;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcNotificationRepositoryTest {
    @Test
    void notificationsAreStoredCountedAndRead() {
        DataSource source = TestDatabase.source();
        User user = TestDatabase.insert(source, TestUsers.user(1));
        User other = TestDatabase.insert(source, TestUsers.user(2));
        JdbcNotificationRepository notifications = new JdbcNotificationRepository(source);
        notifications.add(user.id(), "Первое");
        notifications.add(user.id(), "Второе");
        notifications.add(other.id(), "Чужое");

        List<Notification> found = notifications.findByUser(user.id());

        assertEquals(2, found.size());
        assertFalse(found.getFirst().read());
        assertEquals(2, notifications.countUnread(user.id()));
        notifications.markAllRead(user.id());
        assertEquals(0, notifications.countUnread(user.id()));
        assertTrue(notifications.findByUser(user.id()).getFirst().read());
        assertEquals(1, notifications.countUnread(other.id()));
    }

    @Test
    void databaseErrorsBecomeIllegalState() {
        JdbcNotificationRepository broken = new JdbcNotificationRepository(
                Database.dataSource("jdbc:postgresql://localhost:1/none", "none", "none"));
        UUID user = UUID.randomUUID();

        assertThrows(IllegalStateException.class, () -> broken.add(user, "Текст"));
        assertThrows(IllegalStateException.class, () -> broken.findByUser(user));
        assertThrows(IllegalStateException.class, () -> broken.countUnread(user));
        assertThrows(IllegalStateException.class, () -> broken.markAllRead(user));
    }
}
