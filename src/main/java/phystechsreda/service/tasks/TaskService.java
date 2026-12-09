package phystechsreda.service.tasks;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import phystechsreda.model.auth.User;
import phystechsreda.model.tasks.Candidate;
import phystechsreda.model.tasks.TaskListing;

public interface TaskService {
    void checkCanPublish(User customer);

    String validateTitle(String title);

    String validateDescription(String description);

    String validateCategory(String category);

    OffsetDateTime validateDeadline(OffsetDateTime deadline);

    TaskListing.RewardKind validateRewardKind(TaskListing.RewardKind rewardKind);

    BigDecimal validatePrice(BigDecimal price);

    List<String> validateSkills(List<String> skills);

    BigDecimal validateMinRating(BigDecimal minRating);

    TaskListing publish(User customer, TaskListing.Details details);

    void update(User customer, UUID taskId, TaskListing.Details details);

    void cancel(User customer, UUID taskId);

    TaskListing findById(UUID taskId);

    List<TaskListing> findByCustomer(UUID customerId);

    List<TaskListing> findWork(UUID executorId);

    List<TaskListing> findOpenTasks(UUID viewerId, String word, String category, TaskListing.RewardKind reward);

    void checkCanApply(User executor, UUID taskId);

    void apply(User executor, UUID taskId, String message);

    void withdrawApplication(User executor, UUID taskId);

    List<Candidate> findCandidates(User customer, UUID taskId);

    void invite(User customer, UUID taskId, UUID userId);

    void declineInvitation(User user, UUID taskId);

    void chooseExecutor(User customer, UUID taskId, UUID executorId);

    void refuse(User executor, UUID taskId);

    void extendDeadline(User customer, UUID taskId, OffsetDateTime deadline);

    void markReady(User executor, UUID taskId);

    void accept(User customer, UUID taskId);

    void returnForRework(User customer, UUID taskId);

    void reportMissedDeadline(User customer, UUID taskId, String reason);

    void openDispute(User user, UUID taskId, String reason);

    List<TaskListing> findDisputes(User moderator);

    void decideDispute(User moderator, UUID taskId, TaskListing.Status result, OffsetDateTime deadline);

    void tick(OffsetDateTime now);

    BigDecimal performerRating(UUID userId);

    boolean canReview(UUID userId, TaskListing task);

    void leaveReview(User author, UUID taskId, int rating, String comment);
}
