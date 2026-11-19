package phystechsreda.repository;

import phystechsreda.exception.AuthException;

import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.StoredUser;

public interface UserRepository {
    Optional<StoredUser> findByEmail(String normalizedEmail);

    Optional<StoredUser> findByPhone(String normalizedPhone);

    Optional<StoredUser> findById(UUID id);

    StoredUser insert(StoredUser user) throws AuthException;
}
