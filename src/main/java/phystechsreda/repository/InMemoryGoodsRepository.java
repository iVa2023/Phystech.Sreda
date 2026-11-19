package phystechsreda.repository;

import java.time.OffsetDateTime;
import java.util.UUID;
import phystechsreda.model.GoodListing;
import phystechsreda.model.ListingStatus;

public final class InMemoryGoodsRepository
        extends InMemoryListingRepository<GoodListing, GoodListing.Details>
        implements PublishableListingRepository<GoodListing, GoodListing.Details> {

    @Override
    public boolean publish(UUID id, UUID sellerId) {
        return transition(id, sellerId,
                good -> good.status() == ListingStatus.DRAFT,
                good -> new GoodListing(
                        good.id(), good.sellerId(), good.details(),
                        ListingStatus.PUBLISHED, good.createdAt()));
    }

    @Override
    UUID idOf(GoodListing entry) {
        return entry.id();
    }

    @Override
    UUID authorOf(GoodListing entry) {
        return entry.sellerId();
    }

    @Override
    OffsetDateTime createdAtOf(GoodListing entry) {
        return entry.createdAt();
    }

    @Override
    boolean isVisible(GoodListing entry) {
        return entry.status() == ListingStatus.PUBLISHED;
    }

    @Override
    boolean isEditable(GoodListing entry) {
        return entry.status() != ListingStatus.ARCHIVED;
    }

    @Override
    GoodListing newEntry(UUID id, UUID authorId, GoodListing.Details details, OffsetDateTime createdAt) {
        return new GoodListing(id, authorId, details, ListingStatus.DRAFT, createdAt);
    }

    @Override
    GoodListing withDetails(GoodListing existing, GoodListing.Details details) {
        return new GoodListing(
                existing.id(), existing.sellerId(), details, existing.status(), existing.createdAt());
    }

    @Override
    GoodListing withdrawn(GoodListing existing) {
        return new GoodListing(
                existing.id(), existing.sellerId(), existing.details(),
                ListingStatus.ARCHIVED, existing.createdAt());
    }
}