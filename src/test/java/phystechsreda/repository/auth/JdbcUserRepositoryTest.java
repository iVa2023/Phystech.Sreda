package phystechsreda.repository.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.exception.AuthException;
import phystechsreda.model.auth.School;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcUserRepositoryTest {
    private static final String CLOSED_DATABASE = "jdbc:postgresql://localhost:1/sreda_test";

    private DataSource source;
    private JdbcUserRepository repository;

    @BeforeEach
    void cleanDatabase() {
        source = TestDatabase.source();
        repository = new JdbcUserRepository(source);
    }

    @Test
    void insertedUserIsFoundByEmail() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));

        StoredUser found = repository.findByEmail("user01@phystech.edu").orElseThrow();

        assertEquals(TestUsers.id(1), found.user().id());
        assertEquals("hash", found.passwordHash());
    }

    @Test
    void insertedUserKeepsAllFields() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));

        User user = repository.findById(TestUsers.id(1)).orElseThrow().user();

        assertEquals("Пользователь Номер1", user.name());
        assertEquals("+79000000001", user.phone());
        assertEquals(School.FPMI, user.school());
        assertEquals(2, user.course());
        assertTrue(user.emailVerified());
        assertFalse(user.moderator());
        assertFalse(user.blocked());
    }

    @Test
    void insertedUserIsFoundByPhone() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));

        assertTrue(repository.findByPhone("+79000000001").isPresent());
    }

    @Test
    void unknownUserIsNotFound() {
        assertTrue(repository.findByEmail("nobody@phystech.edu").isEmpty());
        assertTrue(repository.findByPhone("+79999999999").isEmpty());
        assertTrue(repository.findById(TestUsers.id(9)).isEmpty());
    }

    @Test
    void moderatorFlagIsRead() {
        TestDatabase.insert(source, TestUsers.moderator(1));

        assertTrue(repository.findById(TestUsers.id(1)).orElseThrow().user().moderator());
    }

    @Test
    void sameEmailIsRejected() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));
        User copy = new User(TestUsers.id(2), "user01@phystech.edu", "Другой Человек", "+79000000002",
                School.LFI, 1, true);

        AuthException error = assertThrows(AuthException.class, () -> repository.insert(TestUsers.stored(copy)));

        assertEquals(AuthException.Code.EMAIL_TAKEN, error.code());
    }

    @Test
    void samePhoneIsRejected() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));
        User copy = new User(TestUsers.id(2), "other@phystech.edu", "Другой Человек", "+79000000001",
                School.LFI, 1, true);

        AuthException error = assertThrows(AuthException.class, () -> repository.insert(TestUsers.stored(copy)));

        assertEquals(AuthException.Code.PHONE_TAKEN, error.code());
    }

    @Test
    void sameIdIsRejected() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));
        User copy = new User(TestUsers.id(1), "other@phystech.edu", "Другой Человек", "+79000000002",
                School.LFI, 1, true);

        assertThrows(IllegalArgumentException.class, () -> repository.insert(TestUsers.stored(copy)));
    }

    @Test
    void nullArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> repository.findByEmail(null));
        assertThrows(IllegalArgumentException.class, () -> repository.findByPhone(null));
        assertThrows(IllegalArgumentException.class, () -> repository.findById(null));
        assertThrows(IllegalArgumentException.class, () -> repository.insert(null));
    }

    @Test
    void blockSavesReason() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));
        TestDatabase.insert(source, TestUsers.moderator(2));

        repository.block(TestUsers.id(1), TestUsers.id(2), "Спам");

        User user = repository.findById(TestUsers.id(1)).orElseThrow().user();
        assertTrue(user.blocked());
        assertEquals("Спам", user.blockReason());
    }

    @Test
    void unblockRemovesReason() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));
        TestDatabase.insert(source, TestUsers.moderator(2));
        repository.block(TestUsers.id(1), TestUsers.id(2), "Спам");

        repository.unblock(TestUsers.id(1));

        assertFalse(repository.findById(TestUsers.id(1)).orElseThrow().user().blocked());
    }

    @Test
    void blockNeedsReason() {
        assertThrows(IllegalArgumentException.class, () -> repository.block(TestUsers.id(1), TestUsers.id(2), " "));
        assertThrows(IllegalArgumentException.class, () -> repository.block(TestUsers.id(1), TestUsers.id(2), null));
    }

    @Test
    void blockUnknownUserFails() {
        TestDatabase.insert(source, TestUsers.moderator(2));

        assertThrows(IllegalArgumentException.class, () -> repository.block(TestUsers.id(1), TestUsers.id(2), "Спам"));
    }

    @Test
    void unblockUnknownUserFails() {
        assertThrows(IllegalArgumentException.class, () -> repository.unblock(TestUsers.id(1)));
    }

    @Test
    void blockByUnknownModeratorFails() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));

        assertThrows(IllegalStateException.class, () -> repository.block(TestUsers.id(1), TestUsers.id(2), "Спам"));
    }

    @Test
    void findFailsWhenDatabaseIsDown() {
        JdbcUserRepository closed = new JdbcUserRepository(CLOSED_DATABASE, "sreda", "sreda");

        assertThrows(IllegalStateException.class, () -> closed.findByEmail("user01@phystech.edu"));
    }

    @Test
    void insertFailsWhenDatabaseIsDown() {
        JdbcUserRepository closed = new JdbcUserRepository(CLOSED_DATABASE, "sreda", "sreda");

        assertThrows(IllegalStateException.class, () -> closed.insert(TestUsers.stored(TestUsers.user(1))));
    }

    @Test
    void nullSourceIsRejected() {
        assertThrows(NullPointerException.class, () -> new JdbcUserRepository(null));
    }

    @Test
    void findAllReturnsUsersSortedByEmail() {
        repository.insert(TestUsers.stored(TestUsers.user(2)));
        repository.insert(TestUsers.stored(TestUsers.user(1)));

        List<User> all = repository.findAll();

        assertEquals(2, all.size());
        assertEquals("user01@phystech.edu", all.get(0).email());
        assertEquals("Пользователь Номер2", all.get(1).name());
    }

    @Test
    void findAllFailsWhenDatabaseIsDown() {
        JdbcUserRepository closed = new JdbcUserRepository(CLOSED_DATABASE, "sreda", "sreda");

        assertThrows(IllegalStateException.class, closed::findAll);
    }
}
