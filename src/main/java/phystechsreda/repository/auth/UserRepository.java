package phystechsreda.repository.auth;

import phystechsreda.exception.AuthException;

import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.auth.StoredUser;

public interface UserRepository {
    Optional<StoredUser> findByEmail(String normalizedEmail);

    Optional<StoredUser> findByPhone(String normalizedPhone);

    Optional<StoredUser> findById(UUID id);

    StoredUser insert(StoredUser user) throws AuthException;

    void block(UUID userId, UUID moderatorId, String reason);

    void unblock(UUID userId);
}
