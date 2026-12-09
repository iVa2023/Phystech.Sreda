package phystechsreda.controller.goods;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.UserRole;
import phystechsreda.model.auth.User;
import phystechsreda.model.goods.Marketplace;
import phystechsreda.model.goods.Marketplace.Card;
import phystechsreda.model.goods.Marketplace.Item;
import phystechsreda.model.goods.Marketplace.Member;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Terms;
import phystechsreda.model.notifications.Notification;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.account.InMemoryDealConfirmationChecker;
import phystechsreda.repository.account.InMemoryReviewRepository;
import phystechsreda.repository.auth.JdbcUserRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.goods.MarketplaceRepository;
import phystechsreda.repository.moderation.InMemoryComplaintRepository;
import phystechsreda.repository.notifications.JdbcNotificationRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.service.account.DefaultAccountService;
import phystechsreda.service.goods.GoodsCatalog;
import phystechsreda.service.moderation.DefaultModerationService;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

abstract class GoodsConsoleTest extends ConsoleTest {
    protected final User owner = TestUsers.user(1);
    protected final User renter = TestUsers.user(2);
    protected final User moderator = TestUsers.moderator(3);

    protected DataSource source;
    protected MarketplaceRepository market;
    protected InMemoryAccountRepository profiles;
    protected DefaultAccountService accounts;

    @BeforeEach
    void prepareMarket() {
        source = TestDatabase.source();
        market = new MarketplaceRepository(source);
        profiles = new InMemoryAccountRepository();
        accounts = new DefaultAccountService(profiles, new InMemoryReviewRepository(),
                new InMemoryDealConfirmationChecker());
        register(owner);
        register(renter);
        register(moderator);
    }

    protected void register(User user) {
        TestDatabase.insert(source, user);
        accounts.initializeProfileOnRegistration(user.id(), user.name(), user.email(), user.phone());
        AccountProfile profile = accounts.verifyPhystechEmail(user.id());
        if (user.moderator()) {
            profiles.save(profile.withRoles(Set.of(UserRole.STUDENT, UserRole.MODERATOR)));
        }
    }

    protected GoodsController controller(String... lines) {
        DefaultModerationService moderation = new DefaultModerationService(new InMemoryComplaintRepository(),
                new JdbcUserRepository(source), new InMemoryTasksRepository(), new InMemoryEventsRepository(), market,
                new DefaultNotificationService(new JdbcNotificationRepository(source)));
        return new GoodsController(screen(lines), market, profiles, moderation);
    }

    protected Card card(String title, Offer offer, Terms terms) {
        return new Card(title, "Хорошая вещь", "Техника", "Новая", offer, terms,
                BigDecimal.valueOf(300), BigDecimal.valueOf(500), "—", "общежитие 6", "—", "412", 0);
    }

    protected UUID addItem(User user, Card card) {
        return market.transact(state -> {
            GoodsCatalog catalog = catalog(state, user);
            UUID id = catalog.saveCard(null, card);
            catalog.publish(id);
            return id;
        });
    }

    protected UUID addItem(User user, String title, Offer offer, Terms terms) {
        return addItem(user, card(title, offer, terms));
    }

    protected GoodsCatalog catalog(Marketplace state, User user) {
        return new GoodsCatalog(state, user.id(), false, true, true, Clock.systemDefaultZone());
    }

    protected void act(User user, Consumer<GoodsCatalog> action) {
        market.transact(state -> {
            action.accept(catalog(state, user));
            return null;
        });
    }

    protected Item item(UUID id) {
        return market.transact(state -> state.items.get(id));
    }

    protected Member member(User user) {
        return market.transact(state -> state.members.get(user.id()));
    }

    protected List<Item> items() {
        return market.transact(state -> List.copyOf(state.items.values()));
    }

    protected List<String> inbox(User user) {
        List<String> texts = new ArrayList<>();
        for (Notification notification : new JdbcNotificationRepository(source).findByUser(user.id())) {
            texts.add(notification.text());
        }
        return texts;
    }

    protected int times(String text) {
        int count = 0;
        int from = output().indexOf(text);
        while (from >= 0) {
            count++;
            from = output().indexOf(text, from + text.length());
        }
        return count;
    }
}
