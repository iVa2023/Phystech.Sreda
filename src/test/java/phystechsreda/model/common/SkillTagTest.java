package phystechsreda.model.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SkillTagTest {

    @Test
    void displayNameIsReadable() {
        assertEquals("C++", SkillTag.CPP.displayName());
        assertEquals("Математика", SkillTag.MATH_TUTORING.displayName());
        assertEquals("3D-печать", SkillTag.PRINTING_3D.displayName());
    }

    @Test
    void thereAreTenSkills() {
        assertEquals(10, SkillTag.values().length);
    }
}
