package phystechsreda.model.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class ModerationStandingTest {

    @Test
    void normalStandingAllowsEverything() {
        ModerationStanding standing = ModerationStanding.normal();

        assertEquals(AccountStatus.NORMAL, standing.status());
        assertTrue(standing.canPublish());
        assertTrue(standing.canApply());
    }

    @Test
    void blockedStandingForbidsEverything() {
        ModerationStanding standing = new ModerationStanding(AccountStatus.BLOCKED, "Спам", Set.of());

        assertFalse(standing.canPublish());
        assertFalse(standing.canApply());
    }

    @Test
    void publishRestrictionForbidsOnlyPublishing() {
        ModerationStanding standing = new ModerationStanding(
                AccountStatus.RESTRICTED, "Спам", Set.of(RestrictionType.CANNOT_PUBLISH));

        assertFalse(standing.canPublish());
        assertTrue(standing.canApply());
    }

    @Test
    void applyRestrictionForbidsOnlyApplying() {
        ModerationStanding standing = new ModerationStanding(
                AccountStatus.RESTRICTED, "Спам", Set.of(RestrictionType.CANNOT_APPLY));

        assertTrue(standing.canPublish());
        assertFalse(standing.canApply());
    }

    @Test
    void nullReasonAndRestrictionsBecomeEmpty() {
        ModerationStanding standing = new ModerationStanding(AccountStatus.NORMAL, null, null);

        assertEquals("", standing.reason());
        assertEquals(Set.of(), standing.activeRestrictions());
    }

    @Test
    void reasonIsStripped() {
        ModerationStanding standing = new ModerationStanding(AccountStatus.RESTRICTED, "  Спам  ", Set.of());

        assertEquals("Спам", standing.reason());
    }

    @Test
    void nullStatusIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ModerationStanding(null, "", Set.of()));
    }
}
