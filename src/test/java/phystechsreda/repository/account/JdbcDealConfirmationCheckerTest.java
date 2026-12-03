package phystechsreda.repository.account;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.repository.common.Database;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcDealConfirmationCheckerTest {
    private final UUID customer = TestUsers.id(1);
    private final UUID assignee = TestUsers.id(2);
    private final UUID task = UUID.randomUUID();

    private DataSource source;
    private JdbcDealConfirmationChecker checker;

    @BeforeEach
    void prepareUsers() {
        source = TestDatabase.source();
        checker = new JdbcDealConfirmationChecker(source);
        TestDatabase.insert(source, TestUsers.user(1));
        TestDatabase.insert(source, TestUsers.user(2));
        TestDatabase.insert(source, TestUsers.user(3));
    }

    @Test
    void completedTaskConfirmsDealBothWays() throws SQLException {
        insertCompletedTask();

        assertTrue(checker.hasConfirmedDealBetween(customer, assignee));
        assertTrue(checker.hasConfirmedDealBetween(assignee, customer));
    }

    @Test
    void noTasksMeansNoDeal() {
        assertFalse(checker.hasConfirmedDealBetween(customer, assignee));
    }

    @Test
    void unfinishedTaskIsNotDeal() throws SQLException {
        insertTaskInProgress();

        assertFalse(checker.hasConfirmedDealBetween(customer, assignee));
    }

    @Test
    void otherUserHasNoDeal() throws SQLException {
        insertCompletedTask();

        assertFalse(checker.hasConfirmedDealBetween(customer, TestUsers.id(3)));
    }

    @Test
    void completedTaskConfirmsThisDeal() throws SQLException {
        insertCompletedTask();

        assertTrue(checker.hasConfirmedDeal(task, assignee, customer));
    }

    @Test
    void otherTaskIdIsNotConfirmed() throws SQLException {
        insertCompletedTask();

        assertFalse(checker.hasConfirmedDeal(UUID.randomUUID(), customer, assignee));
    }

    @Test
    void nullDealIdIsRejected() {
        assertThrows(NullPointerException.class, () -> checker.hasConfirmedDeal(null, customer, assignee));
    }

    @Test
    void nullSourceIsRejected() {
        assertThrows(NullPointerException.class, () -> new JdbcDealConfirmationChecker(null));
    }

    @Test
    void checkFailsWhenDatabaseIsDown() {
        DataSource closed = Database.dataSource("jdbc:postgresql://localhost:1/sreda_test", "sreda", "sreda");
        JdbcDealConfirmationChecker closedChecker = new JdbcDealConfirmationChecker(closed);

        assertThrows(IllegalStateException.class, () -> closedChecker.hasConfirmedDealBetween(customer, assignee));
    }

    private void insertCompletedTask() throws SQLException {
        insertTask("INSERT INTO tasks (id, customer_id, assignee_id, title, description, category, deadline_at, "
                + "reward_kind, status, submitted_at, completed_at) VALUES (?, ?, ?, 'Задание', 'Описание', "
                + "'Учёба', CURRENT_TIMESTAMP, 'FREE', 'COMPLETED', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
    }

    private void insertTaskInProgress() throws SQLException {
        insertTask("INSERT INTO tasks (id, customer_id, assignee_id, title, description, category, deadline_at, "
                + "reward_kind, status) VALUES (?, ?, ?, 'Задание', 'Описание', "
                + "'Учёба', CURRENT_TIMESTAMP, 'FREE', 'IN_PROGRESS')");
    }

    private void insertTask(String sql) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, task);
            statement.setObject(2, customer);
            statement.setObject(3, assignee);
            statement.executeUpdate();
        }
    }
}
