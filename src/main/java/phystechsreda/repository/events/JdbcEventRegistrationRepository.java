package phystechsreda.repository.events;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;

public final class JdbcEventRegistrationRepository implements EventRegistrationRepository {
    private final DataSource source;

    public JdbcEventRegistrationRepository(DataSource source) {
        this.source = Objects.requireNonNull(source);
    }

    @Override
    public boolean add(UUID eventId, UUID userId) {
        return change("INSERT INTO event_registrations (event_id, user_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                eventId, userId);
    }

    @Override
    public boolean remove(UUID eventId, UUID userId) {
        return change("DELETE FROM event_registrations WHERE event_id = ? AND user_id = ?", eventId, userId);
    }

    @Override
    public List<UUID> findUsers(UUID eventId) {
        return find("SELECT user_id FROM event_registrations WHERE event_id = ? ORDER BY created_at, user_id",
                eventId);
    }

    @Override
    public List<UUID> findEvents(UUID userId) {
        return find("SELECT event_id FROM event_registrations WHERE user_id = ? ORDER BY created_at, event_id",
                userId);
    }

    private boolean change(String sql, UUID eventId, UUID userId) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, eventId);
            statement.setObject(2, userId);
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }

    private List<UUID> find(String sql, UUID id) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet result = statement.executeQuery()) {
                List<UUID> ids = new ArrayList<>();
                while (result.next()) {
                    ids.add(result.getObject(1, UUID.class));
                }
                return ids;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }
}
