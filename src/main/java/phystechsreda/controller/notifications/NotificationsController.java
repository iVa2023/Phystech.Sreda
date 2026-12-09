package phystechsreda.controller.notifications;

import java.time.ZoneId;
import java.util.List;
import phystechsreda.controller.common.Dates;
import phystechsreda.controller.common.Screen;
import phystechsreda.controller.common.Section;
import phystechsreda.model.auth.User;
import phystechsreda.model.notifications.Notification;
import phystechsreda.service.notifications.NotificationService;

public class NotificationsController implements Section {
    private static final String TITLE = "Уведомления";
    private static final String RED = "\u001B[1;31m";
    private static final String RESET = "\u001B[0m";
    private static final int SHOWN = 50;

    private final NotificationService notifications;
    private final Screen screen;

    public NotificationsController(NotificationService notifications, Screen screen) {
        if (notifications == null) throw new NullPointerException("Принят null в качестве сервиса уведомлений!");
        if (screen == null) throw new NullPointerException("Принят null в качестве экрана!");
        this.notifications = notifications;
        this.screen = screen;
    }

    public String menuTitle(User user) {
        int unread = notifications.countUnread(user.id());
        if (unread == 0) return TITLE;
        return TITLE + "  " + RED + "(!) новых: " + unread + RESET;
    }

    @Override
    public void open(User user) {
        List<Notification> all = notifications.findAll(user.id());
        screen.open(TITLE);
        if (all.isEmpty()) {
            screen.line("Уведомлений пока нет.");
        }
        for (int i = 0; i < all.size() && i < SHOWN; i++) {
            Notification notification = all.get(i);
            String mark = notification.read() ? "  " : RED + "! " + RESET;
            String time = Dates.show(notification.createdAt().atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime());
            screen.line(mark + time + "  " + notification.text());
        }
        notifications.markAllRead(user.id());
        screen.pause();
    }
}
