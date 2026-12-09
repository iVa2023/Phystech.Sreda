package phystechsreda.repository.auth;

import phystechsreda.exception.AuthException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;

public interface UserRepository {
    Optional<StoredUser> findByEmail(String normalizedEmail);

    Optional<StoredUser> findByPhone(String normalizedPhone);

    Optional<StoredUser> findById(UUID id);

    List<User> findAll();

    StoredUser insert(StoredUser user) throws AuthException;

    void block(UUID userId, UUID moderatorId, String reason);

    void unblock(UUID userId);
}
