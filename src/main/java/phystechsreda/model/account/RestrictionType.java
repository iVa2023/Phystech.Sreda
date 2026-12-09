package phystechsreda.model.account;

public enum RestrictionType {
    CANNOT_PUBLISH("Запрет на публикацию"),
    CANNOT_APPLY("Запрет на отклики и участие в сделках"),
    CANNOT_ORGANIZE_EVENTS("Запрет на организацию мероприятий"),
    CANNOT_LEAVE_REVIEWS("Запрет на публикацию отзывов");

    private final String displayName;

    RestrictionType(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}