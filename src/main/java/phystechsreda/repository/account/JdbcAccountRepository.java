package phystechsreda.repository.account;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import phystechsreda.model.account.AccountProfile;

public final class JdbcAccountRepository implements AccountRepository {
    private final DataSource source;
    private final ObjectMapper json = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public JdbcAccountRepository(DataSource source) {
        this.source = Objects.requireNonNull(source);
    }

    @Override
    public Optional<AccountProfile> findByUserId(UUID userId) {
        if (userId == null) {
            throw new IllegalArgumentException("userId is null");
        }
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT profile FROM users WHERE id = ?")) {
            statement.setObject(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next() || result.getString("profile") == null) {
                    return Optional.empty();
                }
                return Optional.of(json.readValue(result.getString("profile"), AccountProfile.class));
            }
        } catch (SQLException | JsonProcessingException e) {
            throw new IllegalStateException("Не удалось прочитать профиль.", e);
        }
    }

    @Override
    public AccountProfile save(AccountProfile profile) {
        if (profile == null) {
            throw new IllegalArgumentException("profile is null");
        }
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE users SET profile = ?::jsonb WHERE id = ?")) {
            statement.setString(1, json.writeValueAsString(profile));
            statement.setObject(2, profile.userId());
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("Пользователь не найден.");
            }
            return profile;
        } catch (SQLException | JsonProcessingException e) {
            throw new IllegalStateException("Не удалось сохранить профиль.", e);
        }
    }
}
