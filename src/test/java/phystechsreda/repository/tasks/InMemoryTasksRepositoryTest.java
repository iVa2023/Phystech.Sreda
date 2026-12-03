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
}
