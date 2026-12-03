package phystechsreda.repository.moderation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import phystechsreda.model.moderation.Complaint;

public class InMemoryComplaintRepository implements ComplaintRepository {
    private final List<Complaint> open = new ArrayList<>();

    @Override
    public synchronized Complaint save(Complaint complaint) {
        open.add(complaint);
        return complaint;
    }

    @Override
    public synchronized List<Complaint> findOpen() {
        return List.copyOf(open);
    }

    @Override
    public synchronized void resolve(UUID listingId, UUID moderatorId, String resolution) {
        open.removeIf(complaint -> complaint.listingId().equals(listingId));
    }
}
