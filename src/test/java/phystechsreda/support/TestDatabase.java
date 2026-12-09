package phystechsreda.support;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Assumptions;
import phystechsreda.model.auth.User;
import phystechsreda.repository.auth.JdbcUserRepository;
import phystechsreda.repository.common.Database;

public final class TestDatabase {
    private static final String DEFAULT_URL = "jdbc:postgresql://localhost:5433/sreda_test";

    private TestDatabase() {
    }

    public static DataSource source() {
        String url = System.getenv("TEST_DB_URL") == null ? DEFAULT_URL : System.getenv("TEST_DB_URL");
        DataSource source = Database.dataSource(url, "sreda", "sreda");
        try (Connection connection = source.getConnection()) {
            connection.createStatement().execute(
                    "TRUNCATE notifications, event_registrations, complaints, reviews, tasks, events, goods, users CASCADE");
        } catch (SQLException e) {
            Assumptions.assumeTrue(false, "Тестовая база не запущена: docker compose --profile test up -d");
        }
        return source;
    }

    public static User insert(DataSource source, User user) {
        new JdbcUserRepository(source).insert(TestUsers.stored(user));
        if (user.moderator()) {
            execute(source, "UPDATE users SET is_moderator = TRUE WHERE id = ?", user);
        }
        return user;
    }

    private static void execute(DataSource source, String sql, User user) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, user.id());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
