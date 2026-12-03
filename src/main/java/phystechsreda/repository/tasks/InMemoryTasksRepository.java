package phystechsreda.repository.tasks;

import java.time.OffsetDateTime;
import java.util.UUID;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.common.InMemoryListingRepository;

public final class InMemoryTasksRepository
        extends InMemoryListingRepository<TaskListing, TaskListing.Details> {

    @Override
    protected UUID idOf(TaskListing entry) {
        return entry.id();
    }

    @Override
    protected UUID authorOf(TaskListing entry) {
        return entry.customerId();
    }

    @Override
    protected OffsetDateTime createdAtOf(TaskListing entry) {
        return entry.createdAt();
    }

    @Override
    protected boolean isVisible(TaskListing entry) {
        return isOpen(entry) && entry.hiddenReason() == null;
    }

    @Override
    protected boolean isEditable(TaskListing entry) {
        return isOpen(entry);
    }

    @Override
    protected TaskListing newEntry(UUID id, UUID authorId, TaskListing.Details details, OffsetDateTime createdAt) {
        return new TaskListing(id, authorId, null, details, TaskListing.Status.OPEN, createdAt, null);
    }

    @Override
    protected TaskListing withDetails(TaskListing existing, TaskListing.Details details) {
        return new TaskListing(
                existing.id(), existing.customerId(), existing.assigneeId(),
                details, existing.status(), existing.createdAt(), existing.hiddenReason());
    }

    @Override
    protected TaskListing withdrawn(TaskListing existing) {
        return new TaskListing(
                existing.id(), existing.customerId(), null,
                existing.details(), TaskListing.Status.CANCELLED, existing.createdAt(),
                existing.hiddenReason());
    }

    @Override
    protected String hiddenReasonOf(TaskListing entry) {
        return entry.hiddenReason();
    }

    @Override
    protected TaskListing withHiddenReason(TaskListing existing, String reason) {
        return new TaskListing(existing.id(), existing.customerId(), existing.assigneeId(),
                existing.details(), existing.status(), existing.createdAt(), reason);
    }

    private static boolean isOpen(TaskListing task) {
        return task.status() == TaskListing.Status.OPEN
                || task.status() == TaskListing.Status.REOPENED;
    }
}