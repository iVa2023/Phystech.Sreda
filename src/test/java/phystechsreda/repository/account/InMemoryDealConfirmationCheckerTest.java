package phystechsreda.repository.account;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemoryDealConfirmationCheckerTest {
    private final InMemoryDealConfirmationChecker checker = new InMemoryDealConfirmationChecker();
    private final UUID ivan = UUID.randomUUID();
    private final UUID anna = UUID.randomUUID();

    @Test
    void recordedDealWorksBothWays() {
        checker.recordConfirmedDeal(ivan, anna);

        assertTrue(checker.hasConfirmedDealBetween(ivan, anna));
        assertTrue(checker.hasConfirmedDealBetween(anna, ivan));
    }

    @Test
    void usersWithoutDealAreNotConfirmed() {
        checker.recordConfirmedDeal(ivan, anna);

        assertFalse(checker.hasConfirmedDealBetween(ivan, UUID.randomUUID()));
    }

    @Test
    void nullUserIsNeverConfirmed() {
        assertFalse(checker.hasConfirmedDealBetween(null, anna));
        assertFalse(checker.hasConfirmedDealBetween(ivan, null));
    }

    @Test
    void recordRejectsNullUsers() {
        assertThrows(IllegalArgumentException.class, () -> checker.recordConfirmedDeal(null, anna));
        assertThrows(IllegalArgumentException.class, () -> checker.recordConfirmedDeal(ivan, null));
    }

    @Test
    void specificDealIsNotConfirmedEvenAfterRecord() {
        checker.recordConfirmedDeal(ivan, anna);

        assertFalse(checker.hasConfirmedDeal(UUID.randomUUID(), ivan, anna));
    }
}
