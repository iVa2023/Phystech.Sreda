package phystechsreda.repository;

import phystechsreda.exception.AuthException;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import phystechsreda.model.StoredUser;

public class InMemoryUserRepository implements UserRepository {
    private final Map<String, StoredUser> users = new HashMap<>();

    @Override
    public synchronized Optional<StoredUser> findByLogin(String normalizedLogin) {
        if (normalizedLogin == null) {
            throw new IllegalArgumentException("login is null");
        }
        return Optional.ofNullable(users.get(normalizedLogin));
    }

    @Override
    public synchronized StoredUser insert(StoredUser user) throws AuthException {
        if (user == null) {
            throw new IllegalArgumentException("user is null");
        }
        String login = user.user().login();
        if (users.containsKey(login)) {
            throw new AuthException(AuthException.Code.LOGIN_TAKEN);
        }
        for (StoredUser existing : users.values()) {
            if (existing.user().id().equals(user.user().id())) {
                throw new IllegalArgumentException("id already exists");
            }
        }
        users.put(login, user);
        return user;
    }
}
