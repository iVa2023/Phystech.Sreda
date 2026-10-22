package phystechsreda.exception;

public class AuthException extends RuntimeException {
    public enum Code {
        INVALID_INPUT,
        LOGIN_TAKEN,
        INVALID_CREDENTIALS
    }

    private final Code code;

    public AuthException(Code code) {
        throw new UnsupportedOperationException();
    }

    public Code code() {
        throw new UnsupportedOperationException();
    }
}
