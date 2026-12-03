package phystechsreda.service.events;

import java.util.List;
import java.util.UUID;
import phystechsreda.model.events.EventListing;

public interface EventService {
    EventListing createEventDraft(UUID organizerId, EventListing.Details details);

    EventListing updateEvent(UUID organizerId, UUID eventId, EventListing.Details details);

    EventListing publishEvent(UUID organizerId, UUID eventId);

    void archiveEvent(UUID organizerId, UUID eventId);

    List<EventListing> findMyEvents(UUID organizerId);

    List<EventListing> findUpcomingEvents(String word, String category, boolean onlyFree);
}
