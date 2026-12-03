package phystechsreda.model.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReviewTest {
    private final UUID id = UUID.randomUUID();
    private final UUID author = UUID.randomUUID();
    private final UUID target = UUID.randomUUID();
    private final UUID deal = UUID.randomUUID();

    @Test
    void keepsFieldsAndStripsComment() {
        Instant time = Instant.parse("2026-11-25T10:00:00Z");

        Review review = new Review(id, author, target, deal, ReviewRole.CUSTOMER, 4, "  Хорошо  ", time, false, false);

        assertEquals(4, review.rating());
        assertEquals("Хорошо", review.comment());
        assertEquals(time, review.updatedAt());
    }

    @Test
    void nullCommentAndTimeGetDefaults() {
        Review review = new Review(id, author, target, deal, ReviewRole.CUSTOMER, 4, null, null, false, false);

        assertEquals("", review.comment());
        assertNotNull(review.updatedAt());
    }

    @Test
    void missingIdIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Review(id, author, target, null, ReviewRole.CUSTOMER, 4, "", null, false, false));
    }

    @Test
    void missingRoleIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Review(id, author, target, deal, null, 4, "", null, false, false));
    }

    @Test
    void selfReviewIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Review(id, author, author, deal, ReviewRole.CUSTOMER, 4, "", null, false, false));
    }

    @Test
    void ratingBelowOneIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Review(id, author, target, deal, ReviewRole.CUSTOMER, 0, "", null, false, false));
    }

    @Test
    void ratingAboveFiveIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Review(id, author, target, deal, ReviewRole.CUSTOMER, 6, "", null, false, false));
    }

    @Test
    void deletionNeedsBothSides() {
        Review authorOnly = new Review(id, author, target, deal, ReviewRole.CUSTOMER, 4, "", null, true, false);
        Review both = new Review(id, author, target, deal, ReviewRole.CUSTOMER, 4, "", null, true, true);

        assertFalse(authorOnly.isMutuallyMarkedForDeletion());
        assertTrue(both.isMutuallyMarkedForDeletion());
    }
}
