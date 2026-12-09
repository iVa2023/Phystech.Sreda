package phystechsreda.model.events;

import java.util.List;
import java.util.UUID;

public record EventRegistrations(Integer capacity, List<UUID> users) {
    public List<UUID> participants() {
        if (capacity == null || users.size() <= capacity) {
            return users;
        }
        return users.subList(0, capacity);
    }

    public List<UUID> waitingList() {
        return users.subList(participants().size(), users.size());
    }

    public boolean full() {
        return capacity != null && users.size() >= capacity;
    }

    public int waitingPlace(UUID userId) {
        return waitingList().indexOf(userId) + 1;
    }
}
