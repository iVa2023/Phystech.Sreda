package phystechsreda.repository.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.goods.Marketplace;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Card;
import phystechsreda.model.goods.Marketplace.Item;
import phystechsreda.model.goods.Marketplace.Member;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Terms;
import phystechsreda.model.notifications.Notification;
import phystechsreda.repository.auth.JdbcUserRepository;
import phystechsreda.repository.common.Database;
import phystechsreda.repository.events.JdbcEventsRepository;
import phystechsreda.repository.notifications.JdbcNotificationRepository;
import phystechsreda.service.goods.GoodsService;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class MarketplaceRepositoryTest {
    private final UUID owner = TestUsers.id(1);
    private final UUID renter = TestUsers.id(2);
    private final Card tent = new Card("Палатка", "На четверых", "Спорт", "Новая", Offer.BOTH, Terms.FEE,
            BigDecimal.valueOf(300), BigDecimal.valueOf(500), "photo.png", "общежитие 6", "2", "412", 0);

    private DataSource prepare() {
        DataSource source = TestDatabase.source();
        TestDatabase.insert(source, TestUsers.user(1));
        TestDatabase.insert(source, TestUsers.user(2));
        return source;
    }

    private GoodsService as(Marketplace market, UUID user) {
        return new GoodsService(market, user, false, true, true, Clock.systemDefaultZone());
    }

    private UUID publishTent(MarketplaceRepository repository) {
        return repository.transact(market -> {
            UUID id = as(market, owner).saveCard(null, tent);
            as(market, owner).publish(id);
            return id;
        });
    }

    private void setMarketplace(DataSource source, String json) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE users SET marketplace = ?::jsonb WHERE id = ?")) {
            statement.setString(1, json);
            statement.setObject(2, owner);
            statement.executeUpdate();
        }
    }

    private String marketplace(DataSource source) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT marketplace::text FROM users WHERE id = ?")) {
            statement.setObject(1, owner);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getString(1);
            }
        }
    }

    @Test
    void membersAreLoadedFromUsers() {
        MarketplaceRepository repository = new MarketplaceRepository(prepare());

        Member member = repository.transact(market -> market.members.get(owner));

        assertEquals("Пользователь Номер1", member.name);
        assertEquals("+79000000001", member.phone);
        assertFalse(member.accountBlocked);
    }

    @Test
    void blockedUserIsMarked() {
        DataSource source = prepare();
        TestDatabase.insert(source, TestUsers.moderator(3));
        new JdbcUserRepository(source).block(owner, TestUsers.id(3), "Спам");

        Member member = new MarketplaceRepository(source).transact(market -> market.members.get(owner));

        assertTrue(member.accountBlocked);
    }

    @Test
    void savedItemIsLoadedAgain() {
        MarketplaceRepository repository = new MarketplaceRepository(prepare());
        UUID id = publishTent(repository);

        Item item = repository.transact(market -> market.items.get(id));

        assertEquals(owner, item.owner);
        assertEquals(tent, item.card);
        assertEquals(ListingStatus.PUBLISHED, item.status);
    }

    @Test
    void savedItemIsVisibleAsGoodsRow() {
        DataSource source = prepare();
        UUID id = publishTent(new MarketplaceRepository(source));

        assertEquals("Палатка", new JdbcGoodsRepository(source).findById(id).orElseThrow().details().title());
    }

    @Test
    void rentDatesAreLoadedAgain() {
        MarketplaceRepository repository = new MarketplaceRepository(prepare());
        UUID id = publishTent(repository);
        Period dates = new Period(LocalDate.now(), LocalDate.now().plusDays(2));
        UUID request = repository.transact(market -> as(market, renter).request(id, Action.RENT, dates, null, null));

        Period loaded = repository.transact(market -> market.items.get(id).requests.get(request).dates);

        assertEquals(dates, loaded);
    }

    @Test
    void memberChangesAreSaved() {
        MarketplaceRepository repository = new MarketplaceRepository(prepare());
        repository.transact(market -> market.members.get(renter).blocked = true);

        Member member = repository.transact(market -> market.members.get(renter));

        assertTrue(member.blocked);
    }

    @Test
    void failedOperationSavesNothing() {
        MarketplaceRepository repository = new MarketplaceRepository(prepare());

        assertThrows(IllegalArgumentException.class, () -> repository.transact(market -> {
            as(market, owner).saveCard(null, tent);
            throw new IllegalArgumentException("Ошибка");
        }));

        boolean empty = repository.transact(market -> market.items.isEmpty());
        assertTrue(empty);
    }

    @Test
    void messagesGoToCommonInbox() {
        DataSource source = prepare();
        MarketplaceRepository repository = new MarketplaceRepository(source);

        repository.transact(market -> market.members.get(owner).messages.add("Вещь «Палатка»: снова свободна"));

        List<Notification> inbox = new JdbcNotificationRepository(source).findByUser(owner);
        assertEquals(1, inbox.size());
        assertEquals("Вещь «Палатка»: снова свободна", inbox.getFirst().text());
        assertFalse(inbox.getFirst().read());
        boolean empty = repository.transact(market -> market.members.get(owner).messages.isEmpty());
        assertTrue(empty);
    }

    @Test
    void failedOperationSendsNoMessages() {
        DataSource source = prepare();
        MarketplaceRepository repository = new MarketplaceRepository(source);

        assertThrows(IllegalArgumentException.class, () -> repository.transact(market -> {
            market.members.get(owner).messages.add("Не отправится");
            throw new IllegalArgumentException("Ошибка");
        }));

        assertTrue(new JdbcNotificationRepository(source).findByUser(owner).isEmpty());
    }

    @Test
    void oldNotificationFieldsAreSkipped() throws SQLException {
        DataSource source = prepare();
        setMarketplace(source, "{\"muted\": true, \"seen\": 3, \"messages\": [\"Старое\"]}");
        MarketplaceRepository repository = new MarketplaceRepository(source);

        repository.transact(market -> market.members.get(owner).blocked = true);

        assertTrue(new JdbcNotificationRepository(source).findByUser(owner).isEmpty());
        assertTrue(marketplace(source).contains("\"blocked\": true"));
        assertFalse(marketplace(source).contains("muted"));
        assertFalse(marketplace(source).contains("Старое"));
    }

    @Test
    void eventsAreLoaded() {
        DataSource source = prepare();
        UUID event = new JdbcEventsRepository(source).create(renter, new EventListing.Details("Поход", "В лес",
                "Спорт", "Лес", OffsetDateTime.now().plusDays(1), null, null)).id();

        UUID organizer = new MarketplaceRepository(source).transact(market -> market.events.get(event).owner());

        assertEquals(renter, organizer);
    }

    @Test
    void unreachableDatabaseGivesStorageError() {
        MarketplaceRepository repository = new MarketplaceRepository(
                Database.dataSource("jdbc:postgresql://localhost:1/none", "sreda", "sreda"));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> repository.transact(market -> market.items.size()));

        assertTrue(error.getMessage().startsWith("Ошибка хранилища барахолки"));
    }
}
