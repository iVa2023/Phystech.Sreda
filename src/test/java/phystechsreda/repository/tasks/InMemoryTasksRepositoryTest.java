package phystechsreda.repository.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.support.TestUsers;

class InMemoryTasksRepositoryTest {
    private final InMemoryTasksRepository repository = new InMemoryTasksRepository();
    private final UUID author = TestUsers.id(1);
    private final UUID other = TestUsers.id(2);

    private TaskListing.Details details(String title) {
        return new TaskListing.Details(title, "Описание задания", "Учёба", OffsetDateTime.now().plusDays(1),
                null, List.of(), null, TaskListing.RewardKind.FREE, null, null);
    }

    @Test
    void createdTaskIsOpen() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertEquals(TaskListing.Status.OPEN, task.status());
        assertEquals(author, task.customerId());
        assertNull(task.hiddenReason());
    }

    @Test
    void createdTaskCanBeFoundById() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertEquals(task, repository.findById(task.id()).orElseThrow());
    }

    @Test
    void unknownTaskIsNotFound() {
        assertTrue(repository.findById(UUID.randomUUID()).isEmpty());
    }

    @Test
    void createRequiresAuthor() {
        assertThrows(NullPointerException.class, () -> repository.create(null, details("Решить матан")));
    }

    @Test
    void createRequiresDetails() {
        assertThrows(NullPointerException.class, () -> repository.create(author, null));
    }

    @Test
    void findByAuthorReturnsOnlyAuthorTasks() {
        repository.create(author, details("Решить матан"));
        repository.create(other, details("Починить кран"));
        List<TaskListing> found = repository.findByAuthor(author);
        assertEquals(1, found.size());
        assertEquals("Решить матан", found.getFirst().details().title());
    }

    @Test
    void findVisibleSkipsHiddenTasks() {
        TaskListing task = repository.create(author, details("Решить матан"));
        repository.hide(task.id(), "Спам");
        assertTrue(repository.findVisible(10, 0).isEmpty());
    }

    @Test
    void findVisibleSkipsCancelledTasks() {
        TaskListing task = repository.create(author, details("Решить матан"));
        repository.withdraw(task.id(), author);
        assertTrue(repository.findVisible(10, 0).isEmpty());
    }

    @Test
    void findVisibleUsesLimit() {
        repository.create(author, details("Первое"));
        repository.create(author, details("Второе"));
        repository.create(author, details("Третье"));
        assertEquals(2, repository.findVisible(2, 0).size());
    }

    @Test
    void findVisibleUsesOffset() {
        repository.create(author, details("Первое"));
        repository.create(author, details("Второе"));
        repository.create(author, details("Третье"));
        assertEquals(1, repository.findVisible(10, 2).size());
    }

    @Test
    void findVisibleRejectsZeroLimit() {
        assertThrows(IllegalArgumentException.class, () -> repository.findVisible(0, 0));
    }

    @Test
    void authorCanUpdateOpenTask() {
        TaskListing task = repository.create(author, details("Решить матан"));
        TaskListing updated = repository.update(task.id(), author, details("Решить физику")).orElseThrow();
        assertEquals("Решить физику", updated.details().title());
        assertEquals("Решить физику", repository.findById(task.id()).orElseThrow().details().title());
    }

    @Test
    void otherUserCannotUpdateTask() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertTrue(repository.update(task.id(), other, details("Решить физику")).isEmpty());
    }

    @Test
    void cancelledTaskCannotBeUpdated() {
        TaskListing task = repository.create(author, details("Решить матан"));
        repository.withdraw(task.id(), author);
        assertTrue(repository.update(task.id(), author, details("Решить физику")).isEmpty());
    }

    @Test
    void unknownTaskCannotBeUpdated() {
        assertTrue(repository.update(UUID.randomUUID(), author, details("Решить физику")).isEmpty());
    }

    @Test
    void authorCanWithdrawTask() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertTrue(repository.withdraw(task.id(), author));
        assertEquals(TaskListing.Status.CANCELLED, repository.findById(task.id()).orElseThrow().status());
    }

    @Test
    void otherUserCannotWithdrawTask() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertFalse(repository.withdraw(task.id(), other));
        assertEquals(TaskListing.Status.OPEN, repository.findById(task.id()).orElseThrow().status());
    }

    @Test
    void hiddenTaskKeepsReason() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertTrue(repository.hide(task.id(), "Спам"));
        List<TaskListing> hidden = repository.findHidden();
        assertEquals(1, hidden.size());
        assertEquals("Спам", hidden.getFirst().hiddenReason());
    }

    @Test
    void restoredTaskIsVisibleAgain() {
        TaskListing task = repository.create(author, details("Решить матан"));
        repository.hide(task.id(), "Спам");
        assertTrue(repository.restore(task.id()));
        assertEquals(1, repository.findVisible(10, 0).size());
        assertTrue(repository.findHidden().isEmpty());
    }

    @Test
    void unknownTaskCannotBeHidden() {
        assertFalse(repository.hide(UUID.randomUUID(), "Спам"));
    }

    @Test
    void hideRequiresReason() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertThrows(NullPointerException.class, () -> repository.hide(task.id(), null));
    }

    @Test
    void newTaskHasNoApplications() {
        assertTrue(repository.create(author, details("Решить матан")).applications().isEmpty());
    }

    @Test
    void applicationsAreSaved() {
        TaskListing task = repository.create(author, details("Решить матан"));
        List<TaskListing.Application> applications = List.of(new TaskListing.Application(other, "Сделаю"));
        assertTrue(repository.saveApplications(task.id(), applications));
        assertEquals(applications, repository.findById(task.id()).orElseThrow().applications());
    }

    @Test
    void applicationsOfUnknownTaskAreNotSaved() {
        assertFalse(repository.saveApplications(UUID.randomUUID(), List.of()));
    }

    @Test
    void statusChangeSetsAssignee() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertTrue(repository.changeStatus(task.id(), TaskListing.Status.OPEN, TaskListing.Status.IN_PROGRESS, other));
        TaskListing changed = repository.findById(task.id()).orElseThrow();
        assertEquals(TaskListing.Status.IN_PROGRESS, changed.status());
        assertEquals(other, changed.assigneeId());
    }

    @Test
    void statusChangeNeedsExpectedStatus() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertFalse(repository.changeStatus(task.id(), TaskListing.Status.IN_REVIEW,
                TaskListing.Status.COMPLETED, other));
        assertEquals(TaskListing.Status.OPEN, repository.findById(task.id()).orElseThrow().status());
    }

    @Test
    void unknownTaskStatusIsNotChanged() {
        assertFalse(repository.changeStatus(UUID.randomUUID(), TaskListing.Status.OPEN,
                TaskListing.Status.IN_PROGRESS, other));
    }

    @Test
    void deadlineIsChanged() {
        TaskListing task = repository.create(author, details("Решить матан"));
        OffsetDateTime later = task.details().deadlineAt().plusDays(5);
        assertTrue(repository.changeDeadline(task.id(), later));
        assertEquals(later, repository.findById(task.id()).orElseThrow().details().deadlineAt());
    }

    @Test
    void unknownTaskDeadlineIsNotChanged() {
        assertFalse(repository.changeDeadline(UUID.randomUUID(), OffsetDateTime.now()));
    }

    @Test
    void findByExecutorReturnsAppliedAndAssignedTasks() {
        TaskListing applied = repository.create(author, details("Решить матан"));
        TaskListing assigned = repository.create(author, details("Починить кран"));
        repository.create(author, details("Чужое"));
        repository.saveApplications(applied.id(), List.of(new TaskListing.Application(other, "")));
        repository.changeStatus(assigned.id(), TaskListing.Status.OPEN, TaskListing.Status.IN_PROGRESS, other);
        List<TaskListing> found = repository.findByExecutor(other);
        assertEquals(2, found.size());
        assertTrue(found.contains(repository.findById(applied.id()).orElseThrow()));
        assertTrue(found.contains(repository.findById(assigned.id()).orElseThrow()));
    }

    @Test
    void findByExecutorRequiresUser() {
        assertThrows(NullPointerException.class, () -> repository.findByExecutor(null));
    }

    @Test
    void newTaskHasNoInvitationsAndNoDispute() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertTrue(task.invitations().isEmpty());
        assertNull(task.submittedAt());
        assertNull(task.dispute());
    }

    @Test
    void invitationsAreSaved() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertTrue(repository.saveInvitations(task.id(), List.of(other)));
        assertEquals(List.of(other), repository.findById(task.id()).orElseThrow().invitations());
    }

    @Test
    void invitationsOfUnknownTaskAreNotSaved() {
        assertFalse(repository.saveInvitations(UUID.randomUUID(), List.of()));
    }

    @Test
    void findByExecutorReturnsInvitations() {
        TaskListing task = repository.create(author, details("Решить матан"));
        repository.saveInvitations(task.id(), List.of(other));
        assertEquals(List.of(repository.findById(task.id()).orElseThrow()), repository.findByExecutor(other));
    }

    @Test
    void findByStatusReturnsTasksInThatStatus() {
        TaskListing first = repository.create(author, details("Решить матан"));
        TaskListing second = repository.create(author, details("Починить кран"));
        TaskListing cancelled = repository.create(author, details("Отменённое"));
        repository.withdraw(cancelled.id(), author);
        List<TaskListing> found = repository.findByStatus(TaskListing.Status.OPEN);
        assertEquals(2, found.size());
        assertTrue(found.contains(repository.findById(first.id()).orElseThrow()));
        assertTrue(found.contains(repository.findById(second.id()).orElseThrow()));
        assertEquals(1, repository.findByStatus(TaskListing.Status.CANCELLED).size());
    }

    @Test
    void reviewStatusSetsSubmissionTime() {
        TaskListing task = repository.create(author, details("Решить матан"));
        OffsetDateTime before = OffsetDateTime.now();
        repository.changeStatus(task.id(), TaskListing.Status.OPEN, TaskListing.Status.IN_REVIEW, other);
        OffsetDateTime submitted = repository.findById(task.id()).orElseThrow().submittedAt();
        assertFalse(submitted.isBefore(before));
    }

    @Test
    void disputeIsOpenedAndClearedByNextStatus() {
        TaskListing task = repository.create(author, details("Решить матан"));
        repository.changeStatus(task.id(), TaskListing.Status.OPEN, TaskListing.Status.IN_PROGRESS, other);
        TaskListing.Dispute dispute = new TaskListing.Dispute(author, "Срыв срока");
        assertTrue(repository.openDispute(task.id(), TaskListing.Status.IN_PROGRESS, dispute));
        TaskListing disputed = repository.findById(task.id()).orElseThrow();
        assertEquals(TaskListing.Status.DISPUTED, disputed.status());
        assertEquals(other, disputed.assigneeId());
        assertEquals(dispute, disputed.dispute());
        repository.changeStatus(task.id(), TaskListing.Status.DISPUTED, TaskListing.Status.IN_PROGRESS, other);
        assertNull(repository.findById(task.id()).orElseThrow().dispute());
    }

    @Test
    void disputeNeedsExpectedStatus() {
        TaskListing task = repository.create(author, details("Решить матан"));
        assertFalse(repository.openDispute(task.id(), TaskListing.Status.IN_REVIEW,
                new TaskListing.Dispute(author, "Спор")));
        assertFalse(repository.openDispute(UUID.randomUUID(), TaskListing.Status.OPEN,
                new TaskListing.Dispute(author, "Спор")));
        assertEquals(TaskListing.Status.OPEN, repository.findById(task.id()).orElseThrow().status());
    }
}
