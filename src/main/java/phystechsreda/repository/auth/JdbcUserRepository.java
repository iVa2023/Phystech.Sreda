package phystechsreda.repository.auth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

import phystechsreda.exception.AuthException;
import phystechsreda.model.auth.School;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.repository.common.Database;

public class JdbcUserRepository implements UserRepository {
    private static final String UNIQUE_VIOLATION = "23505";

    private final DataSource source;

    public JdbcUserRepository(String url, String user, String password) {
        this(Database.dataSource(url, user, password));
    }

    public JdbcUserRepository(DataSource source) {
        this.source = Objects.requireNonNull(source);
    }

    @Override
    public Optional<StoredUser> findByEmail(String normalizedEmail) {
        if (normalizedEmail == null) {
            throw new IllegalArgumentException("email is null");
        }
        return findOne("SELECT * FROM users WHERE email = ?", normalizedEmail);
    }

    @Override
    public Optional<StoredUser> findByPhone(String normalizedPhone) {
        if (normalizedPhone == null) {
            throw new IllegalArgumentException("phone is null");
        }
        return findOne("SELECT * FROM users WHERE phone = ?", normalizedPhone);
    }

    @Override
    public Optional<StoredUser> findById(UUID id) {
        if (id == null) {
            throw new IllegalArgumentException("id is null");
        }
        return findOne("SELECT * FROM users WHERE id = ?", id);
    }

    @Override
    public List<User> findAll() {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT * FROM users ORDER BY email");
             ResultSet rs = statement.executeQuery()) {
            boolean unifiedName = hasUnifiedName(connection);
            List<User> all = new ArrayList<>();
            while (rs.next()) {
                all.add(readUser(rs, unifiedName));
            }
            return all;
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }

    @Override
    public StoredUser insert(StoredUser storedUser) throws AuthException {
        if (storedUser == null) {
            throw new IllegalArgumentException("user is null");
        }
        User u = storedUser.user();
        try (Connection connection = source.getConnection()) {
            boolean unifiedName = hasUnifiedName(connection);
            String sql = unifiedName
                    ? "INSERT INTO users (id, email, password_hash, name, phone, school, course, email_verified) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
                    : "INSERT INTO users (id, email, password_hash, first_name, last_name, phone, school, course, email_verified) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setObject(1, u.id());
                statement.setString(2, u.email());
                statement.setString(3, storedUser.passwordHash());
                int next = 4;
                if (unifiedName) {
                    statement.setString(next++, u.name());
                } else {
                    statement.setString(next++, u.firstName());
                    statement.setString(next++, u.lastName());
                }
                statement.setString(next++, u.phone());
                statement.setString(next++, u.school().name());
                statement.setInt(next++, u.course());
                statement.setBoolean(next, u.emailVerified());
                statement.executeUpdate();
            }
            return storedUser;
        } catch (SQLException e) {
            if (UNIQUE_VIOLATION.equals(e.getSQLState())) {
                String message = e.getMessage();
                if (message.contains("users_email_key")) {
                    throw new AuthException(AuthException.Code.EMAIL_TAKEN);
                }
                if (message.contains("users_phone_key")) {
                    throw new AuthException(AuthException.Code.PHONE_TAKEN);
                }
                throw new IllegalArgumentException("id already exists");
            }
            throw new IllegalStateException("database error", e);
        }
    }

    @Override
    public void block(UUID userId, UUID moderatorId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("reason is empty");
        }
        update("UPDATE users SET blocked_at = CURRENT_TIMESTAMP, blocked_by = ?, block_reason = ? WHERE id = ?",
                moderatorId, reason, userId);
    }

    @Override
    public void unblock(UUID userId) {
        update("UPDATE users SET blocked_at = NULL, blocked_by = NULL, block_reason = NULL WHERE id = ?", userId);
    }

    private void update(String sql, Object... values) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setObject(i + 1, values[i]);
            }
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("user not found");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }

    private Optional<StoredUser> findOne(String sql, Object value) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, value);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new StoredUser(readUser(rs, hasUnifiedName(connection)),
                        rs.getString("password_hash")));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }

    private static User readUser(ResultSet rs, boolean unifiedName) throws SQLException {
        UUID id = rs.getObject("id", UUID.class);
        String email = rs.getString("email");
        String phone = rs.getString("phone");
        School school = School.valueOf(rs.getString("school"));
        int course = rs.getInt("course");
        boolean verified = rs.getBoolean("email_verified");
        if (unifiedName) {
            return new User(id, email, rs.getString("name"), phone, school, course, verified,
                    rs.getBoolean("is_moderator"), rs.getString("block_reason"));
        }
        return new User(id, email, rs.getString("first_name"), rs.getString("last_name"),
                phone, school, course, verified);
    }

    private static boolean hasUnifiedName(Connection connection) throws SQLException {
        try (ResultSet columns = connection.getMetaData().getColumns(
                null, connection.getSchema(), "users", "name")) {
            return columns.next();
        }
    }
}
