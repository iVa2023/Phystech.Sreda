package phystechsreda.repository.moderation;

import java.util.List;
import java.util.UUID;
import phystechsreda.model.moderation.Complaint;

public interface ComplaintRepository {
    Complaint save(Complaint complaint);

    List<Complaint> findOpen();

    void resolve(UUID listingId, UUID moderatorId, String resolution);
}
