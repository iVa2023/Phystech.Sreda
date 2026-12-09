package phystechsreda.repository.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.common.Database;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcTasksRepositoryTest {
    private final User author = TestUsers.user(1);
    private final User other = TestUsers.user(2);
    private final OffsetDateTime deadline = OffsetDateTime.now().plusDays(1).truncatedTo(ChronoUnit.MINUTES);
    private final User executor = TestUsers.user(3);
    private DataSource source;
    private JdbcTasksRepository repository;

    @BeforeEach
    void prepareDatabase() {
        source = TestDatabase.source();
        TestDatabase.insert(source, executor);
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

    private boolean move(TaskListing task, TaskListing.Status from, TaskListing.Status to, UUID assignee) {
        return repository.changeStatus(task.id(), from, to, assignee);
    }

    private TaskListing reload(TaskListing task) {
        return repository.findById(task.id()).orElseThrow();
    }

    @Test
    void newTaskHasNoApplications() {
        assertTrue(repository.create(author.id(), paid("Помочь с Java")).applications().isEmpty());
    }

    @Test
    void applicationsAreSavedAndRead() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        List<TaskListing.Application> applications = List.of(
                new TaskListing.Application(other.id(), "Сделаю «быстро», \"честно\""),
                new TaskListing.Application(executor.id(), ""));
        assertTrue(repository.saveApplications(task.id(), applications));
        assertEquals(applications, reload(task).applications());
    }

    @Test
    void applicationsOfUnknownTaskAreNotSaved() {
        assertFalse(repository.saveApplications(UUID.randomUUID(), List.of()));
    }

    @Test
    void brokenApplicationsCannotBeRead() throws SQLException {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        try (Connection connection = source.getConnection()) {
            connection.createStatement().executeUpdate("UPDATE tasks SET applications = '[1]'");
        }
        assertThrows(IllegalStateException.class, () -> repository.findById(task.id()));
    }

    @Test
    void findByExecutorReturnsAppliedAndAssignedTasks() {
        TaskListing applied = repository.create(author.id(), paid("Помочь с Java"));
        TaskListing assigned = repository.create(author.id(), barter("Решить матан"));
        repository.create(author.id(), barter("Чужое задание"));
        repository.saveApplications(applied.id(), List.of(new TaskListing.Application(executor.id(), "")));
        move(assigned, TaskListing.Status.OPEN, TaskListing.Status.IN_PROGRESS, executor.id());
        List<TaskListing> found = repository.findByExecutor(executor.id());
        assertEquals(2, found.size());
        assertTrue(found.contains(reload(applied)));
        assertTrue(found.contains(reload(assigned)));
    }

    @Test
    void findByExecutorSkipsOtherApplicants() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        repository.saveApplications(task.id(), List.of(new TaskListing.Application(other.id(), "")));
        assertTrue(repository.findByExecutor(executor.id()).isEmpty());
    }

    @Test
    void wholeDealPassesDatabaseChecks() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        assertTrue(move(task, TaskListing.Status.OPEN, TaskListing.Status.IN_PROGRESS, executor.id()));
        assertTrue(move(task, TaskListing.Status.IN_PROGRESS, TaskListing.Status.IN_REVIEW, executor.id()));
        assertTrue(move(task, TaskListing.Status.IN_REVIEW, TaskListing.Status.REWORK, executor.id()));
        assertTrue(move(task, TaskListing.Status.REWORK, TaskListing.Status.IN_REVIEW, executor.id()));
        assertTrue(move(task, TaskListing.Status.IN_REVIEW, TaskListing.Status.COMPLETED, executor.id()));
        TaskListing done = reload(task);
        assertEquals(TaskListing.Status.COMPLETED, done.status());
        assertEquals(executor.id(), done.assigneeId());
    }

    @Test
    void refusedTaskIsReopenedWithoutAssignee() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        move(task, TaskListing.Status.OPEN, TaskListing.Status.IN_PROGRESS, executor.id());
        assertTrue(move(task, TaskListing.Status.IN_PROGRESS, TaskListing.Status.REOPENED, null));
        TaskListing reopened = reload(task);
        assertEquals(TaskListing.Status.REOPENED, reopened.status());
        assertNull(reopened.assigneeId());
        assertEquals(1, repository.findVisible(10, 0).size());
    }

    @Test
    void statusChangeNeedsExpectedStatus() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        assertFalse(move(task, TaskListing.Status.IN_REVIEW, TaskListing.Status.COMPLETED, executor.id()));
        assertEquals(TaskListing.Status.OPEN, reload(task).status());
    }

    @Test
    void deadlineIsChanged() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        OffsetDateTime later = deadline.plusDays(5);
        assertTrue(repository.changeDeadline(task.id(), later));
        assertTrue(later.isEqual(reload(task).details().deadlineAt()));
    }

    @Test
    void newMethodsFailWhenDatabaseIsDown() {
        JdbcTasksRepository closed = new JdbcTasksRepository(
                Database.dataSource("jdbc:postgresql://localhost:1/sreda", "sreda", "sreda"));
        assertThrows(IllegalStateException.class, () -> closed.findByExecutor(executor.id()));
        assertThrows(IllegalStateException.class, () -> closed.changeDeadline(executor.id(), deadline));
        assertThrows(IllegalStateException.class, () -> closed.findByStatus(TaskListing.Status.DISPUTED));
    }

    @Test
    void invitationsAreSavedAndRead() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        assertTrue(repository.saveInvitations(task.id(), List.of(other.id(), executor.id())));
        assertEquals(List.of(other.id(), executor.id()), reload(task).invitations());
    }

    @Test
    void invitationsOfUnknownTaskAreNotSaved() {
        assertFalse(repository.saveInvitations(UUID.randomUUID(), List.of()));
    }

    @Test
    void findByExecutorReturnsInvitations() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        repository.saveInvitations(task.id(), List.of(executor.id()));
        assertEquals(List.of(reload(task)), repository.findByExecutor(executor.id()));
        assertTrue(repository.findByExecutor(other.id()).isEmpty());
    }

    @Test
    void findByStatusReturnsOnlyThatStatus() {
        TaskListing open = repository.create(author.id(), paid("Помочь с Java"));
        TaskListing working = repository.create(author.id(), barter("Решить матан"));
        move(working, TaskListing.Status.OPEN, TaskListing.Status.IN_PROGRESS, executor.id());
        assertEquals(List.of(reload(open)), repository.findByStatus(TaskListing.Status.OPEN));
        assertEquals(List.of(reload(working)), repository.findByStatus(TaskListing.Status.IN_PROGRESS));
        assertTrue(repository.findByStatus(TaskListing.Status.DISPUTED).isEmpty());
    }

    @Test
    void reviewStatusSetsSubmissionTime() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        assertNull(task.submittedAt());
        move(task, TaskListing.Status.OPEN, TaskListing.Status.IN_PROGRESS, executor.id());
        move(task, TaskListing.Status.IN_PROGRESS, TaskListing.Status.IN_REVIEW, executor.id());
        assertTrue(reload(task).submittedAt().isAfter(OffsetDateTime.now().minusMinutes(1)));
    }

    @Test
    void disputeIsSavedAndClearedByNextStatus() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        move(task, TaskListing.Status.OPEN, TaskListing.Status.IN_PROGRESS, executor.id());
        TaskListing.Dispute dispute = new TaskListing.Dispute(author.id(), "Срыв срока: не выходит на связь");
        assertTrue(repository.openDispute(task.id(), TaskListing.Status.IN_PROGRESS, dispute));
        TaskListing disputed = reload(task);
        assertEquals(TaskListing.Status.DISPUTED, disputed.status());
        assertEquals(executor.id(), disputed.assigneeId());
        assertEquals(dispute, disputed.dispute());
        assertTrue(move(task, TaskListing.Status.DISPUTED, TaskListing.Status.COMPLETED, executor.id()));
        assertNull(reload(task).dispute());
        assertEquals(TaskListing.Status.COMPLETED, reload(task).status());
    }

    @Test
    void disputeNeedsExpectedStatus() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        assertFalse(repository.openDispute(task.id(), TaskListing.Status.IN_REVIEW,
                new TaskListing.Dispute(author.id(), "Спор")));
        assertNull(reload(task).dispute());
    }

    @Test
    void disputedTaskCanBeCancelled() {
        TaskListing task = repository.create(author.id(), paid("Помочь с Java"));
        move(task, TaskListing.Status.OPEN, TaskListing.Status.IN_PROGRESS, executor.id());
        move(task, TaskListing.Status.IN_PROGRESS, TaskListing.Status.IN_REVIEW, executor.id());
        repository.openDispute(task.id(), TaskListing.Status.IN_REVIEW, new TaskListing.Dispute(executor.id(), "Спор"));
        assertTrue(move(task, TaskListing.Status.DISPUTED, TaskListing.Status.CANCELLED, null));
        assertNull(reload(task).assigneeId());
    }
}
