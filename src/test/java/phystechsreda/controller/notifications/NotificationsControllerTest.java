package phystechsreda.controller.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.service.notifications.NotificationService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestUsers;

class NotificationsControllerTest extends ConsoleTest {
    private final NotificationService notifications =
            new DefaultNotificationService(new InMemoryNotificationRepository());
    private final User user = TestUsers.user(1);

    @Test
    void titleHasNoFlagWithoutNewNotifications() {
        NotificationsController controller = new NotificationsController(notifications, screen());

        assertEquals("Уведомления", controller.menuTitle(user));
    }

    @Test
    void titleShowsRedFlagAndCount() {
        notifications.notify(user.id(), "Первое");
        notifications.notify(user.id(), "Второе");

        String title = new NotificationsController(notifications, screen()).menuTitle(user);

        assertEquals("Уведомления  \u001B[1;31m(!) новых: 2\u001B[0m", title);
    }

    @Test
    void openShowsNewestFirstAndMarksAllRead() {
        notifications.notify(user.id(), "Первое");
        notifications.notify(user.id(), "Второе");

        new NotificationsController(notifications, screen("")).open(user);

        assertTrue(output().indexOf("Второе") < output().indexOf("Первое"));
        assertTrue(output().contains("\u001B[1;31m! \u001B[0m"));
        assertEquals(0, notifications.countUnread(user.id()));
    }

    @Test
    void readNotificationsHaveNoMark() {
        notifications.notify(user.id(), "Старое");
        notifications.markAllRead(user.id());

        new NotificationsController(notifications, screen("")).open(user);

        assertTrue(output().contains("  Старое"));
        assertTrue(!output().contains("\u001B[1;31m! "));
    }

    @Test
    void emptyListShowsMessage() {
        new NotificationsController(notifications, screen("")).open(user);

        assertTrue(output().contains("Уведомлений пока нет."));
    }

    @Test
    void onlyFiftyNewestAreShown() {
        for (int i = 1; i <= 55; i++) {
            notifications.notify(user.id(), "Номер " + i + ".");
        }

        new NotificationsController(notifications, screen("")).open(user);

        assertTrue(output().contains("Номер 55."));
        assertTrue(output().contains("Номер 6."));
        assertTrue(!output().contains("Номер 5."));
    }

    @Test
    void controllerNeedsServiceAndScreen() {
        assertThrows(NullPointerException.class, () -> new NotificationsController(null, screen()));
        assertThrows(NullPointerException.class, () -> new NotificationsController(notifications, null));
    }
}
