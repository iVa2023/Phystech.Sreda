package phystechsreda.repository.account;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;

public final class JdbcDealConfirmationChecker implements DealConfirmationChecker {
    private static final String PARTICIPANTS = """
            status = 'COMPLETED' AND
            ((customer_id = ? AND assignee_id = ?) OR (assignee_id = ? AND customer_id = ?))
            """;

    private final DataSource source;

    public JdbcDealConfirmationChecker(DataSource source) {
        this.source = Objects.requireNonNull(source);
    }

    @Override
    public boolean hasConfirmedDealBetween(UUID firstUserId, UUID secondUserId) {
        return exists(null, firstUserId, secondUserId);
    }

    @Override
    public boolean hasConfirmedDeal(UUID dealId, UUID firstUserId, UUID secondUserId) {
        return exists(Objects.requireNonNull(dealId), firstUserId, secondUserId);
    }

    private boolean exists(UUID dealId, UUID firstUserId, UUID secondUserId) {
        String sql = "SELECT EXISTS (SELECT 1 FROM tasks WHERE " + PARTICIPANTS
                + (dealId == null ? ")" : " AND id = ?)");
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, firstUserId);
            statement.setObject(2, secondUserId);
            statement.setObject(3, firstUserId);
            statement.setObject(4, secondUserId);
            if (dealId != null) {
                statement.setObject(5, dealId);
            }
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getBoolean(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Не удалось проверить завершённые задания.", e);
        }
    }
}
