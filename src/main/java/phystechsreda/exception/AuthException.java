package phystechsreda.exception;

public class AuthException extends RuntimeException {

    public enum Code {
        INVALID_EMAIL,
        INVALID_PASSWORD,
        INVALID_NAME,
        INVALID_PHONE,
        INVALID_SCHOOL,
        INVALID_COURSE,
        EMAIL_TAKEN,
        PHONE_TAKEN,
        INVALID_CREDENTIALS,
        ACCOUNT_BLOCKED
    }

    private final Code code;

    public AuthException(Code code) {
        super(getMessageForCode(code));
        this.code = code;
    }

    public AuthException(Code code, String details) {
        super(getMessageForCode(code) + " " + details);
        this.code = code;
    }

    public Code code() {
        return this.code;
    }

    private static String getMessageForCode(Code code) {
        if (code == null) {
            throw new IllegalArgumentException("Code cannot be null");
        }
        return switch (code) {
            case INVALID_EMAIL -> "Почта должна быть в домене @phystech.edu";
            case INVALID_PASSWORD -> "Пароль должен быть от 8 до 128 символов";
            case INVALID_NAME -> "Имя и фамилия: только буквы и дефис, до 50 символов";
            case INVALID_PHONE -> "Телефон должен быть в формате +7XXXXXXXXXX";
            case INVALID_SCHOOL -> "Выберите физтех-школу из списка";
            case INVALID_COURSE -> "Курс должен быть числом от 1 до 6";
            case EMAIL_TAKEN -> "Эта почта уже зарегистрирована";
            case PHONE_TAKEN -> "Этот телефон уже зарегистрирован";
            case INVALID_CREDENTIALS -> "Неверная почта или пароль";
            case ACCOUNT_BLOCKED -> "Аккаунт заблокирован модератором. Причина:";
        };
    }
}
