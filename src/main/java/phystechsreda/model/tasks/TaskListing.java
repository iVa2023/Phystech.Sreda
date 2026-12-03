package phystechsreda.model.tasks;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record TaskListing(UUID id, UUID customerId, UUID assigneeId, Details details,
                          Status status, OffsetDateTime createdAt, String hiddenReason) {
    public enum Status {
        OPEN, REOPENED, IN_PROGRESS, IN_REVIEW, REWORK, DISPUTED, COMPLETED, CANCELLED
    }

    public enum RewardKind {
        PAID, BARTER, FREE
    }

    public record Details(String title, String description, String category, OffsetDateTime deadlineAt,
                          String room, List<String> requiredSkills, BigDecimal minRating,
                          RewardKind rewardKind, BigDecimal price, String barterDescription) {
        public Details {
            requiredSkills = List.copyOf(requiredSkills);
        }
    }
}
