package phystechsreda.repository.account;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;

public final class JdbcReviewRepository implements ReviewRepository {
    private static final String COLUMNS = "id, author_id, target_user_id, deal_id, target_role, rating, comment, "
            + "updated_at, author_requested_deletion, target_requested_deletion";

    private final DataSource source;

    public JdbcReviewRepository(DataSource source) {
        this.source = Objects.requireNonNull(source);
    }

    @Override
    public Optional<Review> findById(UUID reviewId) {
        List<Review> found = query("SELECT " + COLUMNS + " FROM reviews WHERE id = ?", reviewId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(found.getFirst());
    }

    @Override
    public List<Review> findByTargetUserId(UUID targetUserId) {
        return query("SELECT " + COLUMNS + " FROM reviews WHERE target_user_id = ? ORDER BY updated_at DESC, id",
                targetUserId);
    }

    @Override
    public List<Review> findByAuthorId(UUID authorId) {
        return query("SELECT " + COLUMNS + " FROM reviews WHERE author_id = ? ORDER BY updated_at DESC, id",
                authorId);
    }

    @Override
    public Review save(Review review) {
        String sql = "INSERT INTO reviews (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT (id) DO UPDATE SET rating = EXCLUDED.rating, comment = EXCLUDED.comment, "
                + "updated_at = EXCLUDED.updated_at, "
                + "author_requested_deletion = EXCLUDED.author_requested_deletion, "
                + "target_requested_deletion = EXCLUDED.target_requested_deletion";
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, review.id());
            statement.setObject(2, review.authorId());
            statement.setObject(3, review.targetUserId());
            statement.setObject(4, review.dealId());
            statement.setString(5, review.targetRole().name());
            statement.setInt(6, review.rating());
            statement.setString(7, review.comment());
            statement.setObject(8, review.updatedAt().atOffset(ZoneOffset.UTC));
            statement.setBoolean(9, review.authorRequestedDeletion());
            statement.setBoolean(10, review.targetRequestedDeletion());
            statement.executeUpdate();
            return review;
        } catch (SQLException e) {
            throw new IllegalStateException("Не удалось сохранить отзыв.", e);
        }
    }

    @Override
    public void deleteById(UUID reviewId) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM reviews WHERE id = ?")) {
            statement.setObject(1, reviewId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Не удалось удалить отзыв.", e);
        }
    }

    private List<Review> query(String sql, UUID id) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet result = statement.executeQuery()) {
                List<Review> reviews = new ArrayList<>();
                while (result.next()) {
                    reviews.add(new Review(
                            result.getObject("id", UUID.class),
                            result.getObject("author_id", UUID.class),
                            result.getObject("target_user_id", UUID.class),
                            result.getObject("deal_id", UUID.class),
                            ReviewRole.valueOf(result.getString("target_role")),
                            result.getInt("rating"),
                            result.getString("comment"),
                            result.getObject("updated_at", OffsetDateTime.class).toInstant(),
                            result.getBoolean("author_requested_deletion"),
                            result.getBoolean("target_requested_deletion")));
                }
                return reviews;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Не удалось прочитать отзывы.", e);
        }
    }
}
