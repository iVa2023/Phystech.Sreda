package phystechsreda.repository.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcTasksRepositoryTest {
    private final User author = TestUsers.user(1);
    private final User other = TestUsers.user(2);
    private final OffsetDateTime deadline = OffsetDateTime.now().plusDays(1).truncatedTo(ChronoUnit.MINUTES);
    private JdbcTasksRepository repository;

    @BeforeEach
    void prepareDatabase() {
        DataSource source = TestDatabase.source();
        TestDatabase.insert(source, author);
        TestDatabase.insert(source, other);
        repository = new JdbcTasksRepository(source);
    }

    private TaskListing.Details paid(String title) {
        return new TaskListing.Details(title, "Разобрать лабораторную", "Программирование", deadline,
                "6-412", List.of("JAVA", "PYTHON"), new BigDecimal("4.50"), TaskListing.RewardKind.PAID,
                new BigDecimal("300.00"), null);
    }

    private TaskListing.Details barter(String title) {
        return new TaskListing.Details(title, "Разобрать лабораторную", "Учёба", deadline,
                null, List.of(), null, TaskListing.RewardKind.BARTER, null, "настольная игра");
    }

    @Test
    void createdTaskIsOpen() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        assertEquals(TaskListing.Status.OPEN, task.status());
        assertEquals(author.id(), task.customerId());
        assertNull(task.assigneeId());
        assertNull(task.hiddenReason());
    }

    @Test
    void createdTaskKeepsAllDetails() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        TaskListing.Details details = repository.findById(task.id()).orElseThrow().details();
        assertEquals("Помочь с Java", details.title());
        assertEquals("6-412", details.room());
        assertEquals(List.of("JAVA", "PYTHON"), details.requiredSkills());
        assertEquals(new BigDecimal("4.50"), details.minRating());
        assertEquals(new BigDecimal("300.00"), details.price());
        assertTrue(deadline.isEqual(details.deadlineAt()));
    }

    @Test
    void barterTaskKeepsOffer() {
        TaskListing task = repository.create(author.id(), barter("Решить матан"));
        TaskListing.Details details = repository.findById(task.id()).orElseThrow().details();
        assertEquals(TaskListing.RewardKind.BARTER, details.rewardKind());
        assertEquals("настольная игра", details.barterDescription());
        assertNull(details.price());
    }

    @Test
    void unknownTaskIsNotFound() {
        assertTrue(repository.findById(UUID.randomUUID()).isEmpty());
    }

    @Test
    void taskOfUnknownCustomerIsRejected() {
        assertThrows(IllegalStateException.class, () -> repository.create(TestUsers.id(9), paid("Помочь с Java")));
    }

    @Test
    void findByAuthorReturnsOnlyAuthorTasks() {
        repository.create(author.id(), paid("Помочь с Java"));
        repository.create(other.id(), barter("Решить матан"));
        List<TaskListing> found = repository.findByAuthor(author.id());
        assertEquals(1, found.size());
        assertEquals("Помочь с Java", found.getFirst().details().title());
    }

    @Test
    void findVisibleReturnsOpenTasks() {
        repository.create(author.id(), paid("Помочь с Java"));
        repository.create(other.id(), barter("Решить матан"));
        assertEquals(2, repository.findVisible(10, 0).size());
    }

    @Test
    void findVisibleSkipsCancelledTasks() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        repository.withdraw(task.id(), author.id());
        assertTrue(repository.findVisible(10, 0).isEmpty());
    }

    @Test
    void findVisibleSkipsHiddenTasks() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        repository.hide(task.id(), "Спам");
        assertTrue(repository.findVisible(10, 0).isEmpty());
    }

    @Test
    void findVisibleUsesOffset() {
        repository.create(author.id(), paid("Помочь с Java"));
        repository.create(other.id(), barter("Решить матан"));
        assertEquals(1, repository.findVisible(10, 1).size());
    }

    @Test
    void findVisibleRejectsNegativeOffset() {
        assertThrows(IllegalArgumentException.class, () -> repository.findVisible(10, -1));
    }

    @Test
    void authorCanUpdateTask() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        TaskListing updated = repository.update(task.id(), author.id(), barter("Решить матан")).orElseThrow();
        assertEquals("Решить матан", updated.details().title());
        assertEquals(TaskListing.RewardKind.BARTER, updated.details().rewardKind());
    }

    @Test
    void otherUserCannotUpdateTask() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        assertTrue(repository.update(task.id(), other.id(), barter("Решить матан")).isEmpty());
    }

    @Test
    void authorCanWithdrawTask() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        assertTrue(repository.withdraw(task.id(), author.id()));
        assertEquals(TaskListing.Status.CANCELLED, repository.findById(task.id()).orElseThrow().status());
    }

    @Test
    void otherUserCannotWithdrawTask() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        assertFalse(repository.withdraw(task.id(), other.id()));
    }

    @Test
    void hiddenTaskAppearsInHiddenList() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        assertTrue(repository.hide(task.id(), "Спам"));
        List<TaskListing> hidden = repository.findHidden();
        assertEquals(1, hidden.size());
        assertEquals("Спам", hidden.getFirst().hiddenReason());
    }

    @Test
    void restoredTaskIsVisibleAgain() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        repository.hide(task.id(), "Спам");
        assertTrue(repository.restore(task.id()));
        assertEquals(1, repository.findVisible(10, 0).size());
    }

    @Test
    void unknownTaskCannotBeHidden() {
        assertFalse(repository.hide(UUID.randomUUID(), "Спам"));
    }
}
