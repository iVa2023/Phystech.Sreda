package phystechsreda.repository;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

import phystechsreda.exception.AuthException;
import phystechsreda.model.School;
import phystechsreda.model.StoredUser;
import phystechsreda.model.User;

public class JdbcUserRepository implements UserRepository {
    private static final String UNIQUE_VIOLATION = "23505";

    private final String url;
    private final String user;
    private final String password;

    public JdbcUserRepository(String url, String user, String password) {
        if (url == null || user == null || password == null) {
            throw new IllegalArgumentException("connection settings are null");
        }
        this.url = url;
        this.user = user;
        this.password = password;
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
    public StoredUser insert(StoredUser storedUser) throws AuthException {
        if (storedUser == null) {
            throw new IllegalArgumentException("user is null");
        }
        String sql = "INSERT INTO users (id, email, password_hash, first_name, last_name, phone, school, course, email_verified) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        User u = storedUser.user();
        try (Connection connection = DriverManager.getConnection(url, user, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, u.id());
            statement.setString(2, u.email());
            statement.setString(3, storedUser.passwordHash());
            statement.setString(4, u.firstName());
            statement.setString(5, u.lastName());
            statement.setString(6, u.phone());
            statement.setString(7, u.school().name());
            statement.setInt(8, u.course());
            statement.setBoolean(9, u.emailVerified());
            statement.executeUpdate();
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

    private Optional<StoredUser> findOne(String sql, String value) {
        try (Connection connection = DriverManager.getConnection(url, user, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, value);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                User u = new User(
                        rs.getObject("id", UUID.class),
                        rs.getString("email"),
                        rs.getString("first_name"),
                        rs.getString("last_name"),
                        rs.getString("phone"),
                        School.valueOf(rs.getString("school")),
                        rs.getInt("course"),
                        rs.getBoolean("email_verified"));
                return Optional.of(new StoredUser(u, rs.getString("password_hash")));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("database error", e);
        }
    }
}
