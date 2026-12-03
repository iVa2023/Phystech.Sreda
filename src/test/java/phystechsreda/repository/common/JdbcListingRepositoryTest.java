package phystechsreda.repository.common;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import phystechsreda.repository.tasks.JdbcTasksRepository;
import phystechsreda.support.TestUsers;

class JdbcListingRepositoryTest {
    private final JdbcTasksRepository repository = new JdbcTasksRepository(
            Database.dataSource("jdbc:postgresql://localhost:1/sreda", "sreda", "sreda"));

    @Test
    void repositoryRequiresDataSource() {
        assertThrows(NullPointerException.class, () -> new JdbcTasksRepository(null));
    }

    @Test
    void searchFailsWhenDatabaseIsDown() {
        assertThrows(IllegalStateException.class, () -> repository.findHidden());
    }

    @Test
    void hidingFailsWhenDatabaseIsDown() {
        assertThrows(IllegalStateException.class, () -> repository.hide(TestUsers.id(1), "Спам"));
    }

    @Test
    void withdrawFailsWhenDatabaseIsDown() {
        assertThrows(IllegalStateException.class, () -> repository.withdraw(TestUsers.id(1), TestUsers.id(2)));
    }
}
