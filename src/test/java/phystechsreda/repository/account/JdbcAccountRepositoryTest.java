package phystechsreda.repository.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.AccountStatus;
import phystechsreda.model.account.ContactInfo;
import phystechsreda.model.account.DormLocation;
import phystechsreda.model.account.ModerationStanding;
import phystechsreda.model.account.RestrictionType;
import phystechsreda.model.account.UserRole;
import phystechsreda.model.common.SkillTag;
import phystechsreda.repository.common.Database;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcAccountRepositoryTest {
    private final UUID id = TestUsers.id(1);
    private DataSource source;
    private JdbcAccountRepository repository;

    @BeforeEach
    void prepareDatabase() {
        source = TestDatabase.source();
        TestDatabase.insert(source, TestUsers.user(1));
        repository = new JdbcAccountRepository(source);
    }

    @Test
    void userWithoutProfileHasNoProfile() {
        assertTrue(repository.findByUserId(id).isEmpty());
    }

    @Test
    void unknownUserHasNoProfile() {
        assertTrue(repository.findByUserId(UUID.randomUUID()).isEmpty());
    }

    @Test
    void savedProfileKeepsAllFields() {
        AccountProfile profile = new AccountProfile(id, "Иван Петров", "ivan@phystech.edu", true,
                new ModerationStanding(AccountStatus.RESTRICTED, "Спам", Set.of(RestrictionType.CANNOT_PUBLISH)),
                Set.of(UserRole.STUDENT, UserRole.EVENT_ORGANIZER), new ContactInfo("@ivan", "+79001234567"),
                new DormLocation("Корпус 6", "412"), Set.of(SkillTag.JAVA, SkillTag.PYTHON), "Пишу код", 3);

        repository.save(profile);

        assertEquals(profile, repository.findByUserId(id).orElseThrow());
    }

    @Test
    void profileSurvivesRestart() {
        repository.save(AccountProfile.createDefault(id).withFullName("Иван Петров"));

        JdbcAccountRepository restarted = new JdbcAccountRepository(source);

        assertEquals("Иван Петров", restarted.findByUserId(id).orElseThrow().fullName());
    }

    @Test
    void saveReplacesOldProfile() {
        repository.save(AccountProfile.createDefault(id));

        repository.save(AccountProfile.createDefault(id).withTrustTokens(5));

        assertEquals(5, repository.findByUserId(id).orElseThrow().trustTokens());
    }

    @Test
    void profileOfUnknownUserIsRejected() {
        AccountProfile profile = AccountProfile.createDefault(UUID.randomUUID());

        assertThrows(IllegalArgumentException.class, () -> repository.save(profile));
    }

    @Test
    void nullArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> repository.findByUserId(null));
        assertThrows(IllegalArgumentException.class, () -> repository.save(null));
        assertThrows(NullPointerException.class, () -> new JdbcAccountRepository(null));
    }

    @Test
    void brokenProfileIsReported() {
        execute("UPDATE users SET profile = '{\"fullName\": \"Иван\"}' WHERE id = '" + id + "'");

        assertThrows(IllegalStateException.class, () -> repository.findByUserId(id));
    }

    @Test
    void allMethodsFailWhenDatabaseIsDown() {
        JdbcAccountRepository closed = new JdbcAccountRepository(
                Database.dataSource("jdbc:postgresql://localhost:1/sreda", "sreda", "sreda"));
        assertThrows(IllegalStateException.class, () -> closed.findByUserId(id));
        assertThrows(IllegalStateException.class, () -> closed.save(AccountProfile.createDefault(id)));
    }

    private void execute(String sql) {
        try (Connection connection = source.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
