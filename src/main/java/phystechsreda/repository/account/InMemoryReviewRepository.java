package phystechsreda.repository.account;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.account.Review;

public class InMemoryReviewRepository implements ReviewRepository {
    private final Map<UUID, Review> reviews = new HashMap<>();

    @Override
    public synchronized Optional<Review> findById(UUID reviewId) {
        if (reviewId == null) {
            throw new IllegalArgumentException("reviewId is null");
        }
        return Optional.ofNullable(reviews.get(reviewId));
    }

    @Override
    public synchronized List<Review> findByTargetUserId(UUID targetUserId) {
        if (targetUserId == null) {
            throw new IllegalArgumentException("targetUserId is null");
        }
        return reviews.values().stream()
                .filter(review -> review.targetUserId().equals(targetUserId))
                .sorted(Comparator.comparing(Review::updatedAt).reversed())
                .toList();
    }

    @Override
    public synchronized List<Review> findByAuthorId(UUID authorId) {
        if (authorId == null) {
            throw new IllegalArgumentException("authorId is null");
        }
        return reviews.values().stream()
                .filter(review -> review.authorId().equals(authorId))
                .sorted(Comparator.comparing(Review::updatedAt).reversed())
                .toList();
    }

    @Override
    public synchronized Review save(Review review) {
        if (review == null) {
            throw new IllegalArgumentException("review is null");
        }
        reviews.put(review.id(), review);
        return review;
    }

    @Override
    public synchronized void deleteById(UUID reviewId) {
        if (reviewId == null) {
            throw new IllegalArgumentException("reviewId is null");
        }
        reviews.remove(reviewId);
    }
}