package phystechsreda.model;

public enum AccountStatus {
    NORMAL("Активен"),
    RESTRICTED("Ограничен"),
    BLOCKED("Заблокирован");

    private final String displayName;

    AccountStatus(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}