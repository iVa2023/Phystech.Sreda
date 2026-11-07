package phystechsreda.exception;

public class AuthException extends RuntimeException {

    public enum Code {
        INVALID_INPUT,
        LOGIN_TAKEN,
        INVALID_CREDENTIALS
    }

    private final Code code;

    public AuthException(Code code) {
        super(getMessageForCode(code));
        this.code = code;
    }

    public Code code() {
        return this.code;
    }

    private static String getMessageForCode(Code code) {
        if (code == null) {
            throw new IllegalArgumentException("Code cannot be null");
        }
        if (code == Code.INVALID_INPUT) {
            return "Проверьте формат логина и длину пароля";
        } else if (code == Code.LOGIN_TAKEN) {
            return "Логин уже занят";
        } else if (code == Code.INVALID_CREDENTIALS) {
            return "Неверный логин или пароль";
        }
        throw new IllegalArgumentException("Unknown error code");
    }
}