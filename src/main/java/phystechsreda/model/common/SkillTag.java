package phystechsreda.model.common;

public enum SkillTag {
    JAVA("Java"),
    PYTHON("Python"),
    CPP("C++"),
    MATH_TUTORING("Математика"),
    PHYSICS_TUTORING("Физика"),
    DESIGN_SVG("Дизайн"),
    ELECTRONICS_REPAIR("Ремонт электроники"),
    PHOTOGRAPHY("Фотография"),
    MOVING_HELP("Помощь с переездом"),
    PRINTING_3D("3D-печать");

    private final String displayName;

    SkillTag(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
