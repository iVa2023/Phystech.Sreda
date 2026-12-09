package phystechsreda.repository.notifications;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import phystechsreda.model.notifications.Notification;

public class InMemoryNotificationRepository implements NotificationRepository {
    private final List<Notification> notifications = new ArrayList<>();

    @Override
    public synchronized void add(UUID userId, String text) {
        notifications.add(new Notification(UUID.randomUUID(), userId, text, OffsetDateTime.now(), false));
    }

    @Override
    public synchronized List<Notification> findByUser(UUID userId) {
        List<Notification> found = new ArrayList<>();
        for (Notification notification : notifications) {
            if (notification.userId().equals(userId)) {
                found.add(0, notification);
            }
        }
        return found;
    }

    @Override
    public synchronized int countUnread(UUID userId) {
        int count = 0;
        for (Notification notification : notifications) {
            if (notification.userId().equals(userId) && !notification.read()) {
                count++;
            }
        }
        return count;
    }

    @Override
    public synchronized void markAllRead(UUID userId) {
        for (int i = 0; i < notifications.size(); i++) {
            Notification old = notifications.get(i);
            if (old.userId().equals(userId) && !old.read()) {
                notifications.set(i, new Notification(old.id(), old.userId(), old.text(), old.createdAt(), true));
            }
        }
    }
}
