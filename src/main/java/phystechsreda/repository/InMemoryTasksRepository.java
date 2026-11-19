package phystechsreda.repository;

import java.time.OffsetDateTime;
import java.util.UUID;
import phystechsreda.model.TaskListing;

public final class InMemoryTasksRepository
        extends InMemoryListingRepository<TaskListing, TaskListing.Details> {

    @Override
    UUID idOf(TaskListing entry) {
        return entry.id();
    }

    @Override
    UUID authorOf(TaskListing entry) {
        return entry.customerId();
    }

    @Override
    OffsetDateTime createdAtOf(TaskListing entry) {
        return entry.createdAt();
    }

    @Override
    boolean isVisible(TaskListing entry) {
        return isOpen(entry);
    }

    @Override
    boolean isEditable(TaskListing entry) {
        return isOpen(entry);
    }

    @Override
    TaskListing newEntry(UUID id, UUID authorId, TaskListing.Details details, OffsetDateTime createdAt) {
        return new TaskListing(id, authorId, null, details, TaskListing.Status.OPEN, createdAt);
    }

    @Override
    TaskListing withDetails(TaskListing existing, TaskListing.Details details) {
        return new TaskListing(
                existing.id(), existing.customerId(), existing.assigneeId(),
                details, existing.status(), existing.createdAt());
    }

    @Override
    TaskListing withdrawn(TaskListing existing) {
        return new TaskListing(
                existing.id(), existing.customerId(), null,
                existing.details(), TaskListing.Status.CANCELLED, existing.createdAt());
    }

    private static boolean isOpen(TaskListing task) {
        return task.status() == TaskListing.Status.OPEN
                || task.status() == TaskListing.Status.REOPENED;
    }
}