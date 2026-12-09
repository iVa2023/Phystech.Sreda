package phystechsreda.repository.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;

class InMemoryAccountRepositoryTest {
    private final InMemoryAccountRepository repository = new InMemoryAccountRepository();
    private final UUID id = UUID.randomUUID();

    @Test
    void savedProfileIsFound() {
        AccountProfile profile = AccountProfile.createDefault(id);

        repository.save(profile);

        assertEquals(profile, repository.findByUserId(id).orElseThrow());
    }

    @Test
    void saveReplacesOldProfile() {
        repository.save(AccountProfile.createDefault(id));

        repository.save(AccountProfile.createDefault(id).withFullName("Иван Петров"));

        assertEquals("Иван Петров", repository.findByUserId(id).orElseThrow().fullName());
    }

    @Test
    void unknownProfileIsNotFound() {
        assertTrue(repository.findByUserId(id).isEmpty());
    }

    @Test
    void nullArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> repository.findByUserId(null));
        assertThrows(IllegalArgumentException.class, () -> repository.save(null));
    }
}
