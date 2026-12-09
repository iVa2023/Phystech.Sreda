package phystechsreda.repository.events;

import java.time.OffsetDateTime;
import java.util.UUID;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.repository.common.InMemoryListingRepository;

public final class InMemoryEventsRepository
        extends InMemoryListingRepository<EventListing, EventListing.Details>
        implements EventRepository {

    @Override
    public boolean publish(UUID id, UUID organizerId) {
        return transition(id, organizerId,
                event -> event.status() == ListingStatus.DRAFT,
                event -> new EventListing(
                        event.id(), event.organizerId(), event.details(),
                        ListingStatus.PUBLISHED, event.createdAt(), event.hiddenReason(), event.cancelReason()));
    }

    @Override
    public boolean cancel(UUID id, UUID organizerId, String reason) {
        return transition(id, organizerId,
                event -> event.status() == ListingStatus.PUBLISHED,
                event -> new EventListing(
                        event.id(), event.organizerId(), event.details(),
                        ListingStatus.ARCHIVED, event.createdAt(), event.hiddenReason(), reason));
    }

    @Override
    protected UUID idOf(EventListing entry) {
        return entry.id();
    }

    @Override
    protected UUID authorOf(EventListing entry) {
        return entry.organizerId();
    }

    @Override
    protected OffsetDateTime createdAtOf(EventListing entry) {
        return entry.createdAt();
    }

    @Override
    protected boolean isVisible(EventListing entry) {
        return entry.status() == ListingStatus.PUBLISHED && entry.hiddenReason() == null;
    }

    @Override
    protected boolean isEditable(EventListing entry) {
        return entry.status() != ListingStatus.ARCHIVED;
    }

    @Override
    protected EventListing newEntry(UUID id, UUID authorId, EventListing.Details details, OffsetDateTime createdAt) {
        return new EventListing(id, authorId, details, ListingStatus.DRAFT, createdAt, null, null);
    }

    @Override
    protected EventListing withDetails(EventListing existing, EventListing.Details details) {
        return new EventListing(
                existing.id(), existing.organizerId(), details, existing.status(), existing.createdAt(),
                existing.hiddenReason(), existing.cancelReason());
    }

    @Override
    protected EventListing withdrawn(EventListing existing) {
        return new EventListing(
                existing.id(), existing.organizerId(), existing.details(),
                ListingStatus.ARCHIVED, existing.createdAt(), existing.hiddenReason(), existing.cancelReason());
    }

    @Override
    protected String hiddenReasonOf(EventListing entry) {
        return entry.hiddenReason();
    }

    @Override
    protected EventListing withHiddenReason(EventListing existing, String reason) {
        return new EventListing(existing.id(), existing.organizerId(), existing.details(),
                existing.status(), existing.createdAt(), reason, existing.cancelReason());
    }
}
