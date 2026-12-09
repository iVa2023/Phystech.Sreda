package phystechsreda.service.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.auth.User;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.moderation.Complaint;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.model.moderation.ModeratedListing;
import phystechsreda.model.notifications.Notification;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.moderation.InMemoryComplaintRepository;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.service.notifications.NotificationService;
import phystechsreda.support.TestUsers;

class DefaultModerationServiceTest {
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryTasksRepository tasks = new InMemoryTasksRepository();
    private final InMemoryEventsRepository events = new InMemoryEventsRepository();
    private final InMemoryComplaintRepository complaints = new InMemoryComplaintRepository();
    private final NotificationService notifications =
            new DefaultNotificationService(new InMemoryNotificationRepository());
    private final ModerationService moderation =
            new DefaultModerationService(complaints, users, tasks, events, null, notifications);

    private User author;
    private User reader;
    private User moderator;
    private UUID task;

    @BeforeEach
    void createUsersAndTask() {
        author = TestUsers.user(1);
        reader = TestUsers.user(2);
        moderator = TestUsers.moderator(3);
        users.insert(TestUsers.stored(author));
        users.insert(TestUsers.stored(reader));
        users.insert(TestUsers.stored(moderator));
        task = createTask(author.id());
    }

    @Test
    void complaintIsSavedAndShownToModerator() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "  Спам  ");

        List<Complaint> open = moderation.findOpenComplaints(moderator.id());

        assertEquals(1, open.size());
        assertEquals("Спам", open.getFirst().reason());
        assertEquals(reader.id(), open.getFirst().authorId());
    }

    @Test
    void complaintNeedsReason() {
        assertThrows(IllegalArgumentException.class,
                () -> moderation.complain(reader.id(), ListingKind.TASK, task, " "));
        assertThrows(IllegalArgumentException.class,
                () -> moderation.complain(reader.id(), ListingKind.TASK, task, null));
        assertThrows(IllegalArgumentException.class,
                () -> moderation.complain(reader.id(), ListingKind.TASK, task, "а".repeat(501)));
    }

    @Test
    void authorCannotComplainAboutOwnListing() {
        assertThrows(IllegalStateException.class,
                () -> moderation.complain(author.id(), ListingKind.TASK, task, "Спам"));
    }

    @Test
    void secondComplaintFromSameUserIsRejected() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");

        assertThrows(IllegalStateException.class,
                () -> moderation.complain(reader.id(), ListingKind.TASK, task, "Опять спам"));
    }

    @Test
    void complaintAboutMissingListingIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> moderation.complain(reader.id(), ListingKind.TASK, UUID.randomUUID(), "Спам"));
        assertThrows(IllegalArgumentException.class,
                () -> moderation.complain(reader.id(), ListingKind.EVENT, UUID.randomUUID(), "Спам"));
    }

    @Test
    void goodsNeedDatabase() {
        assertThrows(IllegalStateException.class,
                () -> moderation.complain(reader.id(), ListingKind.GOOD, UUID.randomUUID(), "Спам"));
        assertThrows(IllegalStateException.class,
                () -> moderation.findListing(ListingKind.GOOD, UUID.randomUUID()));
    }

    @Test
    void onlyModeratorSeesComplaints() {
        assertThrows(IllegalStateException.class, () -> moderation.findOpenComplaints(reader.id()));
        assertThrows(IllegalStateException.class, () -> moderation.findOpenComplaints(null));
        assertThrows(IllegalStateException.class, () -> moderation.findOpenComplaints(UUID.randomUUID()));
    }

    @Test
    void hiddenTaskLeavesCatalogAndClosesComplaints() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");

        moderation.hide(moderator.id(), ListingKind.TASK, task, "Реклама");

        assertTrue(tasks.findVisible(10, 0).isEmpty());
        assertEquals("Реклама", tasks.findById(task).orElseThrow().hiddenReason());
        assertTrue(moderation.findOpenComplaints(moderator.id()).isEmpty());
    }

    @Test
    void hiddenListingCanBeRestored() {
        moderation.hide(moderator.id(), ListingKind.TASK, task, "Реклама");

        moderation.restore(moderator.id(), ListingKind.TASK, task);

        assertNull(tasks.findById(task).orElseThrow().hiddenReason());
        assertEquals(1, tasks.findVisible(10, 0).size());
    }

    @Test
    void listingCannotBeHiddenTwiceOrRestoredWhenVisible() {
        assertThrows(IllegalStateException.class, () -> moderation.restore(moderator.id(), ListingKind.TASK, task));
        moderation.hide(moderator.id(), ListingKind.TASK, task, "Реклама");
        assertThrows(IllegalStateException.class,
                () -> moderation.hide(moderator.id(), ListingKind.TASK, task, "Ещё раз"));
    }

    @Test
    void hidingNeedsModeratorAndReason() {
        assertThrows(IllegalStateException.class,
                () -> moderation.hide(reader.id(), ListingKind.TASK, task, "Реклама"));
        assertThrows(IllegalArgumentException.class,
                () -> moderation.hide(moderator.id(), ListingKind.TASK, task, ""));
        assertThrows(IllegalStateException.class, () -> moderation.restore(reader.id(), ListingKind.TASK, task));
    }

    @Test
    void eventCanBeHiddenAndRestored() {
        UUID event = createEvent(author.id());

        moderation.hide(moderator.id(), ListingKind.EVENT, event, "Опасно");
        ModeratedListing hidden = moderation.findListing(ListingKind.EVENT, event);
        moderation.restore(moderator.id(), ListingKind.EVENT, event);

        assertEquals("Опасно", hidden.hiddenReason());
        assertEquals("Квиз", hidden.title());
        assertNull(events.findById(event).orElseThrow().hiddenReason());
    }

    @Test
    void hiddenListShowsTasksAndEvents() {
        UUID event = createEvent(author.id());
        moderation.hide(moderator.id(), ListingKind.TASK, task, "Реклама");
        moderation.hide(moderator.id(), ListingKind.EVENT, event, "Опасно");

        List<ModeratedListing> hidden = moderation.findHidden(moderator.id());

        assertEquals(2, hidden.size());
        assertEquals(ListingKind.TASK, hidden.get(0).kind());
        assertEquals(ListingKind.EVENT, hidden.get(1).kind());
        assertThrows(IllegalStateException.class, () -> moderation.findHidden(reader.id()));
    }

    @Test
    void rejectedComplaintsDisappear() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");

        moderation.closeComplaints(moderator.id(), task, "Жалоба отклонена");

        assertTrue(moderation.findOpenComplaints(moderator.id()).isEmpty());
        assertThrows(IllegalStateException.class,
                () -> moderation.closeComplaints(reader.id(), task, "Жалоба отклонена"));
    }

    @Test
    void moderatorFindsUserByEmail() {
        User found = moderation.findUser(moderator.id(), "  USER01@phystech.edu ");

        assertEquals(author.id(), found.id());
        assertThrows(IllegalArgumentException.class, () -> moderation.findUser(moderator.id(), "nobody@phystech.edu"));
        assertThrows(IllegalArgumentException.class, () -> moderation.findUser(moderator.id(), (String) null));
        assertThrows(IllegalStateException.class, () -> moderation.findUser(reader.id(), "user01@phystech.edu"));
        assertThrows(IllegalArgumentException.class, () -> moderation.findUser(UUID.randomUUID()));
    }

    @Test
    void blockedUserCanBeUnblocked() {
        moderation.block(moderator.id(), author.id(), "Обман");
        assertEquals("Обман", moderation.findUser(author.id()).blockReason());

        moderation.unblock(moderator.id(), author.id());

        assertTrue(!moderation.findUser(author.id()).blocked());
    }

    @Test
    void blockingHasRules() {
        assertThrows(IllegalStateException.class, () -> moderation.block(reader.id(), author.id(), "Обман"));
        assertThrows(IllegalArgumentException.class, () -> moderation.block(moderator.id(), author.id(), " "));
        assertThrows(IllegalStateException.class, () -> moderation.block(moderator.id(), moderator.id(), "Обман"));
        User otherModerator = TestUsers.moderator(4);
        users.insert(TestUsers.stored(otherModerator));
        assertThrows(IllegalStateException.class, () -> moderation.block(moderator.id(), otherModerator.id(), "Обман"));
        moderation.block(moderator.id(), author.id(), "Обман");
        assertThrows(IllegalStateException.class, () -> moderation.block(moderator.id(), author.id(), "Обман"));
        assertThrows(IllegalStateException.class, () -> moderation.unblock(moderator.id(), reader.id()));
    }

    @Test
    void serviceNeedsRepositories() {
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultModerationService(null, users, tasks, events, null, notifications));
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultModerationService(complaints, null, tasks, events, null, notifications));
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultModerationService(complaints, users, null, events, null, notifications));
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultModerationService(complaints, users, tasks, null, null, notifications));
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultModerationService(complaints, users, tasks, events, null, null));
    }

    @Test
    void authorLearnsWhyListingIsHidden() {
        moderation.hide(moderator.id(), ListingKind.TASK, task, "Реклама");

        assertEquals(List.of("Задание «Помочь с матаном»: модератор скрыл объявление. Причина: Реклама"),
                texts(author));
    }

    @Test
    void authorLearnsListingIsBack() {
        UUID event = createEvent(author.id());
        moderation.hide(moderator.id(), ListingKind.EVENT, event, "Опасно");

        moderation.restore(moderator.id(), ListingKind.EVENT, event);

        assertEquals("Событие «Квиз»: модератор вернул объявление в каталог", texts(author).getFirst());
    }

    @Test
    void complainantLearnsListingIsHidden() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");

        moderation.hide(moderator.id(), ListingKind.TASK, task, "Реклама");

        assertEquals(List.of("Задание «Помочь с матаном»: ваша жалоба рассмотрена. Объявление скрыто: Реклама"),
                texts(reader));
    }

    @Test
    void complainantLearnsComplaintIsRejected() {
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");

        moderation.closeComplaints(moderator.id(), task, "Жалоба отклонена");

        assertEquals(List.of("Задание «Помочь с матаном»: ваша жалоба рассмотрена. Жалоба отклонена"), texts(reader));
        assertTrue(texts(author).isEmpty());
    }

    @Test
    void everyComplainantLearnsAuthorIsBlocked() {
        User third = TestUsers.user(4);
        users.insert(TestUsers.stored(third));
        moderation.complain(reader.id(), ListingKind.TASK, task, "Спам");
        moderation.complain(third.id(), ListingKind.TASK, task, "Обман");

        moderation.block(moderator.id(), author.id(), "Обман");
        moderation.closeComplaints(moderator.id(), task, "Автор заблокирован: Обман");

        String text = "Задание «Помочь с матаном»: ваша жалоба рассмотрена. Автор заблокирован: Обман";
        assertEquals(List.of(text), texts(reader));
        assertEquals(List.of(text), texts(third));
    }

    @Test
    void closingWithoutComplaintsSendsNothing() {
        moderation.closeComplaints(moderator.id(), task, "Жалоба отклонена");

        assertTrue(texts(reader).isEmpty());
        assertTrue(texts(author).isEmpty());
    }

    @Test
    void unblockedUserIsNotified() {
        moderation.block(moderator.id(), author.id(), "Обман");

        moderation.unblock(moderator.id(), author.id());

        assertEquals(List.of("Модератор разблокировал ваш аккаунт"), texts(author));
    }

    private List<String> texts(User user) {
        List<String> texts = new ArrayList<>();
        for (Notification notification : notifications.findAll(user.id())) {
            texts.add(notification.text());
        }
        return texts;
    }

    private UUID createTask(UUID customerId) {
        TaskListing.Details details = new TaskListing.Details("Помочь с матаном", "Пределы", "Учёба",
                OffsetDateTime.now().plusDays(3), null, List.of(), null, TaskListing.RewardKind.FREE, null, null);
        return tasks.create(customerId, details).id();
    }

    private UUID createEvent(UUID organizerId) {
        EventListing.Details details = new EventListing.Details("Квиз", "Вопросы", "Другое", "холл",
                OffsetDateTime.now().plusDays(3), null, BigDecimal.ZERO);
        UUID id = events.create(organizerId, details).id();
        events.publish(id, organizerId);
        return id;
    }
}
