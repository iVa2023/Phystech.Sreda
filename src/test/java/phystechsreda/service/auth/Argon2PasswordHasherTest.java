package phystechsreda.service.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class Argon2PasswordHasherTest {
    private final Argon2PasswordHasher hasher = new Argon2PasswordHasher();

    @Test
    void hashMatchesOnlyOriginalPassword() {
        String hash = hasher.hash("password1");

        assertTrue(hash.startsWith("$argon2id$"));
        assertNotEquals("password1", hash);
        assertTrue(hasher.matches("password1", hash));
        assertFalse(hasher.matches("password2", hash));
    }

    @Test
    void hashRejectsNullPassword() {
        assertThrows(IllegalArgumentException.class, () -> hasher.hash(null));
    }

    @Test
    void matchesRejectsNullPassword() {
        assertThrows(IllegalArgumentException.class, () -> hasher.matches(null, "$argon2id$hash"));
    }

    @Test
    void matchesRejectsEmptyHash() {
        assertThrows(IllegalArgumentException.class, () -> hasher.matches("password1", ""));
    }

    @Test
    void matchesRejectsOtherHashFormat() {
        assertThrows(IllegalArgumentException.class, () -> hasher.matches("password1", "$2a$10$abcdef"));
    }

    @Test
    void corruptedHashDoesNotMatch() {
        assertFalse(hasher.matches("password1", "$argon2id$broken"));
    }
}
