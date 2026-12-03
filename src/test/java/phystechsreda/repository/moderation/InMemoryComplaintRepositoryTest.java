package phystechsreda.repository.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.moderation.Complaint;
import phystechsreda.model.moderation.ListingKind;

class InMemoryComplaintRepositoryTest {
    @Test
    void resolveRemovesAllComplaintsAboutListing() {
        InMemoryComplaintRepository complaints = new InMemoryComplaintRepository();
        UUID listing = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        complaints.save(complaint(listing));
        complaints.save(complaint(listing));
        complaints.save(complaint(other));

        complaints.resolve(listing, UUID.randomUUID(), "Жалоба отклонена");

        assertEquals(1, complaints.findOpen().size());
        assertEquals(other, complaints.findOpen().getFirst().listingId());
    }

    private Complaint complaint(UUID listing) {
        return new Complaint(UUID.randomUUID(), ListingKind.TASK, listing, UUID.randomUUID(), "Спам",
                OffsetDateTime.now());
    }
}
