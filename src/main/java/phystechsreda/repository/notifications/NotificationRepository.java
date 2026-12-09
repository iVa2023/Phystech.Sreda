package phystechsreda.repository.notifications;

import java.util.List;
import java.util.UUID;
import phystechsreda.model.notifications.Notification;

public interface NotificationRepository {
    void add(UUID userId, String text);

    List<Notification> findByUser(UUID userId);

    int countUnread(UUID userId);

    void markAllRead(UUID userId);
}
