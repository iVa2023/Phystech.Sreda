package phystechsreda.repository.notifications;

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
import phystechsreda.model.notifications.Notification;

public class JdbcNotificationRepository implements NotificationRepository {
    private final DataSource source;

    public JdbcNotificationRepository(DataSource source) {
        this.source = Objects.requireNonNull(source);
    }

    @Override
    public void add(UUID userId, String text) {
        update("INSERT INTO notifications (user_id, text) VALUES (?, ?)", userId, text);
    }

    @Override
    public List<Notification> findByUser(UUID userId) {
        String sql = "SELECT * FROM notifications WHERE user_id = ? ORDER BY created_at DESC, id";
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                List<Notification> found = new ArrayList<>();
                while (result.next()) {
                    found.add(new Notification(result.getObject("id", UUID.class),
                            result.getObject("user_id", UUID.class), result.getString("text"),
                            result.getObject("created_at", OffsetDateTime.class), result.getBoolean("read")));
                }
                return found;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }

    @Override
    public int countUnread(UUID userId) {
        String sql = "SELECT count(*) FROM notifications WHERE user_id = ? AND NOT read";
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getInt(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }

    @Override
    public void markAllRead(UUID userId) {
        update("UPDATE notifications SET read = TRUE WHERE user_id = ? AND NOT read", userId);
    }

    private void update(String sql, Object... values) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setObject(i + 1, values[i]);
            }
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }
}
