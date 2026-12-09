package phystechsreda.model.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TaskListingTest {
    private final UUID customer = UUID.randomUUID();
    private final UUID executor = UUID.randomUUID();

    private TaskListing task(TaskListing.Status status, List<TaskListing.Application> applications) {
        return new TaskListing(UUID.randomUUID(), customer, null, details(List.of()), status,
                OffsetDateTime.now(), null, applications, List.of(), null, null);
    }

    private TaskListing.Details details(List<String> skills) {
        return new TaskListing.Details("Помочь с Java", "Разобрать лабораторную", "Программирование",
                OffsetDateTime.now().plusDays(1), null, skills, null, TaskListing.RewardKind.FREE, null, null);
    }

    @Test
    void detailsKeepOwnCopyOfSkills() {
        List<String> skills = new ArrayList<>(List.of("JAVA"));
        TaskListing.Details details = details(skills);
        skills.add("PYTHON");
        assertEquals(List.of("JAVA"), details.requiredSkills());
    }

    @Test
    void skillsCannotBeChanged() {
        TaskListing.Details details = details(List.of("JAVA"));
        assertThrows(UnsupportedOperationException.class, () -> details.requiredSkills().add("PYTHON"));
    }

    @Test
    void skillsListIsRequired() {
        assertThrows(NullPointerException.class, () -> details(null));
    }

    @Test
    void newTaskHasNoAssignee() {
        UUID customer = UUID.randomUUID();
        TaskListing task = new TaskListing(UUID.randomUUID(), customer, null, details(List.of()),
                TaskListing.Status.OPEN, OffsetDateTime.now(), null, List.of(), List.of(), null, null);
        assertEquals(customer, task.customerId());
        assertNull(task.assigneeId());
    }

    @Test
    void openAndReopenedTasksAreOpen() {
        assertTrue(task(TaskListing.Status.OPEN, List.of()).isOpen());
        assertTrue(task(TaskListing.Status.REOPENED, List.of()).isOpen());
        assertFalse(task(TaskListing.Status.IN_PROGRESS, List.of()).isOpen());
    }

    @Test
    void applicationOfFindsApplicant() {
        TaskListing.Application application = new TaskListing.Application(executor, "Сделаю");
        TaskListing task = task(TaskListing.Status.OPEN, List.of(application));
        assertEquals(application, task.applicationOf(executor));
        assertNull(task.applicationOf(customer));
    }

    @Test
    void applicationsListIsRequired() {
        assertThrows(NullPointerException.class, () -> task(TaskListing.Status.OPEN, null));
    }

    @Test
    void applicationsCannotBeChanged() {
        TaskListing task = task(TaskListing.Status.OPEN, new ArrayList<>());
        assertThrows(UnsupportedOperationException.class,
                () -> task.applications().add(new TaskListing.Application(executor, "")));
    }

    @Test
    void withStatusChangesStatusAndAssignee() {
        TaskListing task = task(TaskListing.Status.OPEN, List.of()).withStatus(TaskListing.Status.IN_PROGRESS, executor);
        assertEquals(TaskListing.Status.IN_PROGRESS, task.status());
        assertEquals(executor, task.assigneeId());
    }

    @Test
    void withApplicationsReplacesApplications() {
        TaskListing.Application application = new TaskListing.Application(executor, "");
        TaskListing task = task(TaskListing.Status.OPEN, List.of()).withApplications(List.of(application));
        assertEquals(List.of(application), task.applications());
    }

    @Test
    void withHiddenReasonKeepsOtherFields() {
        TaskListing task = task(TaskListing.Status.OPEN, List.of());
        TaskListing hidden = task.withHiddenReason("Спам");
        assertEquals("Спам", hidden.hiddenReason());
        assertEquals(task.details(), hidden.details());
    }

    @Test
    void withDetailsReplacesDetails() {
        TaskListing.Details other = details(List.of("JAVA"));
        assertEquals(other, task(TaskListing.Status.OPEN, List.of()).withDetails(other).details());
    }

    @Test
    void withDeadlineChangesOnlyDeadline() {
        TaskListing.Details details = details(List.of("JAVA"));
        OffsetDateTime later = details.deadlineAt().plusDays(2);
        TaskListing.Details changed = details.withDeadline(later);
        assertEquals(later, changed.deadlineAt());
        assertEquals(details.title(), changed.title());
        assertEquals(List.of("JAVA"), changed.requiredSkills());
    }

    @Test
    void workingStatusesAreInProgressAndRework() {
        assertTrue(task(TaskListing.Status.IN_PROGRESS, List.of()).isWorking());
        assertTrue(task(TaskListing.Status.REWORK, List.of()).isWorking());
        assertFalse(task(TaskListing.Status.IN_REVIEW, List.of()).isWorking());
    }

    @Test
    void autoAcceptIsThreeDaysAfterSubmission() {
        OffsetDateTime submitted = OffsetDateTime.now();
        TaskListing task = task(TaskListing.Status.IN_REVIEW, List.of()).withSubmittedAt(submitted);
        assertEquals(submitted, task.submittedAt());
        assertEquals(submitted.plusDays(3), task.autoAcceptAt());
    }

    @Test
    void invitationsCannotBeChanged() {
        List<UUID> invitations = new ArrayList<>(List.of(executor));
        TaskListing task = task(TaskListing.Status.OPEN, List.of()).withInvitations(invitations);
        invitations.add(customer);
        assertEquals(List.of(executor), task.invitations());
        assertThrows(UnsupportedOperationException.class, () -> task.invitations().add(customer));
    }

    @Test
    void withDisputeKeepsOtherFields() {
        TaskListing task = task(TaskListing.Status.DISPUTED, List.of());
        TaskListing.Dispute dispute = new TaskListing.Dispute(customer, "Срыв срока");
        TaskListing disputed = task.withDispute(dispute);
        assertEquals(dispute, disputed.dispute());
        assertEquals(task.details(), disputed.details());
        assertNull(disputed.withDispute(null).dispute());
    }
}
