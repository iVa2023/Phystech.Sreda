package phystechsreda.service;

import java.util.List;
import java.util.UUID;
import phystechsreda.model.EventFilter;
import phystechsreda.model.EventListing;
import phystechsreda.model.GoodFilter;
import phystechsreda.model.GoodListing;
import phystechsreda.model.TaskFilter;
import phystechsreda.model.TaskListing;

public interface ListingService {
    GoodListing createGood(UUID sellerId, GoodListing.Details details);

    GoodListing updateGood(UUID sellerId, UUID goodId, GoodListing.Details details);

    GoodListing publishGood(UUID sellerId, UUID goodId);

    void archiveGood(UUID sellerId, UUID goodId);

    List<GoodListing> findMyGoods(UUID sellerId);

    List<GoodListing> searchGoods(GoodFilter filter);

    GoodListing getGood(UUID viewerId, UUID goodId);

    EventListing createEventDraft(UUID organizerId, EventListing.Details details);

    EventListing updateEvent(UUID organizerId, UUID eventId, EventListing.Details details);

    EventListing publishEvent(UUID organizerId, UUID eventId);

    void archiveEvent(UUID organizerId, UUID eventId);

    List<EventListing> findMyEvents(UUID organizerId);

    List<EventListing> searchEvents(EventFilter filter);

    EventListing getEvent(UUID viewerId, UUID eventId);

    TaskListing createTask(UUID customerId, TaskListing.Details details);

    TaskListing updateTask(UUID customerId, UUID taskId, TaskListing.Details details);

    void cancelTask(UUID customerId, UUID taskId);

    List<TaskListing> findMyTasks(UUID customerId);

    List<TaskListing> searchTasks(TaskFilter filter);

    TaskListing getTask(UUID viewerId, UUID taskId);
}