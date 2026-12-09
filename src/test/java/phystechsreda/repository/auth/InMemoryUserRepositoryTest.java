package phystechsreda.repository.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import phystechsreda.exception.AuthException;
import phystechsreda.model.auth.School;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.support.TestUsers;

class InMemoryUserRepositoryTest {
    private final InMemoryUserRepository repository = new InMemoryUserRepository();

    @Test
    void insertedUserIsFoundByEmail() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));

        StoredUser found = repository.findByEmail("user01@phystech.edu").orElseThrow();

        assertEquals(TestUsers.id(1), found.user().id());
        assertEquals("hash", found.passwordHash());
    }

    @Test
    void insertedUserIsFoundByPhone() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));

        assertTrue(repository.findByPhone("+79000000001").isPresent());
    }

    @Test
    void insertedUserIsFoundById() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));
        repository.insert(TestUsers.stored(TestUsers.user(2)));

        assertEquals("user02@phystech.edu", repository.findById(TestUsers.id(2)).orElseThrow().user().email());
    }

    @Test
    void unknownUserIsNotFound() {
        assertTrue(repository.findByEmail("nobody@phystech.edu").isEmpty());
        assertTrue(repository.findByPhone("+79999999999").isEmpty());
        assertTrue(repository.findById(TestUsers.id(9)).isEmpty());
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

        repository.block(TestUsers.id(1), TestUsers.id(2), "Спам");

        User user = repository.findByEmail("user01@phystech.edu").orElseThrow().user();
        assertTrue(user.blocked());
        assertEquals("Спам", user.blockReason());
    }

    @Test
    void blockKeepsPasswordHash() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));

        repository.block(TestUsers.id(1), TestUsers.id(2), "Спам");

        assertEquals("hash", repository.findByPhone("+79000000001").orElseThrow().passwordHash());
    }

    @Test
    void unblockRemovesReason() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));
        repository.block(TestUsers.id(1), TestUsers.id(2), "Спам");

        repository.unblock(TestUsers.id(1));

        assertFalse(repository.findById(TestUsers.id(1)).orElseThrow().user().blocked());
    }

    @Test
    void blockNeedsReason() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));

        assertThrows(IllegalArgumentException.class, () -> repository.block(TestUsers.id(1), TestUsers.id(2), " "));
        assertThrows(IllegalArgumentException.class, () -> repository.block(TestUsers.id(1), TestUsers.id(2), null));
    }

    @Test
    void blockUnknownUserFails() {
        assertThrows(IllegalArgumentException.class, () -> repository.block(TestUsers.id(1), TestUsers.id(2), "Спам"));
    }

    @Test
    void findAllReturnsUsersSortedByEmail() {
        repository.insert(TestUsers.stored(TestUsers.user(2)));
        repository.insert(TestUsers.stored(TestUsers.user(1)));

        List<User> all = repository.findAll();

        assertEquals(2, all.size());
        assertEquals(TestUsers.id(1), all.get(0).id());
        assertEquals(TestUsers.id(2), all.get(1).id());
    }

    @Test
    void findAllSeesBlockedUsers() {
        repository.insert(TestUsers.stored(TestUsers.user(1)));
        repository.block(TestUsers.id(1), TestUsers.id(2), "Спам");

        assertTrue(repository.findAll().getFirst().blocked());
    }
}
