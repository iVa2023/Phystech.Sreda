package phystechsreda.controller.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.controller.goods.GoodsController;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.UserRole;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.SkillTag;
import phystechsreda.repository.account.JdbcAccountRepository;
import phystechsreda.repository.account.JdbcDealConfirmationChecker;
import phystechsreda.repository.account.JdbcReviewRepository;
import phystechsreda.repository.auth.JdbcUserRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.goods.MarketplaceRepository;
import phystechsreda.repository.moderation.InMemoryComplaintRepository;
import phystechsreda.repository.notifications.JdbcNotificationRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.service.account.DefaultAccountService;
import phystechsreda.service.auth.StubEmailVerifier;
import phystechsreda.service.moderation.DefaultModerationService;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class DefaultHomeControllerDatabaseTest extends ConsoleTest {
    private final User user = TestUsers.user(1);
    private final User moderator = TestUsers.moderator(2);
    private DataSource source;

    @BeforeEach
    void prepareDatabase() {
        source = TestDatabase.source();
        TestDatabase.insert(source, user);
        TestDatabase.insert(source, moderator);
    }

    @Test
    void profileSurvivesRestart() {
        start(null).prepare(user);
        DefaultAccountService accounts = accounts(new JdbcAccountRepository(source));
        accounts.updateContactInfo(user.id(), "@ivan", "+79001234567");
        accounts.updateDormLocation(user.id(), "Корпус 6", "412");
        accounts.updateSkills(user.id(), Set.of(SkillTag.JAVA), "Пишу код");

        start(null, "1").open(user);

        assertTrue(output().contains("Telegram @ivan, телефон +79001234567"));
        assertTrue(output().contains("Корпус 6, комната 412"));
        assertTrue(output().contains("Пишу код"));
    }

    @Test
    void moderatorRoleIsStoredOnce() {
        start(null).prepare(moderator);
        start(null).prepare(moderator);

        AccountProfile profile = new JdbcAccountRepository(source).findByUserId(moderator.id()).orElseThrow();
        assertEquals(Set.of(UserRole.STUDENT, UserRole.MODERATOR), profile.roles());
    }

    @Test
    void profileShowsMarketplaceRating() {
        JdbcAccountRepository profiles = new JdbcAccountRepository(source);
        MarketplaceRepository market = new MarketplaceRepository(source);
        DefaultModerationService moderation = new DefaultModerationService(new InMemoryComplaintRepository(),
                new JdbcUserRepository(source), new InMemoryTasksRepository(), new InMemoryEventsRepository(), market,
                new DefaultNotificationService(new JdbcNotificationRepository(source)));
        GoodsController goods = new GoodsController(screen(), market, profiles, moderation);

        start(goods, "1").open(user);

        assertTrue(output().contains("Барахолка (в общий рейтинг не входит)"));
        assertTrue(output().contains("  Барахолка: пока нет оценок"));
        assertFalse(output().contains("Арендодатель"));
    }

    private DefaultHomeController start(GoodsController goods, String... lines) {
        JdbcAccountRepository profiles = new JdbcAccountRepository(source);
        return new DefaultHomeController(accounts(profiles), profiles, new JdbcUserRepository(source),
                new StubEmailVerifier(), new DefaultNotificationService(new JdbcNotificationRepository(source)),
                screen(lines), goods);
    }

    private DefaultAccountService accounts(JdbcAccountRepository profiles) {
        return new DefaultAccountService(profiles, new JdbcReviewRepository(source),
                new JdbcDealConfirmationChecker(source));
    }
}
