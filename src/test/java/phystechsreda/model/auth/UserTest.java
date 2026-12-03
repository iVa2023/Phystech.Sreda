package phystechsreda.model.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserTest {
    private final UUID id = UUID.randomUUID();

    @Test
    void firstAndLastNameAreJoined() {
        User user = new User(id, "ivan@phystech.edu", "Иван", "Петров", "+79001234567", School.FPMI, 2, true);

        assertEquals("Иван", user.firstName());
        assertEquals("Петров", user.lastName());
        assertEquals("Иван Петров", user.name());
    }

    @Test
    void fullNameIsSplitOnFirstSpace() {
        User user = new User(id, "ivan@phystech.edu", "  Иван   Петров Сидоров ", "+79001234567", School.FPMI, 2, true);

        assertEquals("Иван", user.firstName());
        assertEquals("Петров Сидоров", user.lastName());
    }

    @Test
    void singleWordNameHasEmptyLastName() {
        User user = new User(id, "ivan@phystech.edu", "Иван", "+79001234567", School.FPMI, 2, true);

        assertEquals("", user.lastName());
        assertEquals("Иван", user.name());
    }

    @Test
    void gettersReturnConstructorValues() {
        User user = new User(id, "ivan@phystech.edu", "Иван Петров", "+79001234567", School.LFI, 3, true, true, null);

        assertEquals(id, user.id());
        assertEquals("ivan@phystech.edu", user.email());
        assertEquals("+79001234567", user.phone());
        assertEquals(School.LFI, user.school());
        assertEquals(3, user.course());
        assertTrue(user.emailVerified());
        assertTrue(user.moderator());
    }

    @Test
    void newUserIsNotModeratorAndNotBlocked() {
        User user = new User(id, "ivan@phystech.edu", "Иван Петров", "+79001234567", School.FPMI, 2, false);

        assertFalse(user.moderator());
        assertFalse(user.blocked());
        assertNull(user.blockReason());
    }

    @Test
    void withBlockReasonBlocksUser() {
        User user = new User(id, "ivan@phystech.edu", "Иван Петров", "+79001234567", School.FPMI, 2, true);

        User blocked = user.withBlockReason("Спам");

        assertTrue(blocked.blocked());
        assertEquals("Спам", blocked.blockReason());
        assertEquals(id, blocked.id());
        assertEquals("Иван Петров", blocked.name());
    }

    @Test
    void withNullBlockReasonUnblocksUser() {
        User blocked = new User(id, "ivan@phystech.edu", "Иван Петров", "+79001234567", School.FPMI, 2, true, false, "Спам");

        assertFalse(blocked.withBlockReason(null).blocked());
    }

    @Test
    void nullIdIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new User(null, "ivan@phystech.edu", "Иван Петров", "+79001234567", School.FPMI, 2, true));
    }

    @Test
    void otherEmailDomainIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new User(id, "ivan@mail.ru", "Иван Петров", "+79001234567", School.FPMI, 2, true));
    }

    @Test
    void nullEmailIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new User(id, null, "Иван Петров", "+79001234567", School.FPMI, 2, true));
    }

    @Test
    void wrongPhoneIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new User(id, "ivan@phystech.edu", "Иван Петров", "89001234567", School.FPMI, 2, true));
    }

    @Test
    void nullPhoneIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new User(id, "ivan@phystech.edu", "Иван Петров", null, School.FPMI, 2, true));
    }

    @Test
    void nullSchoolIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new User(id, "ivan@phystech.edu", "Иван Петров", "+79001234567", null, 2, true));
    }

    @Test
    void courseBelowOneIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new User(id, "ivan@phystech.edu", "Иван Петров", "+79001234567", School.FPMI, 0, true));
    }

    @Test
    void courseAboveSixIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new User(id, "ivan@phystech.edu", "Иван Петров", "+79001234567", School.FPMI, 7, true));
    }

    @Test
    void blankNameIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new User(id, "ivan@phystech.edu", "   ", "+79001234567", School.FPMI, 2, true));
    }

    @Test
    void nullLastNameIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new User(id, "ivan@phystech.edu", "Иван", null, "+79001234567", School.FPMI, 2, true));
    }
}
