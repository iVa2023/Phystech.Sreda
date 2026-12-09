package phystechsreda.service.moderation;

import java.util.List;
import java.util.UUID;
import phystechsreda.model.auth.User;
import phystechsreda.model.moderation.Complaint;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.model.moderation.ModeratedListing;

public interface ModerationService {
    void complain(UUID authorId, ListingKind kind, UUID listingId, String reason);

    List<Complaint> findOpenComplaints(UUID moderatorId);

    ModeratedListing findListing(ListingKind kind, UUID listingId);

    void hide(UUID moderatorId, ListingKind kind, UUID listingId, String reason);

    void restore(UUID moderatorId, ListingKind kind, UUID listingId);

    void closeComplaints(UUID moderatorId, UUID listingId, String resolution);

    List<ModeratedListing> findHidden(UUID moderatorId);

    User findUser(UUID moderatorId, String email);

    User findUser(UUID userId);

    void block(UUID moderatorId, UUID userId, String reason);

    void unblock(UUID moderatorId, UUID userId);
}
