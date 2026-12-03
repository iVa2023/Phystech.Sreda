package phystechsreda.controller.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.moderation.Complaint;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.moderation.InMemoryComplaintRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.service.moderation.DefaultModerationService;
import phystechsreda.service.moderation.ModerationService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestUsers;

class ModerationControllerTest extends ConsoleTest {
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryTasksRepository tasks = new InMemoryTasksRepository();
    private final InMemoryComplaintRepository complaints = new InMemoryComplaintRepository();
    private final ModerationService moderation = new DefaultModerationService(
            complaints, users, tasks, new InMemoryEventsRepository(), null);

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
    void moderatorHidesListingFromComplaint() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");

        open("1", "1", "1", "Реклама");

        assertTrue(output().contains("Задание «Помочь с матаном» — Спам"));
        assertTrue(output().contains("Пожаловался"));
        assertTrue(output().contains("Объявление скрыто, жалобы на него закрыты."));
        assertTrue(output().contains("Новых жалоб нет."));
        assertEquals("Реклама", tasks.findById(task).orElseThrow().hiddenReason());
    }

    @Test
    void moderatorRejectsComplaint() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");

        open("1", "1", "3");

        assertTrue(output().contains("Жалоба отклонена."));
        assertNull(tasks.findById(task).orElseThrow().hiddenReason());
        assertTrue(complaints.findOpen().isEmpty());
    }

    @Test
    void moderatorBlocksAuthorFromComplaint() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");

        open("1", "1", "2", "Обман");

        assertTrue(output().contains("Автор заблокирован, его объявления пропали из каталогов."));
        assertEquals("Обман", users.findById(author.id()).orElseThrow().user().blockReason());
    }

    @Test
    void emptyReasonIsAskedAgainAndZeroCancels() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");

        open("1", "1", "1", "", "0", "0");

        assertTrue(output().contains("Причина не может быть пустой."));
        assertNull(tasks.findById(task).orElseThrow().hiddenReason());
    }

    @Test
    void hiddenListingShowsReasonAndCurrentState() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");
        tasks.hide(task, "Реклама");

        open("1", "1", "0", "0");

        assertTrue(output().contains("скрыто: Реклама"));
    }

    @Test
    void complaintAboutDeletedListingIsMarked() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");
        complaints.save(new Complaint(UUID.randomUUID(), ListingKind.EVENT,
                UUID.randomUUID(), reader.id(), "Пропало", OffsetDateTime.now()));

        open("1");

        assertTrue(output().contains("Событие (не найдено) — Пропало"));
    }

    @Test
    void moderatorRestoresHiddenListing() {
        tasks.hide(task, "Реклама");

        open("2", "1", "1");

        assertTrue(output().contains("Задание «Помочь с матаном» — Реклама"));
        assertTrue(output().contains("Объявление снова в каталоге."));
        assertTrue(output().contains("Скрытых объявлений нет."));
        assertNull(tasks.findById(task).orElseThrow().hiddenReason());
    }

    @Test
    void moderatorBlocksAndUnblocksUser() {
        open("3", "user01@phystech.edu", "1", "Обман", "1");

        assertTrue(output().contains("Статус                   активен"));
        assertTrue(output().contains("Пользователь заблокирован."));
        assertTrue(output().contains("заблокирован: Обман"));
        assertTrue(output().contains("Пользователь разблокирован."));
        assertTrue(!users.findById(author.id()).orElseThrow().user().blocked());
    }

    @Test
    void cancelledBlockKeepsUserActive() {
        open("3", "user01@phystech.edu", "1", "0");

        assertTrue(!users.findById(author.id()).orElseThrow().user().blocked());
    }

    @Test
    void unknownEmailShowsMessage() {
        open("3", "nobody@phystech.edu");

        assertTrue(output().contains("Пользователь с такой почтой не найден."));
    }

    @Test
    void moderatorCannotBlockHimself() {
        open("3", "moderator03@phystech.edu", "1", "Обман");

        assertTrue(output().contains("Роль                     модератор"));
        assertTrue(output().contains("Нельзя заблокировать самого себя."));
    }

    @Test
    void cancelledUserSearchReturnsToMenu() {
        open("3", "0");

        assertTrue(output().contains("Модерация / Пользователи"));
    }

    @Test
    void controllerNeedsServiceAndScreen() {
        assertThrows(NullPointerException.class, () -> new ModerationController(null, screen()));
        assertThrows(NullPointerException.class, () -> new ModerationController(moderation, null));
    }

    private void open(String... input) {
        new ModerationController(moderation, screen(input)).open(moderator);
    }
}
