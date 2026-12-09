package phystechsreda.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class AuthExceptionTest {

    @Test
    void messageDependsOnCode() {
        AuthException error = new AuthException(AuthException.Code.INVALID_CREDENTIALS);

        assertEquals("Неверная почта или пароль", error.getMessage());
    }

    @Test
    void codeIsKept() {
        AuthException error = new AuthException(AuthException.Code.EMAIL_TAKEN);

        assertEquals(AuthException.Code.EMAIL_TAKEN, error.code());
    }

    @Test
    void detailsAreAddedToMessage() {
        AuthException error = new AuthException(AuthException.Code.ACCOUNT_BLOCKED, "Спам");

        assertEquals("Аккаунт заблокирован модератором. Причина: Спам", error.getMessage());
        assertEquals(AuthException.Code.ACCOUNT_BLOCKED, error.code());
    }

    @Test
    void everyCodeHasMessage() {
        for (AuthException.Code code : AuthException.Code.values()) {
            assertFalse(new AuthException(code).getMessage().isBlank());
        }
    }

    @Test
    void validationMessagesAreInRussian() {
        assertEquals("Почта должна быть в домене @phystech.edu",
                new AuthException(AuthException.Code.INVALID_EMAIL).getMessage());
        assertEquals("Пароль должен быть от 8 до 128 символов",
                new AuthException(AuthException.Code.INVALID_PASSWORD).getMessage());
        assertEquals("Телефон должен быть в формате +7XXXXXXXXXX",
                new AuthException(AuthException.Code.INVALID_PHONE).getMessage());
        assertEquals("Этот телефон уже зарегистрирован",
                new AuthException(AuthException.Code.PHONE_TAKEN).getMessage());
    }

    @Test
    void nullCodeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AuthException(null));
    }
}
