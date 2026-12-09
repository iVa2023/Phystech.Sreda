package phystechsreda.controller.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.controller.common.Screen;
import phystechsreda.model.auth.User;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.moderation.InMemoryComplaintRepository;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.service.moderation.DefaultModerationService;
import phystechsreda.service.moderation.ModerationService;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestUsers;

class ModerationActionsTest extends ConsoleTest {
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryTasksRepository tasks = new InMemoryTasksRepository();
    private final InMemoryComplaintRepository complaints = new InMemoryComplaintRepository();
    private final ModerationService moderation = new DefaultModerationService(
            complaints, users, tasks, new InMemoryEventsRepository(), null,
            new DefaultNotificationService(new InMemoryNotificationRepository()));

    private User author;
    private User reader;
    private User moderator;
    private UUID task;

    @BeforeEach
    void createData() {
        author = TestUsers.user(1);
        reader = TestUsers.user(2);
        moderator = TestUsers.moderator(3);
        users.insert(TestUsers.stored(author));
        users.insert(TestUsers.stored(reader));
        users.insert(TestUsers.stored(moderator));
        TaskListing.Details details = new TaskListing.Details("Помочь с матаном", "Пределы", "Учёба",
                OffsetDateTime.now().plusDays(3), null, List.of(), null, TaskListing.RewardKind.FREE, null, null);
        task = tasks.create(author.id(), details).id();
    }

    @Test
    void titleDependsOnRole() {
        ModerationActions actions = new ModerationActions(moderation, screen());

        assertEquals("Пожаловаться", actions.title(reader));
        assertEquals("Скрыть объявление", actions.title(moderator));
    }

    @Test
    void userSendsComplaint() {
        Screen screen = screen("Спам");
        new ModerationActions(moderation, screen).perform(reader, ListingKind.TASK, task, "Задания");
        screen.open("после");

        assertTrue(output().contains("Жалобу рассмотрит модератор."));
        assertTrue(output().contains("Жалоба отправлена модератору."));
        assertEquals(1, complaints.findOpen().size());
    }

    @Test
    void moderatorHidesListing() {
        Screen screen = screen("Реклама");
        new ModerationActions(moderation, screen).perform(moderator, ListingKind.TASK, task, "Задания");
        screen.open("после");

        assertTrue(output().contains("Причину увидит автор."));
        assertTrue(output().contains("Объявление скрыто из каталога."));
        assertEquals("Реклама", tasks.findById(task).orElseThrow().hiddenReason());
    }

    @Test
    void errorIsShownAsNotice() {
        Screen screen = screen("Спам");
        new ModerationActions(moderation, screen).perform(author, ListingKind.TASK, task, "Задания");
        screen.open("после");

        assertTrue(output().contains("Нельзя пожаловаться на своё объявление."));
    }

    @Test
    void zeroCancelsComplaint() {
        new ModerationActions(moderation, screen("0")).perform(reader, ListingKind.TASK, task, "Задания");

        assertTrue(complaints.findOpen().isEmpty());
    }

    @Test
    void actionsNeedServiceAndScreen() {
        assertThrows(NullPointerException.class, () -> new ModerationActions(null, screen()));
        assertThrows(NullPointerException.class, () -> new ModerationActions(moderation, null));
    }
}
