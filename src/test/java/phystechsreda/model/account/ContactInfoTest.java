package phystechsreda.model.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ContactInfoTest {

    @Test
    void nullValuesBecomeEmpty() {
        ContactInfo contacts = new ContactInfo(null, null);

        assertEquals("", contacts.telegramHandle());
        assertEquals("", contacts.phoneNumber());
    }

    @Test
    void valuesAreStripped() {
        ContactInfo contacts = new ContactInfo(" @ivan ", " +79001234567 ");

        assertEquals("@ivan", contacts.telegramHandle());
        assertEquals("+79001234567", contacts.phoneNumber());
    }

    @Test
    void telegramIsEnoughForDeals() {
        assertTrue(new ContactInfo("@ivan", "").isCompleteForDeals());
    }

    @Test
    void phoneIsEnoughForDeals() {
        assertTrue(new ContactInfo("", "+79001234567").isCompleteForDeals());
    }

    @Test
    void emptyContactsAreNotEnoughForDeals() {
        assertFalse(new ContactInfo("", "").isCompleteForDeals());
    }
}
