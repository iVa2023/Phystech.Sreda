package phystechsreda.service.notifications;

import java.util.List;
import java.util.UUID;
import phystechsreda.model.notifications.Notification;
import phystechsreda.repository.notifications.NotificationRepository;

public class DefaultNotificationService implements NotificationService {
    private final NotificationRepository notifications;

    public DefaultNotificationService(NotificationRepository notifications) {
        if (notifications == null) {
            throw new IllegalArgumentException("Dependencies cannot be null");
        }
        this.notifications = notifications;
    }

    @Override
    public void notify(UUID userId, String text) {
        if (userId == null || text == null || text.isBlank()) {
            throw new IllegalArgumentException("Уведомлению нужны получатель и текст.");
        }
        notifications.add(userId, text.strip());
    }

    @Override
    public List<Notification> findAll(UUID userId) {
        return notifications.findByUser(userId);
    }

    @Override
    public int countUnread(UUID userId) {
        return notifications.countUnread(userId);
    }

    @Override
    public void markAllRead(UUID userId) {
        notifications.markAllRead(userId);
    }
}
