package phystechsreda.model.moderation;

public enum ListingKind {
    TASK("Задание"),
    GOOD("Вещь"),
    EVENT("Событие");

    private final String title;

    ListingKind(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
