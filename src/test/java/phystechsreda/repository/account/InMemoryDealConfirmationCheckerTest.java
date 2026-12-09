package phystechsreda.repository.account;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.events.InMemoryEventRegistrationRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;

class InMemoryDealConfirmationCheckerTest {
    private final InMemoryTasksRepository tasks = new InMemoryTasksRepository();
    private final InMemoryEventsRepository events = new InMemoryEventsRepository();
    private final InMemoryEventRegistrationRepository registrations = new InMemoryEventRegistrationRepository();
    private final InMemoryDealConfirmationChecker checker =
            new InMemoryDealConfirmationChecker(tasks, events, registrations);
    private final UUID ivan = UUID.randomUUID();
    private final UUID anna = UUID.randomUUID();

    private TaskListing task(TaskListing.Status status) {
        TaskListing task = tasks.create(ivan, new TaskListing.Details("Решить матан", "Описание", "Учёба",
                OffsetDateTime.now().plusDays(1), null, List.of(), null, TaskListing.RewardKind.FREE, null, null));
        tasks.changeStatus(task.id(), TaskListing.Status.OPEN, status, anna);
        return task;
    }

    @Test
    void recordedDealWorksBothWays() {
        checker.recordConfirmedDeal(ivan, anna);

        assertTrue(checker.hasConfirmedDealBetween(ivan, anna));
        assertTrue(checker.hasConfirmedDealBetween(anna, ivan));
    }

    @Test
    void usersWithoutDealAreNotConfirmed() {
        checker.recordConfirmedDeal(ivan, anna);

        assertFalse(checker.hasConfirmedDealBetween(ivan, UUID.randomUUID()));
    }

    @Test
    void nullUserIsNeverConfirmed() {
        assertFalse(checker.hasConfirmedDealBetween(null, anna));
        assertFalse(checker.hasConfirmedDealBetween(ivan, null));
    }

    @Test
    void recordRejectsNullUsers() {
        assertThrows(IllegalArgumentException.class, () -> checker.recordConfirmedDeal(null, anna));
        assertThrows(IllegalArgumentException.class, () -> checker.recordConfirmedDeal(ivan, null));
    }

    @Test
    void specificDealIsNotConfirmedEvenAfterRecord() {
        checker.recordConfirmedDeal(ivan, anna);

        assertFalse(checker.hasConfirmedDeal(UUID.randomUUID(), ivan, anna));
    }

    @Test
    void checkerWithoutTasksStillWorks() {
        InMemoryDealConfirmationChecker empty = new InMemoryDealConfirmationChecker();

        assertFalse(empty.hasConfirmedDeal(UUID.randomUUID(), ivan, anna));
        assertFalse(empty.hasConfirmedDealBetween(ivan, anna));
    }

    @Test
    void tasksAreRequired() {
        assertThrows(IllegalArgumentException.class, () -> new InMemoryDealConfirmationChecker(null));
    }

    @Test
    void completedTaskConfirmsThisDealBothWays() {
        TaskListing task = task(TaskListing.Status.COMPLETED);

        assertTrue(checker.hasConfirmedDeal(task.id(), ivan, anna));
        assertTrue(checker.hasConfirmedDeal(task.id(), anna, ivan));
    }

    @Test
    void unfinishedTaskIsNotDeal() {
        TaskListing task = task(TaskListing.Status.IN_REVIEW);

        assertFalse(checker.hasConfirmedDeal(task.id(), ivan, anna));
        assertFalse(checker.hasConfirmedDealBetween(ivan, anna));
    }

    @Test
    void otherUserHasNoDeal() {
        TaskListing task = task(TaskListing.Status.COMPLETED);

        assertFalse(checker.hasConfirmedDeal(task.id(), ivan, UUID.randomUUID()));
        assertFalse(checker.hasConfirmedDealBetween(ivan, UUID.randomUUID()));
    }

    @Test
    void missingIdsAreNeverConfirmed() {
        TaskListing task = task(TaskListing.Status.COMPLETED);

        assertFalse(checker.hasConfirmedDeal(null, ivan, anna));
        assertFalse(checker.hasConfirmedDeal(task.id(), null, anna));
        assertFalse(checker.hasConfirmedDeal(task.id(), ivan, null));
    }

    @Test
    void completedTaskConfirmsDealBetweenUsers() {
        task(TaskListing.Status.COMPLETED);

        assertTrue(checker.hasConfirmedDealBetween(ivan, anna));
        assertTrue(checker.hasConfirmedDealBetween(anna, ivan));
    }

    private EventListing finishedEvent(Integer capacity) {
        OffsetDateTime startsAt = OffsetDateTime.now().minusHours(3);
        EventListing event = events.create(ivan, new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб", startsAt, null, null, capacity));
        events.publish(event.id(), ivan);
        return event;
    }

    @Test
    void participantOfFinishedEventCanReviewOrganizer() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), anna);

        assertTrue(checker.hasConfirmedDeal(event.id(), anna, ivan));
        assertFalse(checker.hasConfirmedDealBetween(anna, ivan));
    }

    @Test
    void organizerIsNotParticipant() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), anna);

        assertFalse(checker.hasConfirmedDeal(event.id(), ivan, anna));
        assertFalse(checker.hasConfirmedDeal(event.id(), anna, UUID.randomUUID()));
    }

    @Test
    void waitingListIsNotParticipant() {
        EventListing event = finishedEvent(1);
        UUID late = UUID.randomUUID();
        registrations.add(event.id(), anna);
        registrations.add(event.id(), late);

        assertTrue(checker.hasConfirmedDeal(event.id(), anna, ivan));
        assertFalse(checker.hasConfirmedDeal(event.id(), late, ivan));
    }

    @Test
    void upcomingEventIsNotDeal() {
        OffsetDateTime startsAt = OffsetDateTime.now().plusDays(1);
        EventListing event = events.create(ivan, new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб", startsAt, startsAt.plusHours(2), null));
        events.publish(event.id(), ivan);
        registrations.add(event.id(), anna);

        assertFalse(checker.hasConfirmedDeal(event.id(), anna, ivan));
    }

    @Test
    void cancelledEventIsNotDeal() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), anna);
        events.cancel(event.id(), ivan, "Дождь");

        assertFalse(checker.hasConfirmedDeal(event.id(), anna, ivan));
    }

    @Test
    void eventRepositoriesAreRequired() {
        assertThrows(IllegalArgumentException.class,
                () -> new InMemoryDealConfirmationChecker(tasks, null, registrations));
        assertThrows(IllegalArgumentException.class,
                () -> new InMemoryDealConfirmationChecker(tasks, events, null));
    }
}
