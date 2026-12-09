package phystechsreda.repository.events;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class InMemoryEventRegistrationRepository implements EventRegistrationRepository {
    private final List<Registration> registrations = new ArrayList<>();

    @Override
    public synchronized boolean add(UUID eventId, UUID userId) {
        Registration registration = new Registration(eventId, userId);
        if (registrations.contains(registration)) {
            return false;
        }
        registrations.add(registration);
        return true;
    }

    @Override
    public synchronized boolean remove(UUID eventId, UUID userId) {
        return registrations.remove(new Registration(eventId, userId));
    }

    @Override
    public synchronized List<UUID> findUsers(UUID eventId) {
        List<UUID> users = new ArrayList<>();
        for (Registration registration : registrations) {
            if (registration.eventId().equals(eventId)) {
                users.add(registration.userId());
            }
        }
        return users;
    }

    @Override
    public synchronized List<UUID> findEvents(UUID userId) {
        List<UUID> events = new ArrayList<>();
        for (Registration registration : registrations) {
            if (registration.userId().equals(userId)) {
                events.add(registration.eventId());
            }
        }
        return events;
    }

    private record Registration(UUID eventId, UUID userId) {
    }
}
