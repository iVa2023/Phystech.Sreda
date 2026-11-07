package phystechsreda.repository;

import phystechsreda.exception.AuthException;

import java.util.Optional;
import phystechsreda.model.StoredUser;

public interface UserRepository {
    Optional<StoredUser> findByEmail(String normalizedEmail);

    Optional<StoredUser> findByPhone(String normalizedPhone);

    StoredUser insert(StoredUser user) throws AuthException;
}
