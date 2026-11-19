package phystechsreda.model.tasks;

public enum TaskCategory {
    STUDY("Учёба"),
    PROGRAMMING("Программирование"),
    REPAIR("Ремонт и техника"),
    HOUSEHOLD("Быт и переезд"),
    PHOTO_DESIGN("Фото и дизайн"),
    SPORT("Спорт и досуг"),
    OTHER("Другое");

    private final String title;

    TaskCategory(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
