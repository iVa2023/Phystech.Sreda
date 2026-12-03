package phystechsreda.repository.common;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ListingRepository<T, D> {
    T create(UUID authorId, D details);

    Optional<T> findById(UUID id);

    List<T> findByAuthor(UUID authorId);

    List<T> findVisible(int limit, int offset);

    Optional<T> update(UUID id, UUID authorId, D details);

    boolean withdraw(UUID id, UUID authorId);

    List<T> findHidden();

    boolean hide(UUID id, String reason);

    boolean restore(UUID id);
}
