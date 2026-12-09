package phystechsreda.repository.tasks;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.common.ListingRepository;

public interface TaskRepository extends ListingRepository<TaskListing, TaskListing.Details> {
    List<TaskListing> findByExecutor(UUID userId);

    List<TaskListing> findByStatus(TaskListing.Status status);

    boolean saveApplications(UUID taskId, List<TaskListing.Application> applications);

    boolean saveInvitations(UUID taskId, List<UUID> invitations);

    boolean changeStatus(UUID taskId, TaskListing.Status from, TaskListing.Status to, UUID assigneeId);

    boolean openDispute(UUID taskId, TaskListing.Status from, TaskListing.Dispute dispute);

    boolean changeDeadline(UUID taskId, OffsetDateTime deadline);
}
