package phystechsreda.repository.account;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.events.EventListing;
import phystechsreda.repository.common.Database;
import phystechsreda.repository.events.JdbcEventRegistrationRepository;
import phystechsreda.repository.events.JdbcEventsRepository;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcDealConfirmationCheckerTest {
    private final UUID customer = TestUsers.id(1);
    private final UUID assignee = TestUsers.id(2);
    private final UUID task = UUID.randomUUID();

    private DataSource source;
    private JdbcDealConfirmationChecker checker;
    private JdbcEventsRepository events;
    private JdbcEventRegistrationRepository registrations;

    @BeforeEach
    void prepareUsers() {
        source = TestDatabase.source();
        checker = new JdbcDealConfirmationChecker(source);
        events = new JdbcEventsRepository(source);
        registrations = new JdbcEventRegistrationRepository(source);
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

    @Test
    void participantOfFinishedEventCanReviewOrganizer() {
        UUID event = finishedEvent(null);
        registrations.add(event, assignee);

        assertTrue(checker.hasConfirmedDeal(event, assignee, customer));
        assertFalse(checker.hasConfirmedDeal(event, customer, assignee));
        assertFalse(checker.hasConfirmedDealBetween(assignee, customer));
    }

    @Test
    void waitingListIsNotParticipant() {
        UUID event = finishedEvent(1);
        registrations.add(event, assignee);
        registrations.add(event, TestUsers.id(3));

        assertTrue(checker.hasConfirmedDeal(event, assignee, customer));
        assertFalse(checker.hasConfirmedDeal(event, TestUsers.id(3), customer));
    }

    @Test
    void upcomingEventIsNotDeal() {
        OffsetDateTime startsAt = OffsetDateTime.now().plusDays(1);
        UUID event = events.create(customer, new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб", startsAt, startsAt.plusHours(2), null)).id();
        events.publish(event, customer);
        registrations.add(event, assignee);

        assertFalse(checker.hasConfirmedDeal(event, assignee, customer));
    }

    @Test
    void cancelledEventIsNotDeal() {
        UUID event = finishedEvent(null);
        registrations.add(event, assignee);
        events.cancel(event, customer, "Дождь");

        assertFalse(checker.hasConfirmedDeal(event, assignee, customer));
    }

    @Test
    void dealCheckFailsWhenDatabaseIsDown() {
        DataSource closed = Database.dataSource("jdbc:postgresql://localhost:1/sreda_test", "sreda", "sreda");
        JdbcDealConfirmationChecker closedChecker = new JdbcDealConfirmationChecker(closed);

        assertThrows(IllegalStateException.class, () -> closedChecker.hasConfirmedDeal(task, customer, assignee));
    }

    private UUID finishedEvent(Integer capacity) {
        OffsetDateTime startsAt = OffsetDateTime.now().minusHours(3);
        UUID event = events.create(customer, new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб", startsAt, null, null, capacity)).id();
        events.publish(event, customer);
        return event;
    }
}
