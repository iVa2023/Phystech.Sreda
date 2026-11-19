package phystechsreda.model.account;

public enum UserRole {
    STUDENT("Студент / Обычный пользователь"),
    EVENT_ORGANIZER("Организатор мероприятий"),
    CO_ORGANIZER("Соорганизатор"),
    DORM_ADMIN("Администратор общежития"),
    MODERATOR("Модератор платформы");

    private final String displayName;

    UserRole(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}