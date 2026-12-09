package phystechsreda.model.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RegistrationDataTest {

    @Test
    void keepsAllFields() {
        RegistrationData data = new RegistrationData("ivan@phystech.edu", "password1", "Иван", "Петров",
                "+79001234567", School.FRKT, 4);

        assertEquals("ivan@phystech.edu", data.email());
        assertEquals("password1", data.password());
        assertEquals("Иван", data.firstName());
        assertEquals("Петров", data.lastName());
        assertEquals("+79001234567", data.phone());
        assertEquals(School.FRKT, data.school());
        assertEquals(4, data.course());
    }
}
