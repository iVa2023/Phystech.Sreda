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
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.RestrictionType;
import phystechsreda.model.account.ModerationStanding;
import phystechsreda.model.account.AccountStatus;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.notifications.Notification;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.account.InMemoryDealConfirmationChecker;
import phystechsreda.repository.account.InMemoryReviewRepository;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.events.InMemoryEventRegistrationRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.moderation.InMemoryComplaintRepository;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.service.account.DefaultAccountService;
import phystechsreda.service.events.DefaultEventService;
import phystechsreda.service.moderation.DefaultModerationService;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestUsers;

class DefaultEventControllerTest extends ConsoleTest {
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryEventsRepository events = new InMemoryEventsRepository();
    private final InMemoryEventRegistrationRepository registrations = new InMemoryEventRegistrationRepository();
    private final InMemoryReviewRepository reviews = new InMemoryReviewRepository();
    private final DefaultNotificationService notifications =
            new DefaultNotificationService(new InMemoryNotificationRepository());
    private final DefaultAccountService accounts = new DefaultAccountService(profiles, reviews,
            new InMemoryDealConfirmationChecker(new InMemoryTasksRepository(), events, registrations));
    private final DefaultEventService service = new DefaultEventService(events, registrations, profiles, users,
            reviews, accounts, notifications);
    private final DefaultModerationService moderation = new DefaultModerationService(
            new InMemoryComplaintRepository(), users, new InMemoryTasksRepository(), events, null,
            new DefaultNotificationService(new InMemoryNotificationRepository()));
    private final User author = TestUsers.user(1);
    private final User reader = TestUsers.user(2);
    private final User moderator = TestUsers.moderator(3);
    private final User guest = TestUsers.user(4);
    private final LocalDateTime start = LocalDate.now().plusDays(5).atTime(19, 0);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(author));
        users.insert(TestUsers.stored(reader));
        users.insert(TestUsers.stored(moderator));
        users.insert(TestUsers.stored(guest));
        profiles.save(AccountProfile.createFromRegistration(author.id(), author.name(), author.email(),
                author.phone()).withPhystechEmail(author.email(), true));
    }

    @Test
    void restrictedOrganizerSeesMessageBeforeForm() {
        AccountProfile profile = profiles.findByUserId(author.id()).orElseThrow();
        profiles.save(profile.withStanding(new ModerationStanding(AccountStatus.RESTRICTED, "Срыв событий",
                Set.of(RestrictionType.CANNOT_ORGANIZE_EVENTS))));

        open(author, "3");

        assertTrue(output().contains("Вам запрещено организовывать мероприятия."));
        assertFalse(output().contains("шаг 1 из 7"));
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

    private EventListing addEvent(String title, Integer capacity) {
        OffsetDateTime startsAt = start.atZone(ZoneId.systemDefault()).toOffsetDateTime();
        EventListing draft = service.createEventDraft(author.id(), new EventListing.Details(title,
                "Приходите играть", "Игры и кино", "Клуб общежития 6", startsAt, startsAt.plusHours(2), null,
                capacity));
        return service.publishEvent(author.id(), draft.id());
    }

    private EventListing finishedEvent(Integer capacity) {
        OffsetDateTime startsAt = OffsetDateTime.now().minusHours(3);
        EventListing event = events.create(author.id(), new EventListing.Details("Кино", "Приходите играть",
                "Игры и кино", "Клуб общежития 6", startsAt, startsAt.plusHours(2), null, capacity));
        events.publish(event.id(), author.id());
        return event;
    }

    private List<String> inbox(User user) {
        List<String> texts = new ArrayList<>();
        for (Notification notification : notifications.findAll(user.id())) {
            texts.add(notification.text());
        }
        return texts;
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
        assertFalse(output().contains("Записаться"));
    }

    @Test
    void readerCanComplainAboutEvent() {
        addEvent("Квиз");
        open(reader, "1", "1", "2", "Обман");
        assertTrue(output().contains("Жалоба отправлена модератору."));
        assertEquals(1, moderation.findOpenComplaints(moderator.id()).size());
    }

    @Test
    void moderatorCanHideEvent() {
        EventListing event = addEvent("Квиз");
        open(moderator, "1", "1", "2", "Запрещено");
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
                "2", "1", "10");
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
    void userWithoutProfileCannotStartEvent() {
        open(reader, "3");
        assertTrue(output().contains("Профиль пользователя не найден."));
        assertFalse(output().contains("шаг 1 из 7"));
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
        open(author, "4", "1", "5");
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

    @Test
    void reviewCanSetCapacity() {
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", startText(), "2", "1",
                "8", "20", "9");
        assertTrue(output().contains("без ограничений"));
        assertTrue(output().contains("Сколько мест?"));
        assertEquals(20, savedEvent().details().capacity());
    }

    @Test
    void enterRemovesCapacity() {
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", startText(), "2", "1",
                "8", "20", "8", "", "9");
        assertNull(savedEvent().details().capacity());
    }

    @Test
    void leavingCapacityKeepsOldValue() {
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", startText(), "2", "1",
                "8", "20", "8", "0", "9");
        assertEquals(20, savedEvent().details().capacity());
    }

    @Test
    void wrongCapacityIsRejected() {
        open(author, "3", "Квиз", "Приходите играть", "4", "Клуб общежития 6", startText(), "2", "1",
                "8", "много");
        assertTrue(output().contains("Нужно целое число больше нуля. Например: 20"));
    }

    @Test
    void editingKeepsCapacity() {
        addEvent("Квиз", 5);
        open(author, "4", "1", "1", "9");
        assertTrue(output().contains("Изменения сохранены."));
        assertEquals(5, savedEvent().details().capacity());
    }

    @Test
    void cardShowsUnlimitedPlaces() {
        addEvent("Квиз");
        open(reader, "1", "1");
        assertTrue(output().contains("без ограничений, записались: 0"));
        assertTrue(output().contains("Записаться"));
    }

    @Test
    void cardShowsFreePlaces() {
        EventListing event = addEvent("Квиз", 10);
        service.register(guest.id(), event.id());
        open(reader, "1", "1");
        assertTrue(output().contains("занято 1 из 10, свободно 9"));
    }

    @Test
    void readerCanRegister() {
        EventListing event = addEvent("Квиз", 10);
        open(reader, "1", "1", "1");
        assertTrue(output().contains("Вы записаны на событие."));
        assertEquals(List.of(reader.id()), service.findRegistrations(event.id()).participants());
    }

    @Test
    void fullEventOffersWaitingList() {
        EventListing event = addEvent("Квиз", 1);
        service.register(guest.id(), event.id());
        open(reader, "1", "1", "1");
        assertTrue(output().contains("занято 1 из 1, в листе ожидания 0"));
        assertTrue(output().contains("Встать в лист ожидания"));
        assertTrue(output().contains("Мест нет. Вы в листе ожидания, место 1."));
        assertEquals(1, service.findRegistrations(event.id()).waitingPlace(reader.id()));
    }

    @Test
    void registeredReaderSeesOwnStatus() {
        EventListing event = addEvent("Квиз", 1);
        service.register(guest.id(), event.id());
        service.register(reader.id(), event.id());
        open(reader, "1", "1");
        assertTrue(output().contains("Ваша запись"));
        assertTrue(output().contains("в листе ожидания, место 1"));
        assertTrue(output().contains("Отменить запись"));
        assertFalse(output().contains("Записаться"));
    }

    @Test
    void readerCanCancelFromCatalog() {
        EventListing event = addEvent("Квиз");
        service.register(reader.id(), event.id());
        open(reader, "1", "1", "1");
        assertTrue(output().contains("Запись отменена."));
        assertTrue(service.findRegistrations(event.id()).users().isEmpty());
    }

    @Test
    void startedEventCannotBeJoined() {
        OffsetDateTime hourAgo = OffsetDateTime.now().minusHours(1);
        EventListing event = events.create(author.id(), new EventListing.Details("Квиз", "Приходите играть",
                "Игры и кино", "Клуб общежития 6", hourAgo, hourAgo.plusHours(3), null));
        events.publish(event.id(), author.id());
        open(reader, "1", "1");
        assertTrue(output().contains("Событие уже началось, запись закрыта."));
        assertFalse(output().contains("Записаться"));
        assertTrue(output().contains("Пожаловаться"));
    }

    @Test
    void myRegistrationsAreEmptyAtFirst() {
        open(reader, "5");
        assertTrue(output().contains("Вы пока никуда не записались."));
    }

    @Test
    void myRegistrationsShowStatus() {
        EventListing quiz = addEvent("Квиз", 1);
        EventListing movie = addEvent("Кино", 1);
        service.register(guest.id(), quiz.id());
        service.register(reader.id(), quiz.id());
        service.register(reader.id(), movie.id());
        open(reader, "5");
        assertTrue(output().contains("Квиз — " + startText() + "–21:00 — в листе ожидания, место 1"));
        assertTrue(output().contains("Кино — " + startText() + "–21:00 — участник"));
    }

    @Test
    void myRegistrationCanBeCancelled() {
        EventListing event = addEvent("Квиз");
        service.register(reader.id(), event.id());
        open(reader, "5", "1", "1");
        assertTrue(output().contains("Запись отменена."));
        assertTrue(output().contains("Вы пока никуда не записались."));
        assertTrue(service.findMyRegistrations(reader.id()).isEmpty());
    }

    @Test
    void archivedRegistrationShowsReason() {
        EventListing event = addEvent("Квиз");
        service.register(reader.id(), event.id());
        service.archiveEvent(author.id(), event.id());
        open(reader, "5", "1");
        assertTrue(output().contains("Событие убрано в архив, запись закрыта."));
        assertTrue(output().contains("Отменить запись"));
    }

    @Test
    void organizerSeesParticipantsAndWaitingList() {
        EventListing event = addEvent("Квиз", 1);
        service.register(reader.id(), event.id());
        service.register(guest.id(), event.id());
        open(author, "4", "1", "6");
        assertTrue(output().contains("Участники (1)"));
        assertTrue(output().contains("События / Квиз / Участники"));
        assertTrue(output().contains("  1  Пользователь Номер2, +79000000002"));
        assertTrue(output().contains("Лист ожидания:"));
        assertTrue(output().contains("  1  Пользователь Номер4, +79000000004"));
    }

    @Test
    void emptyParticipantsListSaysSo() {
        addEvent("Квиз");
        open(author, "4", "1", "6");
        assertTrue(output().contains("Пока никто не записался."));
        assertFalse(output().contains("Лист ожидания:"));
    }

    @Test
    void unknownParticipantIsShownAsUnknown() {
        EventListing event = addEvent("Квиз");
        registrations.add(event.id(), TestUsers.id(9));
        open(author, "4", "1", "6");
        assertTrue(output().contains("  1  неизвестен"));
    }

    @Test
    void draftHasNoParticipantsAction() {
        addDraft("Квиз");
        open(author, "4", "1");
        assertFalse(output().contains("Участники ("));
    }

    @Test
    void archivedEventStillShowsParticipants() {
        EventListing event = addEvent("Квиз");
        service.register(reader.id(), event.id());
        service.archiveEvent(author.id(), event.id());
        open(author, "4", "1", "1");
        assertTrue(output().contains("  1  Пользователь Номер2, +79000000002"));
    }

    @Test
    void cardShowsOrganizerWithoutRating() {
        addEvent("Квиз");
        open(reader, "1", "1");
        assertTrue(output().contains("Пользователь Номер1, нет оценок"));
    }

    @Test
    void cardShowsOrganizerRating() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), reader.id());
        service.leaveReview(reader.id(), event.id(), 5, "Было весело");
        addEvent("Квиз");
        open(guest, "1", "1");
        assertTrue(output().contains("Пользователь Номер1, рейтинг организатора 5.00"));
        assertFalse(output().contains("Отзывы участников:"));
    }

    @Test
    void publishedEventOffersMoveAndCancel() {
        addEvent("Квиз");
        open(author, "4", "1");
        assertTrue(output().contains("  2  Перенести событие"));
        assertTrue(output().contains("  3  Отменить событие"));
    }

    @Test
    void draftCannotBeMovedOrCancelled() {
        addDraft("Квиз");
        open(author, "4", "1");
        assertFalse(output().contains("Перенести событие"));
        assertFalse(output().contains("Отменить событие"));
    }

    @Test
    void finishedEventCannotBeMovedOrCancelled() {
        finishedEvent(null);
        open(author, "4", "1");
        assertFalse(output().contains("Перенести событие"));
        assertFalse(output().contains("Отменить событие"));
    }

    @Test
    void organizerCancelsEvent() {
        EventListing event = addEvent("Квиз");
        service.register(reader.id(), event.id());
        open(author, "4", "1", "3", "Заболел ведущий");
        assertTrue(output().contains("Все записавшиеся получат уведомление с причиной."));
        assertTrue(output().contains("Событие отменено. Все записавшиеся получили уведомление."));
        assertTrue(output().contains("Квиз — отменено: Заболел ведущий — "));
        assertEquals("Заболел ведущий", savedEvent().cancelReason());
        assertEquals(List.of("Событие «Квиз» отменено: Заболел ведущий"), inbox(reader));
    }

    @Test
    void cancelNeedsReason() {
        addEvent("Квиз");
        open(author, "4", "1", "3", "");
        assertTrue(output().contains("Укажите причину отмены."));
        assertNull(savedEvent().cancelReason());
    }

    @Test
    void leavingCancelKeepsEvent() {
        addEvent("Квиз");
        open(author, "4", "1", "3", "0");
        assertEquals(ListingStatus.PUBLISHED, savedEvent().status());
    }

    @Test
    void cancelledEventShowsReasonInMyRegistrations() {
        EventListing event = addEvent("Квиз");
        service.register(reader.id(), event.id());
        service.cancelEvent(author.id(), event.id(), "Заболел ведущий");
        open(reader, "5", "1");
        assertTrue(output().contains("Квиз — " + startText() + "–21:00 — отменено"));
        assertTrue(output().contains("отменено: Заболел ведущий"));
        assertTrue(output().contains("Событие отменено, запись закрыта."));
        assertFalse(output().contains("Отзывов пока нет."));
    }

    @Test
    void organizerMovesEvent() {
        EventListing event = addEvent("Квиз");
        service.register(reader.id(), event.id());
        String later = start.plusDays(1).format(DATE_TIME);
        open(author, "4", "1", "2", "1", later, "2", "Читальный зал", "3");
        assertTrue(output().contains("События / Событие — перенос"));
        assertTrue(output().contains("Событие перенесено. Все записавшиеся получили уведомление."));
        assertEquals("Читальный зал", savedEvent().details().location());
        assertEquals(event.details().startsAt().plusDays(1), savedEvent().details().startsAt());
        assertEquals(event.details().endsAt().plusDays(1), savedEvent().details().endsAt());
        assertEquals(List.of("Событие «Квиз» перенесено: теперь " + later + ", Читальный зал"), inbox(reader));
    }

    @Test
    void unchangedMoveSaysSo() {
        addEvent("Квиз");
        open(author, "4", "1", "2", "3");
        assertTrue(output().contains("Время и место не изменились."));
    }

    @Test
    void leavingMoveSavesNothing() {
        addEvent("Квиз");
        open(author, "4", "1", "2", "2", "Читальный зал", "0");
        assertTrue(output().contains("Событие не перенесено."));
        assertEquals("Клуб общежития 6", savedEvent().details().location());
    }

    @Test
    void editingPlaceNotifiesRegistered() {
        EventListing event = addEvent("Квиз");
        service.register(reader.id(), event.id());
        open(author, "4", "1", "1", "4", "Читальный зал", "9");
        assertEquals(List.of("Событие «Квиз» перенесено: теперь " + startText() + ", Читальный зал"),
                inbox(reader));
    }

    @Test
    void finishedEventStaysInMyRegistrations() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), reader.id());
        open(reader, "5", "1");
        assertTrue(output().contains("Кино — "));
        assertTrue(output().contains(" — прошло, можно оставить отзыв"));
        assertTrue(output().contains("Событие уже прошло, запись закрыта."));
        assertTrue(output().contains("Отзывов пока нет."));
        assertTrue(output().contains("Оставить отзыв"));
        assertFalse(output().contains("Отменить запись"));
    }

    @Test
    void waitingUserOfFinishedEventCannotReview() {
        EventListing event = finishedEvent(1);
        registrations.add(event.id(), guest.id());
        registrations.add(event.id(), reader.id());
        open(reader, "5", "1");
        assertTrue(output().contains(" — прошло"));
        assertFalse(output().contains("можно оставить отзыв"));
        assertFalse(output().contains("Оставить отзыв"));
    }

    @Test
    void participantLeavesReview() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), reader.id());
        open(reader, "5", "1", "1", "5", "Было весело", "1");
        assertTrue(output().contains("Оцените организатора от 1 до 5."));
        assertTrue(output().contains("Спасибо, отзыв сохранён."));
        assertTrue(output().contains("Отзывы участников:"));
        assertTrue(output().contains("  5 из 5 — Было весело"));
        assertEquals(1, service.findEventReviews(event.id()).size());
        assertFalse(service.canReview(reader.id(), event));
    }

    @Test
    void reviewWithoutCommentSaysSo() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), reader.id());
        open(reader, "5", "1", "1", "4", "", "1");
        assertTrue(output().contains("  4 из 5 — без комментария"));
    }

    @Test
    void leavingStarsSavesNoReview() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), reader.id());
        open(reader, "5", "1", "1", "0");
        assertTrue(service.findEventReviews(event.id()).isEmpty());
    }

    @Test
    void leavingCommentSavesNoReview() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), reader.id());
        open(reader, "5", "1", "1", "5", "0");
        assertTrue(service.findEventReviews(event.id()).isEmpty());
    }

    @Test
    void organizerSeesReviewsInMyEvents() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), reader.id());
        service.leaveReview(reader.id(), event.id(), 3, "Скучно");
        open(author, "4", "1");
        assertTrue(output().contains("рейтинг организатора 3.00"));
        assertTrue(output().contains("  3 из 5 — Скучно"));
    }
}
