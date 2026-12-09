package phystechsreda.model.tasks;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record TaskListing(UUID id, UUID customerId, UUID assigneeId, Details details,
                          Status status, OffsetDateTime createdAt, String hiddenReason,
                          List<Application> applications, List<UUID> invitations,
                          OffsetDateTime submittedAt, Dispute dispute) {
    public static final int REVIEW_DAYS = 3;

    public TaskListing {
        applications = List.copyOf(applications);
        invitations = List.copyOf(invitations);
    }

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

        public Details withDeadline(OffsetDateTime newDeadline) {
            return new Details(title, description, category, newDeadline, room, requiredSkills,
                    minRating, rewardKind, price, barterDescription);
        }
    }

    public record Application(UUID userId, String message) {
    }

    public record Dispute(UUID openedBy, String reason) {
    }

    public boolean isOpen() {
        return status == Status.OPEN || status == Status.REOPENED;
    }

    public boolean isWorking() {
        return status == Status.IN_PROGRESS || status == Status.REWORK;
    }

    public Application applicationOf(UUID userId) {
        for (Application application : applications) {
            if (application.userId().equals(userId)) {
                return application;
            }
        }
        return null;
    }

    public OffsetDateTime autoAcceptAt() {
        return submittedAt.plusDays(REVIEW_DAYS);
    }

    public TaskListing withDetails(Details newDetails) {
        return new TaskListing(id, customerId, assigneeId, newDetails, status, createdAt, hiddenReason,
                applications, invitations, submittedAt, dispute);
    }

    public TaskListing withStatus(Status newStatus, UUID newAssigneeId) {
        return new TaskListing(id, customerId, newAssigneeId, details, newStatus, createdAt, hiddenReason,
                applications, invitations, submittedAt, dispute);
    }

    public TaskListing withHiddenReason(String newHiddenReason) {
        return new TaskListing(id, customerId, assigneeId, details, status, createdAt, newHiddenReason,
                applications, invitations, submittedAt, dispute);
    }

    public TaskListing withApplications(List<Application> newApplications) {
        return new TaskListing(id, customerId, assigneeId, details, status, createdAt, hiddenReason,
                newApplications, invitations, submittedAt, dispute);
    }

    public TaskListing withInvitations(List<UUID> newInvitations) {
        return new TaskListing(id, customerId, assigneeId, details, status, createdAt, hiddenReason,
                applications, newInvitations, submittedAt, dispute);
    }

    public TaskListing withSubmittedAt(OffsetDateTime newSubmittedAt) {
        return new TaskListing(id, customerId, assigneeId, details, status, createdAt, hiddenReason,
                applications, invitations, newSubmittedAt, dispute);
    }

    public TaskListing withDispute(Dispute newDispute) {
        return new TaskListing(id, customerId, assigneeId, details, status, createdAt, hiddenReason,
                applications, invitations, submittedAt, newDispute);
    }
}
