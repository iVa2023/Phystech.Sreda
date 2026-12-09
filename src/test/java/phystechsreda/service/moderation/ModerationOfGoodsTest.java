package phystechsreda.service.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.goods.Marketplace.Card;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Terms;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.model.moderation.ModeratedListing;
import phystechsreda.model.notifications.Notification;
import phystechsreda.repository.auth.JdbcUserRepository;
import phystechsreda.repository.events.JdbcEventsRepository;
import phystechsreda.repository.goods.MarketplaceRepository;
import phystechsreda.repository.moderation.JdbcComplaintRepository;
import phystechsreda.repository.notifications.JdbcNotificationRepository;
import phystechsreda.repository.tasks.JdbcTasksRepository;
import phystechsreda.service.goods.GoodsCatalog;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.service.notifications.NotificationService;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class ModerationOfGoodsTest {
    private MarketplaceRepository marketplace;
    private NotificationService notifications;
    private ModerationService moderation;
    private User owner;
    private User reader;
    private User moderator;
    private UUID item;

    @BeforeEach
    void createItem() {
        DataSource source = TestDatabase.source();
        owner = TestDatabase.insert(source, TestUsers.user(1));
        reader = TestDatabase.insert(source, TestUsers.user(2));
        moderator = TestDatabase.insert(source, TestUsers.moderator(3));
        marketplace = new MarketplaceRepository(source);
        notifications = new DefaultNotificationService(new JdbcNotificationRepository(source));
        moderation = new DefaultModerationService(new JdbcComplaintRepository(source), new JdbcUserRepository(source),
                new JdbcTasksRepository(source), new JdbcEventsRepository(source), marketplace, notifications);
        Card card = new Card("Чайник", "Греет быстро", "Техника", "Новая", Offer.SALE, Terms.FREE, null,
                BigDecimal.TEN, "—", "общежитие 6", "—", "412", 0);
        item = marketplace.transact(market -> {
            GoodsCatalog catalog = new GoodsCatalog(market, owner.id(), false, true, true, Clock.systemDefaultZone());
            UUID id = catalog.saveCard(null, card);
            catalog.publish(id);
            return id;
        });
    }

    @Test
    void goodCanBeFoundHiddenAndRestored() {
        moderation.complain(reader.id(), ListingKind.GOOD, item, "Подделка");

        moderation.hide(moderator.id(), ListingKind.GOOD, item, "Запрещённая вещь");
        List<ModeratedListing> hidden = moderation.findHidden(moderator.id());
        moderation.restore(moderator.id(), ListingKind.GOOD, item);

        assertEquals(1, hidden.size());
        assertEquals("Запрещённая вещь", hidden.getFirst().hiddenReason());
        assertEquals("Чайник", hidden.getFirst().title());
        assertNull(moderation.findListing(ListingKind.GOOD, item).hiddenReason());
        assertTrue(moderation.findOpenComplaints(moderator.id()).isEmpty());
    }

    @Test
    void ownerAndComplainantAreNotifiedOnce() {
        moderation.complain(reader.id(), ListingKind.GOOD, item, "Подделка");

        moderation.hide(moderator.id(), ListingKind.GOOD, item, "Запрещённая вещь");
        moderation.restore(moderator.id(), ListingKind.GOOD, item);

        assertEquals(List.of("Вещь «Чайник»: модератор вернул объявление в каталог",
                "Вещь «Чайник»: модератор скрыл объявление. Причина: Запрещённая вещь"), texts(owner));
        assertEquals(List.of("Вещь «Чайник»: ваша жалоба рассмотрена. Объявление скрыто: Запрещённая вещь"),
                texts(reader));
    }

    @Test
    void missingGoodIsReported() {
        assertThrows(IllegalArgumentException.class,
                () -> moderation.findListing(ListingKind.GOOD, UUID.randomUUID()));
    }

    @Test
    void goodHiddenWithoutReasonShowsPlaceholder() {
        marketplace.transact(market -> {
            market.items.get(item).moderatorHidden = true;
            return null;
        });

        assertEquals("без причины", moderation.findListing(ListingKind.GOOD, item).hiddenReason());
    }

    @Test
    void complaintsAreStoredInDatabase() {
        moderation.complain(reader.id(), ListingKind.GOOD, item, "Подделка");

        assertEquals(1, moderation.findOpenComplaints(moderator.id()).size());
        moderation.closeComplaints(moderator.id(), item, "Жалоба отклонена");
        assertTrue(moderation.findOpenComplaints(moderator.id()).isEmpty());
    }

    @Test
    void blockingIsStoredInDatabase() {
        moderation.block(moderator.id(), owner.id(), "Обман");
        assertEquals("Обман", moderation.findUser(owner.id()).blockReason());

        moderation.unblock(moderator.id(), owner.id());
        assertNull(moderation.findUser(owner.id()).blockReason());
        assertEquals(List.of("Модератор разблокировал ваш аккаунт"), texts(owner));
    }

    private List<String> texts(User user) {
        List<String> texts = new ArrayList<>();
        for (Notification notification : notifications.findAll(user.id())) {
            texts.add(notification.text());
        }
        return texts;
    }
}
