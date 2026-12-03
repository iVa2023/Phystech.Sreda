package phystechsreda.repository.tasks;

import java.sql.Array;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.UUID;
import javax.sql.DataSource;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.common.JdbcListingRepository;

public final class JdbcTasksRepository extends JdbcListingRepository<TaskListing, TaskListing.Details> {
    private static final String OPEN_STATES = "status IN ('OPEN', 'REOPENED')";

    public JdbcTasksRepository(DataSource source) {
        super(source, "tasks", "customer_id",
                "title, description, category, deadline_at, room, required_skills, "
                        + "min_rating, reward_kind, price, barter_description",
                "?, ?, ?, ?, ?, ?, ?, CAST(? AS task_reward_kind), ?, ?",
                OPEN_STATES, OPEN_STATES, "CANCELLED", ", assignee_id");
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
            return new TaskListing(result.getObject("id", UUID.class), result.getObject("customer_id", UUID.class),
                    result.getObject("assignee_id", UUID.class), details,
                    TaskListing.Status.valueOf(result.getString("status")),
                    result.getObject("created_at", OffsetDateTime.class), result.getString("hidden_reason"));
        } finally {
            skills.free();
        }
    }
}
