package phystechsreda.controller.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.controller.notifications.NotificationsController;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Terms;
import phystechsreda.repository.notifications.JdbcNotificationRepository;
import phystechsreda.service.goods.GoodsService;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.service.notifications.NotificationService;

class GoodsControllerNotificationsTest extends GoodsConsoleTest {
    private static final String NEW_REQUEST = "Вещь «Чайник», покупка: новая заявка, ждёт ответа владельца";

    private UUID buy(UUID item) {
        return market.transact(state -> catalog(state, renter).request(item, Action.BUY, null, null, null));
    }

    @Test
    void goodsMenuHasNoNotificationsOrFavoritesItem() {
        controller().open(owner);

        assertTrue(output().contains("  6  Ищу вещь"));
        assertFalse(output().contains("  7  "));
        assertFalse(output().contains("Уведомления"));
        assertFalse(output().contains("Избранное"));
    }

    @Test
    void newRequestGoesToCommonInbox() {
        buy(addItem(owner, "Чайник", Offer.SALE, Terms.FREE));

        assertEquals(List.of(NEW_REQUEST), inbox(owner));
        assertEquals(List.of(NEW_REQUEST), inbox(renter));
    }

    @Test
    void deliveredMessagesLeaveOutbox() {
        buy(addItem(owner, "Чайник", Offer.SALE, Terms.FREE));

        assertTrue(member(owner).messages.isEmpty());
    }

    @Test
    void acceptedRequestReachesInbox() {
        buy(addItem(owner, "Чайник", Offer.SALE, Terms.FREE));

        controller("5", "1", "1").open(owner);

        assertEquals("Вещь «Чайник», покупка: заявка одобрена", inbox(renter).getFirst());
    }

    @Test
    void oneOperationKeepsOrder() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        market.transact(state -> {
            UUID request = catalog(state, renter).request(item, Action.BUY, null, null, null);
            catalog(state, owner).decide(request, true);
            return null;
        });

        assertEquals(List.of("Вещь «Чайник», покупка: заявка одобрена", NEW_REQUEST), inbox(renter));
    }

    @Test
    void timerReminderReachesInbox() {
        UUID tent = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        Period day = new Period(LocalDate.now(), LocalDate.now());
        UUID request = market.transact(state -> catalog(state, renter).request(tent, Action.RENT, day, null, null));
        act(owner, catalog -> catalog.decide(request, true));

        market.transact(state -> {
            new GoodsService(state, null, false, false, false, Clock.systemDefaultZone()).tick();
            return null;
        });

        assertTrue(inbox(renter).getFirst().endsWith(": сегодня день передачи"));
        assertTrue(inbox(owner).getFirst().endsWith(": сегодня день передачи"));
    }

    @Test
    void commonInboxShowsGoodsNotification() {
        buy(addItem(owner, "Чайник", Offer.SALE, Terms.FREE));
        NotificationService notifications = new DefaultNotificationService(new JdbcNotificationRepository(source));

        new NotificationsController(notifications, screen("")).open(owner);

        assertTrue(output().contains(NEW_REQUEST));
        assertEquals(0, notifications.countUnread(owner.id()));
    }
}
