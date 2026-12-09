package phystechsreda.model.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DormLocationTest {

    @Test
    void nullValuesBecomeEmpty() {
        DormLocation location = new DormLocation(null, null);

        assertEquals("", location.buildingOrBlock());
        assertEquals("", location.roomNumber());
    }

    @Test
    void valuesAreStripped() {
        DormLocation location = new DormLocation(" Корпус 6 ", " 412 ");

        assertEquals("Корпус 6", location.buildingOrBlock());
        assertEquals("412", location.roomNumber());
    }

    @Test
    void buildingAndRoomMakeLocationSpecified() {
        assertTrue(new DormLocation("Корпус 6", "412").isSpecified());
    }

    @Test
    void buildingWithoutRoomIsNotSpecified() {
        assertFalse(new DormLocation("Корпус 6", "").isSpecified());
    }

    @Test
    void roomWithoutBuildingIsNotSpecified() {
        assertFalse(new DormLocation("", "412").isSpecified());
    }
}
