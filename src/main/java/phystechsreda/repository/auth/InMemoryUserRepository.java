package phystechsreda.repository.auth;

import phystechsreda.exception.AuthException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;

public class InMemoryUserRepository implements UserRepository {
    private final Map<String, StoredUser> usersByEmail = new HashMap<>();
    private final Map<String, StoredUser> usersByPhone = new HashMap<>();

    @Override
    public synchronized Optional<StoredUser> findByEmail(String normalizedEmail) {
        if (normalizedEmail == null) {
            throw new IllegalArgumentException("email is null");
        }
        return Optional.ofNullable(usersByEmail.get(normalizedEmail));
    }

    @Override
    public synchronized Optional<StoredUser> findByPhone(String normalizedPhone) {
        if (normalizedPhone == null) {
            throw new IllegalArgumentException("phone is null");
        }
        return Optional.ofNullable(usersByPhone.get(normalizedPhone));
    }

    @Override
    public synchronized Optional<StoredUser> findById(UUID id) {
        if (id == null) {
            throw new IllegalArgumentException("id is null");
        }
        for (StoredUser user : usersByEmail.values()) {
            if (user.user().id().equals(id)) {
                return Optional.of(user);
            }
        }
        return Optional.empty();
    }

    @Override
    public synchronized List<User> findAll() {
        List<User> all = new ArrayList<>();
        for (StoredUser user : usersByEmail.values()) {
            all.add(user.user());
        }
        all.sort(Comparator.comparing(User::email));
        return all;
    }

    @Override
    public synchronized StoredUser insert(StoredUser user) throws AuthException {
        if (user == null) {
            throw new IllegalArgumentException("user is null");
        }
        String email = user.user().email();
        String phone = user.user().phone();
        if (usersByEmail.containsKey(email)) {
            throw new AuthException(AuthException.Code.EMAIL_TAKEN);
        }
        if (usersByPhone.containsKey(phone)) {
            throw new AuthException(AuthException.Code.PHONE_TAKEN);
        }
        for (StoredUser existing : usersByEmail.values()) {
            if (existing.user().id().equals(user.user().id())) {
                throw new IllegalArgumentException("id already exists");
            }
        }
        usersByEmail.put(email, user);
        usersByPhone.put(phone, user);
        return user;
    }

    @Override
    public synchronized void block(UUID userId, UUID moderatorId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("reason is empty");
        }
        changeBlockReason(userId, reason);
    }

    @Override
    public synchronized void unblock(UUID userId) {
        changeBlockReason(userId, null);
    }

    private void changeBlockReason(UUID userId, String reason) {
        StoredUser stored = findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("user not found"));
        StoredUser changed = new StoredUser(stored.user().withBlockReason(reason), stored.passwordHash());
        usersByEmail.put(changed.user().email(), changed);
        usersByPhone.put(changed.user().phone(), changed);
    }
}
