package phystechsreda.repository.account;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.account.Review;

public interface ReviewRepository {
    Optional<Review> findById(UUID reviewId);

    List<Review> findByTargetUserId(UUID targetUserId);

    List<Review> findByAuthorId(UUID authorId);

    Review save(Review review);

    void deleteById(UUID reviewId);
}