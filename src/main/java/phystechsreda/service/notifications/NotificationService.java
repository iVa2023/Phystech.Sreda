package phystechsreda.service.notifications;

import java.util.List;
import java.util.UUID;
import phystechsreda.model.notifications.Notification;

public interface NotificationService {
    void notify(UUID userId, String text);

    List<Notification> findAll(UUID userId);

    int countUnread(UUID userId);

    void markAllRead(UUID userId);
}
