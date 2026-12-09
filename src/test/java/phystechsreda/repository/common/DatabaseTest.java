package phystechsreda.repository.common;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class DatabaseTest {
    @Test
    void dataSourceIsCreatedFromSettings() {
        assertNotNull(Database.dataSource("jdbc:postgresql://localhost:5432/sreda", "sreda", "sreda"));
    }

    @Test
    void dataSourceRequiresUrl() {
        assertThrows(IllegalArgumentException.class, () -> Database.dataSource(null, "sreda", "sreda"));
    }

    @Test
    void dataSourceRequiresPassword() {
        assertThrows(IllegalArgumentException.class,
                () -> Database.dataSource("jdbc:postgresql://localhost:5432/sreda", "sreda", null));
    }
}
