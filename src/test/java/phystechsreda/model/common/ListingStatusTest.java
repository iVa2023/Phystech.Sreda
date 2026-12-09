package phystechsreda.model.common;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ListingStatusTest {

    @Test
    void statusesGoInLifeOrder() {
        ListingStatus[] expected = {ListingStatus.DRAFT, ListingStatus.PUBLISHED, ListingStatus.ARCHIVED};

        assertArrayEquals(expected, ListingStatus.values());
    }

    @Test
    void statusIsFoundByName() {
        assertEquals(ListingStatus.PUBLISHED, ListingStatus.valueOf("PUBLISHED"));
    }
}
