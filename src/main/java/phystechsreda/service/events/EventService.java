package phystechsreda.service.events;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import phystechsreda.model.account.Review;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.events.EventRegistrations;

public interface EventService {
    EventListing createEventDraft(UUID organizerId, EventListing.Details details);

    EventListing updateEvent(UUID organizerId, UUID eventId, EventListing.Details details);

    EventListing publishEvent(UUID organizerId, UUID eventId);

    void archiveEvent(UUID organizerId, UUID eventId);

    void cancelEvent(UUID organizerId, UUID eventId, String reason);

    List<EventListing> findMyEvents(UUID organizerId);

    void checkCanCreate(UUID organizerId);

    List<EventListing> findUpcomingEvents(String word, String category, boolean onlyFree);

    boolean isFinished(EventListing event);

    EventRegistrations findRegistrations(UUID eventId);

    String registrationClosedReason(EventListing event);

    EventRegistrations register(UUID userId, UUID eventId);

    void cancelRegistration(UUID userId, UUID eventId);

    List<EventListing> findMyRegistrations(UUID userId);

    BigDecimal organizerRating(UUID organizerId);

    List<Review> findEventReviews(UUID eventId);

    boolean canReview(UUID userId, EventListing event);

    void leaveReview(UUID userId, UUID eventId, int rating, String comment);
}
