package phystechsreda.repository.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.moderation.Complaint;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.repository.common.Database;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcComplaintRepositoryTest {
    @Test
    void complaintsAreSavedReadAndResolved() {
        DataSource source = TestDatabase.source();
        User author = TestDatabase.insert(source, TestUsers.user(1));
        User moderator = TestDatabase.insert(source, TestUsers.moderator(2));
        JdbcComplaintRepository complaints = new JdbcComplaintRepository(source);
        UUID listing = UUID.randomUUID();
        Complaint saved = complaints.save(new Complaint(UUID.randomUUID(), ListingKind.EVENT, listing,
                author.id(), "Опасно", OffsetDateTime.now()));

        List<Complaint> open = complaints.findOpen();
        complaints.resolve(listing, moderator.id(), "Жалоба отклонена");

        assertEquals(1, open.size());
        assertEquals(saved.id(), open.getFirst().id());
        assertEquals(ListingKind.EVENT, open.getFirst().kind());
        assertEquals("Опасно", open.getFirst().reason());
        assertTrue(complaints.findOpen().isEmpty());
    }

    @Test
    void databaseErrorsBecomeIllegalState() {
        JdbcComplaintRepository broken = new JdbcComplaintRepository(
                Database.dataSource("jdbc:postgresql://localhost:1/none", "none", "none"));
        Complaint complaint = new Complaint(UUID.randomUUID(), ListingKind.TASK, UUID.randomUUID(),
                UUID.randomUUID(), "Спам", OffsetDateTime.now());

        assertThrows(IllegalStateException.class, () -> broken.save(complaint));
        assertThrows(IllegalStateException.class, broken::findOpen);
        assertThrows(IllegalStateException.class, () -> broken.resolve(UUID.randomUUID(), UUID.randomUUID(), "x"));
    }
}
