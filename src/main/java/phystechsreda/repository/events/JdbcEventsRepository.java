package phystechsreda.repository.events;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.UUID;
import javax.sql.DataSource;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.repository.common.JdbcListingRepository;

public final class JdbcEventsRepository
        extends JdbcListingRepository<EventListing, EventListing.Details>
        implements EventRepository {
    private final DataSource source;

    public JdbcEventsRepository(DataSource source) {
        super(source, "events", "organizer_id",
                "title, description, category, location, starts_at, ends_at, price, capacity",
                "?, ?, ?, ?, ?, ?, ?, ?", "status = 'PUBLISHED'", "status <> 'ARCHIVED'", "ARCHIVED",
                ", cancel_reason");
        this.source = source;
    }

    @Override
    public boolean publish(UUID id, UUID organizerId) {
        return changeStatus(id, organizerId, "PUBLISHED", "status = 'DRAFT'");
    }

    @Override
    public boolean cancel(UUID id, UUID organizerId, String reason) {
        String sql = "UPDATE events SET status = 'ARCHIVED', cancel_reason = ? "
                + "WHERE id = ? AND organizer_id = ? AND status = 'PUBLISHED'";
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, reason);
            statement.setObject(2, id);
            statement.setObject(3, organizerId);
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new IllegalStateException("Не удалось отменить событие.", e);
        }
    }

    @Override
    protected int bindDetails(PreparedStatement statement, int first, EventListing.Details details) throws SQLException {
        statement.setString(first, details.title());
        statement.setString(first + 1, details.description());
        statement.setString(first + 2, details.category());
        statement.setString(first + 3, details.location());
        statement.setObject(first + 4, details.startsAt());
        statement.setObject(first + 5, details.endsAt());
        statement.setBigDecimal(first + 6, details.price());
        if (details.capacity() == null) {
            statement.setNull(first + 7, Types.INTEGER);
        } else {
            statement.setInt(first + 7, details.capacity());
        }
        return first + 8;
    }

    @Override
    protected EventListing read(ResultSet result) throws SQLException {
        var details = new EventListing.Details(result.getString("title"), result.getString("description"),
                result.getString("category"), result.getString("location"),
                result.getObject("starts_at", OffsetDateTime.class),
                result.getObject("ends_at", OffsetDateTime.class), result.getBigDecimal("price"),
                result.getObject("capacity", Integer.class));
        return new EventListing(result.getObject("id", UUID.class), result.getObject("organizer_id", UUID.class),
                details, ListingStatus.valueOf(result.getString("status")),
                result.getObject("created_at", OffsetDateTime.class), result.getString("hidden_reason"),
                result.getString("cancel_reason"));
    }
}
