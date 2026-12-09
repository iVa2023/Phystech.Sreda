package phystechsreda.repository.events;

import java.util.List;
import java.util.UUID;

public interface EventRegistrationRepository {
    boolean add(UUID eventId, UUID userId);

    boolean remove(UUID eventId, UUID userId);

    List<UUID> findUsers(UUID eventId);

    List<UUID> findEvents(UUID userId);
}
