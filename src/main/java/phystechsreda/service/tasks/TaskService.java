package phystechsreda.service.tasks;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import phystechsreda.model.auth.User;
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

    List<TaskListing> findByCustomer(UUID customerId);

    List<TaskListing> findOpenTasks(UUID viewerId, String word, String category, TaskListing.RewardKind reward);
}
