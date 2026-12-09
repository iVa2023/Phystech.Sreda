package phystechsreda.model.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SchoolTest {

    @Test
    void thereAreThirteenSchools() {
        assertEquals(13, School.values().length);
    }

    @Test
    void titleIsShortRussianName() {
        assertEquals("ФПМИ", School.FPMI.title());
        assertEquals("ПИШ ФАЛТ", School.PISH_FALT.title());
    }
}
