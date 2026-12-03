package phystechsreda.controller.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.moderation.InMemoryComplaintRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.service.events.DefaultEventService;
import phystechsreda.service.moderation.DefaultModerationService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestUsers;

class DefaultEventControllerTest extends ConsoleTest {
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryEventsRepository events = new InMemoryEventsRepository();
    private final DefaultEventService service = new DefaultEventService(events, profiles, users);
    private final DefaultModerationService moderation = new DefaultModerationService(
            new InMemoryComplaintRepository(), users, new InMemoryTasksRepository(), events, null);
    private final User author = TestUsers.user(1);
    private final User reader = TestUsers.user(2);
    private final User moderator = TestUsers.moderator(3);
    private final LocalDateTime start = LocalDate.now().plusDays(5).atTime(19, 0);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(author));
        users.insert(TestUsers.stored(reader));
        users.insert(TestUsers.stored(moderator));
        profiles.save(AccountProfile.createFromRegistration(author.id(), author.name(), author.email(),
                author.phone()).withPhystechEmail(author.email(), true));
    }

    private void open(User user, String... lines) {
        new DefaultEventController(service, users, null, moderation, screen(lines)).open(user);
    }

    private EventListing.Details details(String title, String category, LocalDateTime startAt, int hours,
                                         BigDecimal price) {
        OffsetDateTime startsAt = startAt.atZone(ZoneId.systemDefault()).toOffsetDateTime();
        OffsetDateTime endsAt = hours == 0 ? null : startsAt.plusHours(hours);
        return new EventListing.Details(title, "Приходите играть", category, "Клуб общежития 6",
                startsAt, endsAt, price);
    }

    private EventListing addDraft(String title) {
        return service.createEventDraft(author.id(), details(title, "Игры и кино", start, 2, null));
    }

    private EventListing addEvent(String title, String category, int hours, BigDecimal price) {
        EventListing draft = service.createEventDraft(author.id(), details(title, category, start, hours, price));
        return service.publishEvent(author.id(), draft.id());
    }

    private EventListing addEvent(String title) {
        return addEvent(title, "Игры и кино", 2, null);
    }

    private EventListing savedEvent() {
        return service.findMyEvents(author.id()).getFirst();
    }

    private String startText() {
        return start.format(DATE_TIME);
    }

    @Test
    void constructorRejectsMissingArguments() {
        assertThrows(NullPointerException.class,
                () -> new DefaultEventController(null, users, null, moderation, screen()));
        assertThrows(NullPointerException.class,
                () -> new DefaultEventController(service, null, null, moderation, screen()));
        assertThrows(NullPointerException.class,
                () -> new DefaultEventController(service, users, null, moderation, null));
    }

    @Test
    void emptyCatalogSaysNothingFound() {
        open(reader, "1");
        assertTrue(output().contains("Ничего не найдено."));
    }

    @Test
    void catalogShowsTimeAndPlace() {
        addEvent("Вечер настольных игр");
        open(reader, "1");
        assertTrue(output().contains("Вечер настольных игр — " + startText() + "–21:00 — Клуб общежития 6"));
    }

    @Test
    void eventWithoutEndShowsOnlyStart() {
        addEvent("Вечер настольных игр", "Игры и кино", 0, null);
        open(reader, "1");
        assertTrue(output().contains("Вечер настольных игр — " + startText() + " — Клуб общежития 6"));
    }

    @Test
    void longEventShowsBothDates() {
        addEvent("Турпоход", "Спорт", 26, null);
        open(reader, "1");
        String end = start.plusHours(26).format(DATE_TIME);
        assertTrue(output().contains("Турпоход — " + startText() + " — " + end + " — Клуб общежития 6"));
    }

    @Test
    void eventCardShowsPriceAndOrganizer() {
        addEvent("Квиз", "Игры и кино", 2, new BigDecimal("200"));
        open(reader, "1", "1");
        assertTrue(output().contains("200 руб."));
        assertTrue(output().contains("Приходите играть"));
        assertTrue(output().contains("Пользователь Номер1"));
        assertTrue(output().contains("Пожаловаться"));
    }

    @Test
    void freeEventIsShownAsFree() {
        addEvent("Квиз");
        open(reader, "1", "1");
        assertTrue(output().contains("бесплатно"));
    }

    @Test
    void unknownOrganizerIsShownAsUnknown() {
        EventListing event = events.create(TestUsers.id(9), details("Квиз", "Игры и кино", start, 2, null));
        events.publish(event.id(), TestUsers.id(9));
        open(reader, "1", "1");
        assertTrue(output().contains("неизвестен"));
    }

    @Test
    void organizerSeesOwnEventWithoutComplaintButton() {
        addEvent("Квиз");
        open(author, "1", "1");
        assertTrue(output().contains("Организатор"));
        assertFalse(output().contains("Пожаловаться"));
    }

    @Test
    void readerCanComplainAboutEvent() {
        addEvent("Квиз");
        open(reader, "1", "1", "1", "Обман");
        assertTrue(output().contains("Жалоба отправлена модератору."));
        assertEquals(1, moderation.findOpenComplaints(moderator.id()).size());
    }

    @Test
    void moderatorCanHideEvent() {
        EventListing event = addEvent("Квиз");
        open(moderator, "1", "1", "1", "Запрещено");
        assertTrue(output().contains("Объявление скрыто из каталога."));
        assertEquals("Запрещено", events.findById(event.id()).orElseThrow().hiddenReason());
    }

    @Test
    void searchFindsEventByWord() {
        addEvent("Кино под звёздами");
        addEvent("Турнир по шахматам");
        open(reader, "2", "кино", "1", "1");
        assertTrue(output().contains("Кино под звёздами — "));
        assertFalse(output().contains("Турнир по шахматам"));
    }

    @Test
    void searchFiltersByCategory() {
        addEvent("Кино под звёздами");
        addEvent("Футбол", "Спорт", 2, null);
        open(reader, "2", "", "3", "1");
        assertTrue(output().contains("Футбол — "));
        assertFalse(output().contains("Кино под звёздами"));
    }

    @Test
    void searchCanShowOnlyFreeEvents() {
        addEvent("Кино под звёздами");
        addEvent("Платный квиз", "Игры и кино", 2, new BigDecimal("200"));
        open(reader, "2", "", "1", "2");
        assertTrue(output().contains("Кино под звёздами — "));
        assertFalse(output().contains("Платный квиз"));
    }

    @Test
    void goingBackFromSearchShowsNoResults() {
        addEvent("Кино под звёздами");
        open(reader, "2", "", "1", "0", "0", "0");
        assertTrue(output().contains("События / Поиск — шаг 3 из 3"));
        assertFalse(output().contains("Кино под звёздами"));
    }

    @Test
    void formPublishesEvent() {
        open(author, "3", "Вечер настольных игр", "Приходите играть", "4", "Клуб общежития 6", startText(),
                "2", "1", "9");
        assertTrue(output().contains("Событие опубликовано."));
        EventListing event = savedEvent();
        assertEquals(ListingStatus.PUBLISHED, event.status());
        assertEquals("Игры и кино", event.details().category());
        assertEquals(event.details().startsAt().plusHours(2), event.details().endsAt());
    }

    @Test
    void formCanSaveDraft() {
        open(author, "3", "Вечер настольных игр", "Приходите играть", "4", "Клуб общежития 6", startText(),
                "2", "1", "8");
        assertTrue(output().contains("Черновик сохранён. Он лежит в пункте «Мои события»."));
        assertEquals(ListingStatus.DRAFT, savedEvent().status());
    }

    @Test
    void leavingReviewSavesNothing() {
        open(author, "3", "Вечер настольных игр", "Приходите играть", "4", "Клуб общежития 6", startText(),
                "2", "1", "0");
        assertTrue(output().contains("Изменения не сохранены."));
        assertTrue(service.findMyEvents(author.id()).isEmpty());
    }

    @Test
    void goingBackThroughAllStepsCancelsCreation() {
        open(author, "3", "Вечер настольных игр", "Приходите играть", "4", "Клуб общежития 6", startText(),
                "", "0", "0", "0", "0", "0", "0", "0");
        assertTrue(output().contains("Событие не создано."));
        assertTrue(service.findMyEvents(author.id()).isEmpty());
    }

    @Test
    void reviewShowsDurationAndPrice() {
        open(author, "3", "Вечер настольных игр", "Приходите играть", "4", "Клуб общежития 6", startText(),
                "2", "2", "200");
        assertTrue(output().contains("События / Событие — проверка"));
        assertTrue(output().contains("2 ч."));
        assertTrue(output().contains("200 руб."));
    }

    @Test
    void eventWithoutDurationHasNoEnd() {
        open(author, "3", "Вечер настольных игр", "Приходите играть", "4", "Клуб общежития 6", startText(),
                "", "1", "9");
        assertTrue(output().contains("не указана"));
        assertNull(savedEvent().details().endsAt());
    }

    @Test
    void emptyTitleIsRejected() {
        open(author, "3", "");
        assertTrue(output().contains("Название не может быть пустым."));
    }

    @Test
    void longTitleIsRejected() {
        open(author, "3", "а".repeat(201));
        assertTrue(output().contains("Слишком длинно: до 200 символов."));
    }

    @Test
    void startWithoutTimeIsRejected() {
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", "25.12");
        assertTrue(output().contains("Нужны дата и время. Пример: 25.11 19:00"));
    }

    @Test
    void pastStartIsRejected() {
        String today = LocalDate.now().format(DateTimeFormatter.ofPattern("dd.MM"));
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", today + " 00:00");
        assertTrue(output().contains(
                "Это время уже прошло. Для следующего года допишите год: день.месяц.год часы:минуты"));
    }

    @Test
    void wrongDurationIsRejected() {
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", startText(), "100");
        assertTrue(output().contains("Введите число часов от 1 до 72."));
    }

    @Test
    void wrongPriceIsRejected() {
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", startText(), "2", "2", "дорого");
        assertTrue(output().contains("Нужно целое число больше нуля. Например: 200"));
    }

    @Test
    void leavingPriceInputReturnsToPriceMenu() {
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", startText(), "2", "2", "0",
                "1", "9");
        assertNull(savedEvent().details().price());
    }

    @Test
    void reviewCanChangeTitle() {
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", startText(), "2", "1",
                "1", "Большой квиз", "9");
        assertEquals("Большой квиз", savedEvent().details().title());
    }

    @Test
    void reviewCanChangePlace() {
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", startText(), "2", "1",
                "4", "Читальный зал", "9");
        assertEquals("Читальный зал", savedEvent().details().location());
    }

    @Test
    void reviewCanChangePrice() {
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", startText(), "2", "1",
                "7", "2", "150", "9");
        assertEquals(new BigDecimal("150"), savedEvent().details().price());
    }

    @Test
    void userWithoutProfileCannotSaveEvent() {
        open(reader, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", startText(), "2", "1",
                "9", "0");
        assertTrue(output().contains("Профиль пользователя не найден."));
        assertTrue(output().contains("Изменения не сохранены."));
    }

    @Test
    void myEventsAreEmptyAtFirst() {
        open(author, "4");
        assertTrue(output().contains("У вас пока нет событий."));
    }

    @Test
    void myEventsShowDraftStatus() {
        addDraft("Квиз");
        open(author, "4");
        assertTrue(output().contains("Квиз — черновик — " + startText()));
    }

    @Test
    void myEventsShowHiddenEvent() {
        EventListing event = addEvent("Квиз");
        events.hide(event.id(), "Спам");
        open(author, "4", "1");
        assertTrue(output().contains("Квиз — скрыто модератором — "));
        assertTrue(output().contains("Спам"));
    }

    @Test
    void draftCanBePublishedFromMyEvents() {
        addDraft("Квиз");
        open(author, "4", "1", "2");
        assertTrue(output().contains("Событие опубликовано."));
        assertEquals(ListingStatus.PUBLISHED, savedEvent().status());
    }

    @Test
    void draftCanBeArchived() {
        addDraft("Квиз");
        open(author, "4", "1", "4");
        assertTrue(output().contains("Событие убрано в архив."));
        assertEquals(ListingStatus.ARCHIVED, savedEvent().status());
    }

    @Test
    void publishedEventCanBeArchived() {
        addEvent("Квиз");
        open(author, "4", "1", "3");
        assertEquals(ListingStatus.ARCHIVED, savedEvent().status());
    }

    @Test
    void archivedEventHasNoActions() {
        EventListing event = addDraft("Квиз");
        service.archiveEvent(author.id(), event.id());
        open(author, "4", "1");
        assertTrue(output().contains("в архиве"));
        assertFalse(output().contains("Изменить"));
    }

    @Test
    void rentingNeedsDatabase() {
        addDraft("Квиз");
        open(author, "4", "1", "3");
        assertTrue(output().contains("Аренда вещей недоступна: нужна запущенная и обновлённая база данных."));
    }

    @Test
    void pastDraftCannotBePublished() {
        service.createEventDraft(author.id(),
                details("Квиз", "Игры и кино", LocalDateTime.now().minusDays(2), 2, null));
        open(author, "4", "1", "2");
        assertTrue(output().contains("Дата начала события должна быть в будущем."));
        assertEquals(ListingStatus.DRAFT, savedEvent().status());
    }

    @Test
    void editedDraftCanBePublished() {
        addDraft("Квиз");
        open(author, "4", "1", "1", "1", "Большой квиз", "9");
        assertTrue(output().contains("Событие опубликовано."));
        assertEquals("Большой квиз", savedEvent().details().title());
        assertEquals(ListingStatus.PUBLISHED, savedEvent().status());
    }

    @Test
    void editedPublishedEventKeepsStatus() {
        addEvent("Квиз");
        open(author, "4", "1", "1", "1", "Большой квиз", "9");
        assertTrue(output().contains("Изменения сохранены."));
        assertEquals("Большой квиз", savedEvent().details().title());
        assertEquals(ListingStatus.PUBLISHED, savedEvent().status());
    }

    @Test
    void editingKeepsDuration() {
        addEvent("Квиз", "Игры и кино", 3, null);
        open(author, "4", "1", "1");
        assertTrue(output().contains("3 ч."));
        assertTrue(output().contains("Сохранить изменения"));
    }
}
