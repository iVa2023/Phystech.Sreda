package phystechsreda.repository.events;

import java.util.UUID;
import phystechsreda.model.events.EventListing;
import phystechsreda.repository.common.PublishableListingRepository;

public interface EventRepository extends PublishableListingRepository<EventListing, EventListing.Details> {
    boolean cancel(UUID id, UUID organizerId, String reason);
}
