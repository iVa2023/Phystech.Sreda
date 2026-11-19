package phystechsreda.repository.account;

import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.account.AccountProfile;

public interface AccountRepository {
    Optional<AccountProfile> findByUserId(UUID userId);

    AccountProfile save(AccountProfile profile);
}