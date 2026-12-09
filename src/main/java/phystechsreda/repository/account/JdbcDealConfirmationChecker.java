package phystechsreda.repository.account;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;

public final class JdbcDealConfirmationChecker implements DealConfirmationChecker {
    private static final String COMPLETED_TASK = """
            SELECT EXISTS (SELECT 1 FROM tasks WHERE status = 'COMPLETED' AND
            ((customer_id = ? AND assignee_id = ?) OR (assignee_id = ? AND customer_id = ?))
            """;
    private static final String ATTENDED_EVENT = """
            SELECT EXISTS (SELECT 1 FROM events
                JOIN (SELECT user_id, row_number() OVER (ORDER BY created_at, user_id) AS place
                      FROM event_registrations WHERE event_id = ?) AS registration
                    ON registration.user_id = ?
                WHERE events.id = ? AND events.organizer_id = ? AND events.cancel_reason IS NULL
                    AND COALESCE(events.ends_at, events.starts_at) <= CURRENT_TIMESTAMP
                    AND (events.capacity IS NULL OR registration.place <= events.capacity))
            """;

    private final DataSource source;

    public JdbcDealConfirmationChecker(DataSource source) {
        this.source = Objects.requireNonNull(source);
    }

    @Override
    public boolean hasConfirmedDealBetween(UUID firstUserId, UUID secondUserId) {
        return check(COMPLETED_TASK + ")", firstUserId, secondUserId, firstUserId, secondUserId);
    }

    @Override
    public boolean hasConfirmedDeal(UUID dealId, UUID firstUserId, UUID secondUserId) {
        Objects.requireNonNull(dealId);
        return check(COMPLETED_TASK + " AND id = ?)", firstUserId, secondUserId, firstUserId, secondUserId, dealId)
                || check(ATTENDED_EVENT, dealId, firstUserId, dealId, secondUserId);
    }

    private boolean check(String sql, UUID... ids) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < ids.length; i++) {
                statement.setObject(i + 1, ids[i]);
            }
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getBoolean(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Не удалось проверить завершённые задания и события.", e);
        }
    }
}
