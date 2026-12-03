package phystechsreda.repository.moderation;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;
import phystechsreda.model.moderation.Complaint;
import phystechsreda.model.moderation.ListingKind;

public class JdbcComplaintRepository implements ComplaintRepository {
    private final DataSource source;

    public JdbcComplaintRepository(DataSource source) {
        this.source = Objects.requireNonNull(source);
    }

    @Override
    public Complaint save(Complaint complaint) {
        String sql = "INSERT INTO complaints (id, listing_kind, listing_id, author_id, reason, created_at) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, complaint.id());
            statement.setString(2, complaint.kind().name());
            statement.setObject(3, complaint.listingId());
            statement.setObject(4, complaint.authorId());
            statement.setString(5, complaint.reason());
            statement.setObject(6, complaint.createdAt());
            statement.executeUpdate();
            return complaint;
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }

    @Override
    public List<Complaint> findOpen() {
        String sql = "SELECT * FROM complaints WHERE resolution IS NULL ORDER BY created_at, id";
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            List<Complaint> complaints = new ArrayList<>();
            while (result.next()) {
                complaints.add(new Complaint(result.getObject("id", UUID.class),
                        ListingKind.valueOf(result.getString("listing_kind")),
                        result.getObject("listing_id", UUID.class), result.getObject("author_id", UUID.class),
                        result.getString("reason"), result.getObject("created_at", OffsetDateTime.class)));
            }
            return complaints;
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }

    @Override
    public void resolve(UUID listingId, UUID moderatorId, String resolution) {
        String sql = "UPDATE complaints SET resolution = ?, moderator_id = ? "
                + "WHERE listing_id = ? AND resolution IS NULL";
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, resolution);
            statement.setObject(2, moderatorId);
            statement.setObject(3, listingId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }
}
