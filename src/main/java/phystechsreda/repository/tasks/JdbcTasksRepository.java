package phystechsreda.repository.tasks;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.common.JdbcListingRepository;

public final class JdbcTasksRepository extends JdbcListingRepository<TaskListing, TaskListing.Details>
        implements TaskRepository {
    private static final String OPEN_STATES = "status IN ('OPEN', 'REOPENED')";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final DataSource source;

    public JdbcTasksRepository(DataSource source) {
        super(source, "tasks", "customer_id",
                "title, description, category, deadline_at, room, required_skills, "
                        + "min_rating, reward_kind, price, barter_description",
                "?, ?, ?, ?, ?, ?, ?, CAST(? AS task_reward_kind), ?, ?",
                OPEN_STATES, OPEN_STATES, "CANCELLED",
                ", assignee_id, applications, invitations, submitted_at, dispute_opened_by, dispute_reason");
        this.source = source;
    }

    @Override
    public List<TaskListing> findByExecutor(UUID userId) {
        String sql = "SELECT * FROM tasks WHERE assignee_id = ? "
                + "OR applications @> jsonb_build_array(jsonb_build_object('userId', CAST(? AS text))) "
                + "OR invitations @> jsonb_build_array(CAST(? AS text)) "
                + "ORDER BY created_at DESC, id DESC";
        return findTasks(sql, userId, userId.toString(), userId.toString());
    }

    @Override
    public List<TaskListing> findByStatus(TaskListing.Status status) {
        return findTasks("SELECT * FROM tasks WHERE status = CAST(? AS task_status) ORDER BY created_at DESC, id DESC",
                status.name());
    }

    @Override
    public boolean saveApplications(UUID taskId, List<TaskListing.Application> applications) {
        return execute("UPDATE tasks SET applications = CAST(? AS jsonb) WHERE id = ?", toJson(applications), taskId);
    }

    @Override
    public boolean saveInvitations(UUID taskId, List<UUID> invitations) {
        return execute("UPDATE tasks SET invitations = CAST(? AS jsonb) WHERE id = ?", toJson(invitations), taskId);
    }

    @Override
    public boolean changeStatus(UUID taskId, TaskListing.Status from, TaskListing.Status to, UUID assigneeId) {
        String sql = "UPDATE tasks SET status = CAST(? AS task_status), assignee_id = ?, "
                + "dispute_opened_by = NULL, dispute_reason = NULL";
        if (to == TaskListing.Status.IN_REVIEW) {
            sql = sql + ", submitted_at = CURRENT_TIMESTAMP";
        }
        if (to == TaskListing.Status.COMPLETED) {
            sql = sql + ", completed_at = CURRENT_TIMESTAMP";
        }
        sql = sql + " WHERE id = ? AND status = CAST(? AS task_status)";
        return execute(sql, to.name(), assigneeId, taskId, from.name());
    }

    @Override
    public boolean openDispute(UUID taskId, TaskListing.Status from, TaskListing.Dispute dispute) {
        return execute("UPDATE tasks SET status = 'DISPUTED', dispute_opened_by = ?, dispute_reason = ? "
                        + "WHERE id = ? AND status = CAST(? AS task_status)",
                dispute.openedBy(), dispute.reason(), taskId, from.name());
    }

    @Override
    public boolean changeDeadline(UUID taskId, OffsetDateTime deadline) {
        return execute("UPDATE tasks SET deadline_at = ? WHERE id = ?", deadline, taskId);
    }

    @Override
    protected int bindDetails(PreparedStatement statement, int first, TaskListing.Details details) throws SQLException {
        statement.setString(first, details.title());
        statement.setString(first + 1, details.description());
        statement.setString(first + 2, details.category());
        statement.setObject(first + 3, details.deadlineAt());
        statement.setString(first + 4, details.room());
        statement.setArray(first + 5, statement.getConnection()
                .createArrayOf("text", details.requiredSkills().toArray(String[]::new)));
        statement.setBigDecimal(first + 6, details.minRating());
        statement.setString(first + 7, details.rewardKind().name());
        statement.setBigDecimal(first + 8, details.price());
        statement.setString(first + 9, details.barterDescription());
        return first + 10;
    }

    @Override
    protected TaskListing read(ResultSet result) throws SQLException {
        Array skills = result.getArray("required_skills");
        try {
            var details = new TaskListing.Details(result.getString("title"), result.getString("description"),
                    result.getString("category"), result.getObject("deadline_at", OffsetDateTime.class),
                    result.getString("room"), Arrays.asList((String[]) skills.getArray()), result.getBigDecimal("min_rating"),
                    TaskListing.RewardKind.valueOf(result.getString("reward_kind")), result.getBigDecimal("price"),
                    result.getString("barter_description"));
            TaskListing.Application[] applications =
                    JSON.readValue(result.getString("applications"), TaskListing.Application[].class);
            UUID[] invitations = JSON.readValue(result.getString("invitations"), UUID[].class);
            TaskListing.Dispute dispute = null;
            UUID disputeOpenedBy = result.getObject("dispute_opened_by", UUID.class);
            if (disputeOpenedBy != null) {
                dispute = new TaskListing.Dispute(disputeOpenedBy, result.getString("dispute_reason"));
            }
            return new TaskListing(result.getObject("id", UUID.class), result.getObject("customer_id", UUID.class),
                    result.getObject("assignee_id", UUID.class), details,
                    TaskListing.Status.valueOf(result.getString("status")),
                    result.getObject("created_at", OffsetDateTime.class), result.getString("hidden_reason"),
                    Arrays.asList(applications), Arrays.asList(invitations),
                    result.getObject("submitted_at", OffsetDateTime.class), dispute);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Не удалось прочитать отклики на задание.", e);
        } finally {
            skills.free();
        }
    }

    private List<TaskListing> findTasks(String sql, Object... values) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setObject(i + 1, values[i]);
            }
            try (ResultSet result = statement.executeQuery()) {
                List<TaskListing> tasks = new ArrayList<>();
                while (result.next()) {
                    tasks.add(read(result));
                }
                return tasks;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Database error for tasks", e);
        }
    }

    private String toJson(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Не удалось сохранить задание.", e);
        }
    }

    private boolean execute(String sql, Object... values) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setObject(i + 1, values[i]);
            }
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new IllegalStateException("Database error for tasks", e);
        }
    }
}
