package phystechsreda.repository.events;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.UUID;
import javax.sql.DataSource;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.repository.common.JdbcListingRepository;
import phystechsreda.repository.common.PublishableListingRepository;

public final class JdbcEventsRepository
        extends JdbcListingRepository<EventListing, EventListing.Details>
        implements PublishableListingRepository<EventListing, EventListing.Details> {
    public JdbcEventsRepository(DataSource source) {
        super(source, "events", "organizer_id", "title, description, category, location, starts_at, ends_at, price",
                "?, ?, ?, ?, ?, ?, ?", "status = 'PUBLISHED'", "status <> 'ARCHIVED'", "ARCHIVED", "");
    }

    @Override
    public boolean publish(UUID id, UUID organizerId) {
        return changeStatus(id, organizerId, "PUBLISHED", "status = 'DRAFT'");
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
        return first + 7;
    }

    @Override
    protected EventListing read(ResultSet result) throws SQLException {
        var details = new EventListing.Details(result.getString("title"), result.getString("description"),
                result.getString("category"), result.getString("location"),
                result.getObject("starts_at", OffsetDateTime.class),
                result.getObject("ends_at", OffsetDateTime.class), result.getBigDecimal("price"));
        return new EventListing(result.getObject("id", UUID.class), result.getObject("organizer_id", UUID.class),
                details, ListingStatus.valueOf(result.getString("status")),
                result.getObject("created_at", OffsetDateTime.class), result.getString("hidden_reason"));
    }
}
