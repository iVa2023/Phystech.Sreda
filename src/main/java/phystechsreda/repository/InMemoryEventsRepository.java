package phystechsreda.repository;

import java.time.OffsetDateTime;
import java.util.UUID;
import phystechsreda.model.EventListing;
import phystechsreda.model.ListingStatus;

public final class InMemoryEventsRepository
        extends InMemoryListingRepository<EventListing, EventListing.Details>
        implements PublishableListingRepository<EventListing, EventListing.Details> {

    @Override
    public boolean publish(UUID id, UUID organizerId) {
        return transition(id, organizerId,
                event -> event.status() == ListingStatus.DRAFT,
                event -> new EventListing(
                        event.id(), event.organizerId(), event.details(),
                        ListingStatus.PUBLISHED, event.createdAt()));
    }

    @Override
    UUID idOf(EventListing entry) {
        return entry.id();
    }

    @Override
    UUID authorOf(EventListing entry) {
        return entry.organizerId();
    }

    @Override
    OffsetDateTime createdAtOf(EventListing entry) {
        return entry.createdAt();
    }

    @Override
    boolean isVisible(EventListing entry) {
        return entry.status() == ListingStatus.PUBLISHED;
    }

    @Override
    boolean isEditable(EventListing entry) {
        return entry.status() != ListingStatus.ARCHIVED;
    }

    @Override
    EventListing newEntry(UUID id, UUID authorId, EventListing.Details details, OffsetDateTime createdAt) {
        return new EventListing(id, authorId, details, ListingStatus.DRAFT, createdAt);
    }

    @Override
    EventListing withDetails(EventListing existing, EventListing.Details details) {
        return new EventListing(
                existing.id(), existing.organizerId(), details, existing.status(), existing.createdAt());
    }

    @Override
    EventListing withdrawn(EventListing existing) {
        return new EventListing(
                existing.id(), existing.organizerId(), existing.details(),
                ListingStatus.ARCHIVED, existing.createdAt());
    }
}