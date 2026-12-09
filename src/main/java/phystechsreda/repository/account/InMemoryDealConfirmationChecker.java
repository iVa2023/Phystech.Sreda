package phystechsreda.repository.account;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.events.EventRegistrations;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.events.EventRegistrationRepository;
import phystechsreda.repository.events.EventRepository;
import phystechsreda.repository.events.InMemoryEventRegistrationRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.repository.tasks.TaskRepository;

public class InMemoryDealConfirmationChecker implements DealConfirmationChecker {
    private final Map<UUID, Set<UUID>> confirmedCounterparts = new HashMap<>();
    private final TaskRepository tasks;
    private final EventRepository events;
    private final EventRegistrationRepository registrations;

    public InMemoryDealConfirmationChecker() {
        this(new InMemoryTasksRepository());
    }

    public InMemoryDealConfirmationChecker(TaskRepository tasks) {
        this(tasks, new InMemoryEventsRepository(), new InMemoryEventRegistrationRepository());
    }

    public InMemoryDealConfirmationChecker(
            TaskRepository tasks, EventRepository events, EventRegistrationRepository registrations) {
        if (tasks == null || events == null || registrations == null) {
            throw new IllegalArgumentException("tasks, events or registrations is null");
        }
        this.tasks = tasks;
        this.events = events;
        this.registrations = registrations;
    }

    public synchronized void recordConfirmedDeal(
            UUID firstUserId, UUID secondUserId) {
        if (firstUserId == null || secondUserId == null) {
            throw new IllegalArgumentException("User IDs cannot be null");
        }
        confirmedCounterparts
                .computeIfAbsent(firstUserId, k -> new HashSet<>())
                .add(secondUserId);
        confirmedCounterparts
                .computeIfAbsent(secondUserId, k -> new HashSet<>())
                .add(firstUserId);
    }

    @Override
    public synchronized boolean hasConfirmedDealBetween(
            UUID firstUserId, UUID secondUserId) {
        if (firstUserId == null || secondUserId == null) {
            return false;
        }
        if (confirmedCounterparts.getOrDefault(firstUserId, Set.of()).contains(secondUserId)) {
            return true;
        }
        return hasCompletedTask(firstUserId, secondUserId) || hasCompletedTask(secondUserId, firstUserId);
    }

    @Override
    public boolean hasConfirmedDeal(UUID dealId, UUID firstUserId, UUID secondUserId) {
        if (dealId == null || firstUserId == null || secondUserId == null) {
            return false;
        }
        Optional<TaskListing> task = tasks.findById(dealId);
        if (task.isEmpty()) {
            return attendedEvent(dealId, firstUserId, secondUserId);
        }
        return isCompleted(task.get(), firstUserId, secondUserId)
                || isCompleted(task.get(), secondUserId, firstUserId);
    }

    private boolean attendedEvent(UUID eventId, UUID participantId, UUID organizerId) {
        Optional<EventListing> event = events.findById(eventId);
        if (event.isEmpty() || !event.get().organizerId().equals(organizerId)) {
            return false;
        }
        EventListing.Details details = event.get().details();
        OffsetDateTime finish = details.endsAt() == null ? details.startsAt() : details.endsAt();
        if (event.get().cancelReason() != null || finish.isAfter(OffsetDateTime.now())) {
            return false;
        }
        EventRegistrations people = new EventRegistrations(details.capacity(), registrations.findUsers(eventId));
        return people.participants().contains(participantId);
    }

    private boolean hasCompletedTask(UUID customerId, UUID assigneeId) {
        for (TaskListing task : tasks.findByAuthor(customerId)) {
            if (isCompleted(task, customerId, assigneeId)) {
                return true;
            }
        }
        return false;
    }

    private boolean isCompleted(TaskListing task, UUID customerId, UUID assigneeId) {
        return task.status() == TaskListing.Status.COMPLETED
                && task.customerId().equals(customerId)
                && assigneeId.equals(task.assigneeId());
    }
}
