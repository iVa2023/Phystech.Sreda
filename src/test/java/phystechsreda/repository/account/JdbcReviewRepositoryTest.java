package phystechsreda.repository.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.repository.common.Database;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcReviewRepositoryTest {
    private final UUID author = TestUsers.id(1);
    private final UUID target = TestUsers.id(2);
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private JdbcReviewRepository repository;

    @BeforeEach
    void prepareDatabase() {
        DataSource source = TestDatabase.source();
        TestDatabase.insert(source, TestUsers.user(1));
        TestDatabase.insert(source, TestUsers.user(2));
        repository = new JdbcReviewRepository(source);
    }

    private Review review(UUID deal, int rating, Instant time) {
        return new Review(UUID.randomUUID(), author, target, deal, ReviewRole.PERFORMER, rating, "Всё хорошо",
                time, false, false);
    }

    @Test
    void savedReviewIsFoundById() {
        Review review = repository.save(review(UUID.randomUUID(), 5, now));
        assertEquals(review, repository.findById(review.id()).orElseThrow());
    }

    @Test
    void unknownReviewIsNotFound() {
        assertTrue(repository.findById(UUID.randomUUID()).isEmpty());
    }

    @Test
    void reviewsOfUserAreNewestFirst() {
        Review older = repository.save(review(UUID.randomUUID(), 3, now.minusSeconds(60)));
        Review newer = repository.save(review(UUID.randomUUID(), 5, now));
        assertEquals(List.of(newer, older), repository.findByTargetUserId(target));
        assertTrue(repository.findByTargetUserId(author).isEmpty());
    }

    @Test
    void reviewsOfAuthorAreNewestFirst() {
        Review older = repository.save(review(UUID.randomUUID(), 3, now.minusSeconds(60)));
        Review newer = repository.save(review(UUID.randomUUID(), 5, now));
        assertEquals(List.of(newer, older), repository.findByAuthorId(author));
        assertTrue(repository.findByAuthorId(target).isEmpty());
    }

    @Test
    void savingAgainUpdatesReview() {
        Review review = repository.save(review(UUID.randomUUID(), 2, now));
        Review changed = new Review(review.id(), author, target, review.dealId(), ReviewRole.PERFORMER, 4,
                "Исправил", now.plusSeconds(5), true, false);
        repository.save(changed);
        assertEquals(changed, repository.findById(review.id()).orElseThrow());
        assertEquals(1, repository.findByTargetUserId(target).size());
    }

    @Test
    void deletedReviewIsGone() {
        Review review = repository.save(review(UUID.randomUUID(), 5, now));
        repository.deleteById(review.id());
        assertTrue(repository.findById(review.id()).isEmpty());
    }

    @Test
    void secondReviewOfSameDealIsRejected() {
        UUID deal = UUID.randomUUID();
        repository.save(review(deal, 5, now));
        assertThrows(IllegalStateException.class, () -> repository.save(review(deal, 4, now)));
    }

    @Test
    void sourceIsRequired() {
        assertThrows(NullPointerException.class, () -> new JdbcReviewRepository(null));
    }

    @Test
    void allMethodsFailWhenDatabaseIsDown() {
        JdbcReviewRepository closed = new JdbcReviewRepository(
                Database.dataSource("jdbc:postgresql://localhost:1/sreda", "sreda", "sreda"));
        assertThrows(IllegalStateException.class, () -> closed.findById(author));
        assertThrows(IllegalStateException.class, () -> closed.save(review(UUID.randomUUID(), 5, now)));
        assertThrows(IllegalStateException.class, () -> closed.deleteById(author));
    }
}
