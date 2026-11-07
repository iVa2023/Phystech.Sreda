package phystechsreda.repository;

import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.AccountProfile;

public interface AccountRepository {
    Optional<AccountProfile> findByUserId(UUID userId);

    AccountProfile save(AccountProfile profile);
}