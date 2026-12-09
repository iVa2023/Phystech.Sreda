package phystechsreda.repository.tasks;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.common.InMemoryListingRepository;

public final class InMemoryTasksRepository
        extends InMemoryListingRepository<TaskListing, TaskListing.Details> implements TaskRepository {

    @Override
    public synchronized List<TaskListing> findByExecutor(UUID userId) {
        Objects.requireNonNull(userId, "userId is null");
        List<TaskListing> found = new ArrayList<>();
        for (TaskListing task : entries.values()) {
            if (userId.equals(task.assigneeId()) || task.applicationOf(userId) != null
                    || task.invitations().contains(userId)) {
                found.add(task);
            }
        }
        found.sort(Comparator.comparing(TaskListing::createdAt).reversed());
        return found;
    }

    @Override
    public synchronized List<TaskListing> findByStatus(TaskListing.Status status) {
        List<TaskListing> found = new ArrayList<>();
        for (TaskListing task : entries.values()) {
            if (task.status() == status) {
                found.add(task);
            }
        }
        found.sort(Comparator.comparing(TaskListing::createdAt).reversed());
        return found;
    }

    @Override
    public synchronized boolean saveApplications(UUID taskId, List<TaskListing.Application> applications) {
        TaskListing task = entries.get(taskId);
        if (task == null) {
            return false;
        }
        entries.put(taskId, task.withApplications(applications));
        return true;
    }

    @Override
    public synchronized boolean saveInvitations(UUID taskId, List<UUID> invitations) {
        TaskListing task = entries.get(taskId);
        if (task == null) {
            return false;
        }
        entries.put(taskId, task.withInvitations(invitations));
        return true;
    }

    @Override
    public synchronized boolean changeStatus(UUID taskId, TaskListing.Status from, TaskListing.Status to,
                                             UUID assigneeId) {
        TaskListing task = entries.get(taskId);
        if (task == null || task.status() != from) {
            return false;
        }
        TaskListing changed = task.withStatus(to, assigneeId).withDispute(null);
        if (to == TaskListing.Status.IN_REVIEW) {
            changed = changed.withSubmittedAt(OffsetDateTime.now());
        }
        entries.put(taskId, changed);
        return true;
    }

    @Override
    public synchronized boolean openDispute(UUID taskId, TaskListing.Status from, TaskListing.Dispute dispute) {
        TaskListing task = entries.get(taskId);
        if (task == null || task.status() != from) {
            return false;
        }
        entries.put(taskId, task.withStatus(TaskListing.Status.DISPUTED, task.assigneeId()).withDispute(dispute));
        return true;
    }

    @Override
    public synchronized boolean changeDeadline(UUID taskId, OffsetDateTime deadline) {
        TaskListing task = entries.get(taskId);
        if (task == null) {
            return false;
        }
        entries.put(taskId, task.withDetails(task.details().withDeadline(deadline)));
        return true;
    }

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
        return entry.isOpen() && entry.hiddenReason() == null;
    }

    @Override
    protected boolean isEditable(TaskListing entry) {
        return entry.isOpen();
    }

    @Override
    protected TaskListing newEntry(UUID id, UUID authorId, TaskListing.Details details, OffsetDateTime createdAt) {
        return new TaskListing(id, authorId, null, details, TaskListing.Status.OPEN, createdAt, null,
                List.of(), List.of(), null, null);
    }

    @Override
    protected TaskListing withDetails(TaskListing existing, TaskListing.Details details) {
        return existing.withDetails(details);
    }

    @Override
    protected TaskListing withdrawn(TaskListing existing) {
        return existing.withStatus(TaskListing.Status.CANCELLED, null);
    }

    @Override
    protected String hiddenReasonOf(TaskListing entry) {
        return entry.hiddenReason();
    }

    @Override
    protected TaskListing withHiddenReason(TaskListing existing, String reason) {
        return existing.withHiddenReason(reason);
    }
}
