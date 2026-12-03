package phystechsreda.model.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import phystechsreda.support.TestUsers;

class StoredUserTest {

    @Test
    void keepsUserAndHash() {
        User user = TestUsers.user(1);

        StoredUser stored = new StoredUser(user, "hash");

        assertSame(user, stored.user());
        assertEquals("hash", stored.passwordHash());
    }

    @Test
    void nullUserIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new StoredUser(null, "hash"));
    }

    @Test
    void nullHashIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new StoredUser(TestUsers.user(1), null));
    }

    @Test
    void blankHashIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new StoredUser(TestUsers.user(1), "  "));
    }
}
