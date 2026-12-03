package phystechsreda.service.auth;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StubEmailVerifierTest {

    @Test
    void everyEmailIsConfirmed() {
        assertTrue(new StubEmailVerifier().confirm("ivan@phystech.edu"));
    }

    @Test
    void nullEmailIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new StubEmailVerifier().confirm(null));
    }
}
