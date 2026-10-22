package phystechsreda.repository;

import phystechsreda.exception.AuthException;

import java.util.Optional;
import phystechsreda.model.StoredUser;

public interface UserRepository {
    Optional<StoredUser> findByLogin(String normalizedLogin);

    StoredUser insert(StoredUser user) throws AuthException;
}
