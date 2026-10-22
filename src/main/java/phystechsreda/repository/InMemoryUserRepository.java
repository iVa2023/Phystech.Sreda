package phystechsreda.repository;

import phystechsreda.exception.AuthException;

import java.util.Optional;
import phystechsreda.model.StoredUser;

public class InMemoryUserRepository implements UserRepository {
    @Override
    public Optional<StoredUser> findByLogin(String normalizedLogin) {
        throw new UnsupportedOperationException();
    }

    @Override
    public StoredUser insert(StoredUser user) throws AuthException {
        throw new UnsupportedOperationException();
    }
}
