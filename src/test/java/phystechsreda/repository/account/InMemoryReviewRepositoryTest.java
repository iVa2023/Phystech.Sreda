package phystechsreda.repository.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;

class InMemoryReviewRepositoryTest {
    private final InMemoryReviewRepository repository = new InMemoryReviewRepository();
    private final UUID author = UUID.randomUUID();
    private final UUID target = UUID.randomUUID();

    @Test
    void savedReviewIsFoundById() {
        Review review = review(target, "2026-11-01T10:00:00Z");

        repository.save(review);

        assertEquals(review, repository.findById(review.id()).orElseThrow());
    }

    @Test
    void unknownReviewIsNotFound() {
        assertTrue(repository.findById(UUID.randomUUID()).isEmpty());
    }

    @Test
    void reviewsOfTargetAreNewestFirst() {
        Review older = repository.save(review(target, "2026-11-01T10:00:00Z"));
        Review newer = repository.save(review(target, "2026-11-02T10:00:00Z"));

        assertEquals(List.of(newer, older), repository.findByTargetUserId(target));
    }

    @Test
    void reviewsOfOtherUsersAreSkipped() {
        repository.save(review(UUID.randomUUID(), "2026-11-01T10:00:00Z"));

        assertTrue(repository.findByTargetUserId(target).isEmpty());
    }

    @Test
    void deletedReviewIsGone() {
        Review review = repository.save(review(target, "2026-11-01T10:00:00Z"));

        repository.deleteById(review.id());

        assertTrue(repository.findById(review.id()).isEmpty());
    }

    @Test
    void nullArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> repository.findById(null));
        assertThrows(IllegalArgumentException.class, () -> repository.findByTargetUserId(null));
        assertThrows(IllegalArgumentException.class, () -> repository.save(null));
        assertThrows(IllegalArgumentException.class, () -> repository.deleteById(null));
    }

    private Review review(UUID targetUser, String time) {
        return new Review(UUID.randomUUID(), author, targetUser, UUID.randomUUID(), ReviewRole.CUSTOMER, 5,
                "Отлично", Instant.parse(time), false, false);
    }
}
