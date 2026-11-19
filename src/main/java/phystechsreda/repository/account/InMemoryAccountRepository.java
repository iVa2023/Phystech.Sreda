package phystechsreda.repository.account;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.account.AccountProfile;

public class InMemoryAccountRepository implements AccountRepository {
    private final Map<UUID, AccountProfile> profiles = new HashMap<>();

    @Override
    public synchronized Optional<AccountProfile> findByUserId(UUID userId) {
        if (userId == null) {
            throw new IllegalArgumentException("userId is null");
        }
        return Optional.ofNullable(profiles.get(userId));
    }

    @Override
    public synchronized AccountProfile save(AccountProfile profile) {
        if (profile == null) {
            throw new IllegalArgumentException("profile is null");
        }
        profiles.put(profile.userId(), profile);
        return profile;
    }
}