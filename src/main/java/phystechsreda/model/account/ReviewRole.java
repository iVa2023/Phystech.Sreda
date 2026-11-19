package phystechsreda.model.account;

public enum ReviewRole {
    CUSTOMER("Заказчик"),
    PERFORMER("Исполнитель"),
    EVENT_ORGANIZER("Организатор мероприятий"),
    ITEM_OWNER_RENTER("Арендодатель / Арендатор");

    private final String displayName;

    ReviewRole(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}