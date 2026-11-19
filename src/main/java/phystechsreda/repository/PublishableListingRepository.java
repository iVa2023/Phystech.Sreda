package phystechsreda.repository;

import java.util.UUID;

public interface PublishableListingRepository<T, D> extends ListingRepository<T, D> {
    boolean publish(UUID id, UUID authorId);
}