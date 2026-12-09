package phystechsreda.service.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.AccountStatus;
import phystechsreda.model.account.ModerationStanding;
import phystechsreda.model.account.RestrictionType;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.events.EventRegistrations;
import phystechsreda.model.notifications.Notification;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.account.InMemoryDealConfirmationChecker;
import phystechsreda.repository.account.InMemoryReviewRepository;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.events.InMemoryEventRegistrationRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.repository.notifications.InMemoryNotificationRepository;
import phystechsreda.repository.tasks.InMemoryTasksRepository;
import phystechsreda.service.account.DefaultAccountService;
import phystechsreda.service.notifications.DefaultNotificationService;
import phystechsreda.support.TestUsers;

class DefaultEventServiceTest {
    private final InMemoryEventsRepository events = new InMemoryEventsRepository();
    private final InMemoryEventRegistrationRepository registrations = new InMemoryEventRegistrationRepository();
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryReviewRepository reviews = new InMemoryReviewRepository();
    private final DefaultNotificationService notifications =
            new DefaultNotificationService(new InMemoryNotificationRepository());
    private final DefaultAccountService accounts = new DefaultAccountService(profiles, reviews,
            new InMemoryDealConfirmationChecker(new InMemoryTasksRepository(), events, registrations));
    private final DefaultEventService service = new DefaultEventService(events, registrations, profiles, users,
            reviews, accounts, notifications);
    private final User organizer = TestUsers.user(1);
    private final User other = TestUsers.user(2);
    private final User third = TestUsers.user(3);
    private final OffsetDateTime start = OffsetDateTime.now().plusDays(5);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(organizer));
        users.insert(TestUsers.stored(other));
        users.insert(TestUsers.stored(third));
        profiles.save(verifiedProfile(organizer));
        profiles.save(verifiedProfile(other));
    }

    private AccountProfile verifiedProfile(User user) {
        return AccountProfile.createFromRegistration(user.id(), user.name(), user.email(), user.phone())
                .withPhystechEmail(user.email(), true);
    }

    private void restrict(String reason, RestrictionType restriction) {
        ModerationStanding standing = new ModerationStanding(AccountStatus.RESTRICTED, reason, Set.of(restriction));
        profiles.save(verifiedProfile(organizer).withStanding(standing));
    }

    private EventListing.Details details(String title, OffsetDateTime startsAt, BigDecimal price) {
        return new EventListing.Details(title, "Приходите играть", "Игры и кино", "Клуб общежития 6",
                startsAt, startsAt.plusHours(2), price);
    }

    private EventListing.Details details(String title) {
        return details(title, start, null);
    }

    private EventListing draft(String title) {
        return service.createEventDraft(organizer.id(), details(title));
    }

    private EventListing published(String title) {
        return service.publishEvent(organizer.id(), draft(title).id());
    }

    private EventListing publishedWithCapacity(String title, Integer capacity, OffsetDateTime startsAt) {
        EventListing event = service.createEventDraft(organizer.id(), new EventListing.Details(title,
                "Приходите играть", "Игры и кино", "Клуб общежития 6", startsAt, null, null, capacity));
        return service.publishEvent(organizer.id(), event.id());
    }

    private EventListing startedEvent() {
        EventListing event = events.create(organizer.id(), details("Кино", OffsetDateTime.now().minusHours(1), null));
        events.publish(event.id(), organizer.id());
        return events.findById(event.id()).orElseThrow();
    }

    private EventListing finishedEvent(Integer capacity) {
        OffsetDateTime startsAt = OffsetDateTime.now().minusHours(3);
        EventListing event = events.create(organizer.id(), new EventListing.Details("Кино", "Смотрим фильм",
                "Игры и кино", "Клуб", startsAt, startsAt.plusHours(2), null, capacity));
        events.publish(event.id(), organizer.id());
        return events.findById(event.id()).orElseThrow();
    }

    private List<String> inbox(User user) {
        List<String> texts = new ArrayList<>();
        for (Notification notification : notifications.findAll(user.id())) {
            texts.add(notification.text());
        }
        return texts;
    }

    private String registerError(UUID userId, EventListing event) {
        return assertThrows(IllegalStateException.class, () -> service.register(userId, event.id())).getMessage();
    }

    private String createError(EventListing.Details details) {
        return assertThrows(IllegalArgumentException.class,
                () -> service.createEventDraft(organizer.id(), details)).getMessage();
    }

    private String organizerError() {
        return assertThrows(IllegalStateException.class,
                () -> service.createEventDraft(organizer.id(), details("Кино"))).getMessage();
    }

    @Test
    void constructorRejectsMissingRepository() {
        assertThrows(NullPointerException.class,
                () -> new DefaultEventService(null, registrations, profiles, users, reviews, accounts, notifications));
        assertThrows(NullPointerException.class,
                () -> new DefaultEventService(events, null, profiles, users, reviews, accounts, notifications));
    }

    @Test
    void constructorRejectsMissingReviewParts() {
        assertThrows(NullPointerException.class,
                () -> new DefaultEventService(events, registrations, profiles, users, null, accounts, notifications));
        assertThrows(NullPointerException.class,
                () -> new DefaultEventService(events, registrations, profiles, users, reviews, null, notifications));
        assertThrows(NullPointerException.class,
                () -> new DefaultEventService(events, registrations, profiles, users, reviews, accounts, null));
    }

    @Test
    void newEventIsDraft() {
        EventListing event = draft("Вечер настольных игр");
        assertEquals(ListingStatus.DRAFT, event.status());
        assertEquals(organizer.id(), event.organizerId());
    }

    @Test
    void draftTextIsStripped() {
        EventListing event = service.createEventDraft(organizer.id(), new EventListing.Details("  Кино  ",
                " Смотрим фильм ", " Игры и кино ", " Клуб ", start, null, BigDecimal.ZERO));
        assertEquals("Кино", event.details().title());
        assertEquals("Смотрим фильм", event.details().description());
        assertEquals("Клуб", event.details().location());
        assertNull(event.details().endsAt());
    }

    @Test
    void draftMayStartInThePast() {
        EventListing event = service.createEventDraft(organizer.id(),
                details("Кино", OffsetDateTime.now().minusDays(1), null));
        assertEquals(ListingStatus.DRAFT, event.status());
    }

    @Test
    void organizerWithoutProfileCannotCreateEvent() {
        EventListing.Details details = details("Кино");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.createEventDraft(TestUsers.id(9), details));
        assertEquals("Профиль пользователя не найден.", error.getMessage());
    }

    @Test
    void createRequiresOrganizerId() {
        assertThrows(NullPointerException.class, () -> service.createEventDraft(null, details("Кино")));
    }

    @Test
    void unverifiedOrganizerCannotCreateEvent() {
        profiles.save(AccountProfile.createFromRegistration(organizer.id(), organizer.name(), organizer.email(),
                organizer.phone()));
        assertEquals("Подтвердите почту @phystech.edu, чтобы создавать и публиковать события.", organizerError());
    }

    @Test
    void restrictionReasonIsShown() {
        restrict("Спам", RestrictionType.CANNOT_PUBLISH);
        assertEquals("Публикация запрещена: Спам", organizerError());
    }

    @Test
    void restrictionWithoutReasonHasGeneralMessage() {
        restrict("", RestrictionType.CANNOT_PUBLISH);
        assertEquals("Публикация запрещена ограничениями аккаунта.", organizerError());
    }

    @Test
    void organizerBannedFromEventsCannotCreateEvent() {
        restrict("Сорвал мероприятие", RestrictionType.CANNOT_ORGANIZE_EVENTS);
        assertEquals("Вам запрещено организовывать мероприятия.", organizerError());
    }

    @Test
    void missingDetailsAreRejected() {
        assertEquals("Данные события не указаны.", createError(null));
    }

    @Test
    void blankTitleIsRejected() {
        assertEquals("Поле «Название» обязательно.", createError(details(" ")));
    }

    @Test
    void longTitleIsRejected() {
        assertEquals("Поле «Название» не может быть длиннее 200 символов.", createError(details("а".repeat(201))));
    }

    @Test
    void longLocationIsRejected() {
        EventListing.Details details = new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "а".repeat(251), start, null, null);
        assertEquals("Поле «Место проведения» не может быть длиннее 250 символов.", createError(details));
    }

    @Test
    void missingStartIsRejected() {
        EventListing.Details details = new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб", null, null, null);
        assertEquals("Укажите дату и время начала события.", createError(details));
    }

    @Test
    void endBeforeStartIsRejected() {
        EventListing.Details details = new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб", start, start.minusHours(1), null);
        assertEquals("Время окончания должно быть позже времени начала.", createError(details));
    }

    @Test
    void negativePriceIsRejected() {
        assertEquals("Цена не может быть отрицательной.", createError(details("Кино", start, new BigDecimal("-1"))));
    }

    @Test
    void hugePriceIsRejected() {
        assertEquals("Цена превышает допустимый предел.",
                createError(details("Кино", start, new BigDecimal("10000000000"))));
    }

    @Test
    void publishedDraftBecomesPublished() {
        EventListing event = published("Вечер настольных игр");
        assertEquals(ListingStatus.PUBLISHED, event.status());
        assertEquals(ListingStatus.PUBLISHED, events.findById(event.id()).orElseThrow().status());
    }

    @Test
    void pastDraftCannotBePublished() {
        EventListing event = service.createEventDraft(organizer.id(),
                details("Кино", OffsetDateTime.now().minusDays(1), null));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.publishEvent(organizer.id(), event.id()));
        assertEquals("Дата начала события должна быть в будущем.", error.getMessage());
    }

    @Test
    void otherUserCannotPublishEvent() {
        EventListing event = draft("Кино");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.publishEvent(other.id(), event.id()));
        assertEquals("Опубликовать можно только собственное событие.", error.getMessage());
    }

    @Test
    void publishedEventCannotBePublishedAgain() {
        EventListing event = published("Кино");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.publishEvent(organizer.id(), event.id()));
        assertEquals("Опубликовать можно только черновик события.", error.getMessage());
    }

    @Test
    void unknownEventIsNotFound() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.publishEvent(organizer.id(), UUID.randomUUID()));
        assertEquals("Событие не найдено.", error.getMessage());
    }

    @Test
    void organizerCanUpdateDraft() {
        EventListing event = draft("Кино");
        EventListing updated = service.updateEvent(organizer.id(), event.id(), details("Турнир по шахматам"));
        assertEquals("Турнир по шахматам", updated.details().title());
    }

    @Test
    void otherUserCannotUpdateEvent() {
        EventListing event = draft("Кино");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.updateEvent(other.id(), event.id(), details("Турнир")));
        assertEquals("Редактировать можно только собственные события.", error.getMessage());
    }

    @Test
    void archivedEventCannotBeUpdated() {
        EventListing event = draft("Кино");
        service.archiveEvent(organizer.id(), event.id());
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.updateEvent(organizer.id(), event.id(), details("Турнир")));
        assertEquals("Архивное событие нельзя редактировать.", error.getMessage());
    }

    @Test
    void publishedEventCannotMoveToPast() {
        EventListing event = published("Кино");
        EventListing.Details past = details("Кино", OffsetDateTime.now().minusDays(1), null);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.updateEvent(organizer.id(), event.id(), past));
        assertEquals("Дата начала события должна быть в будущем.", error.getMessage());
    }

    @Test
    void organizerCanArchiveEvent() {
        EventListing event = published("Кино");
        service.archiveEvent(organizer.id(), event.id());
        assertEquals(ListingStatus.ARCHIVED, events.findById(event.id()).orElseThrow().status());
    }

    @Test
    void otherUserCannotArchiveEvent() {
        EventListing event = draft("Кино");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.archiveEvent(other.id(), event.id()));
        assertEquals("Убрать в архив можно только собственное событие.", error.getMessage());
    }

    @Test
    void archivedEventCannotBeArchivedAgain() {
        EventListing event = draft("Кино");
        service.archiveEvent(organizer.id(), event.id());
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.archiveEvent(organizer.id(), event.id()));
        assertEquals("Событие уже находится в архиве.", error.getMessage());
    }

    @Test
    void myEventsIncludeDrafts() {
        draft("Кино");
        assertEquals(1, service.findMyEvents(organizer.id()).size());
    }

    @Test
    void myEventsRequireOrganizerId() {
        assertThrows(NullPointerException.class, () -> service.findMyEvents(null));
    }

    @Test
    void upcomingEventsAreSortedByStart() {
        service.publishEvent(organizer.id(),
                service.createEventDraft(organizer.id(), details("Позже", start.plusDays(2), null)).id());
        service.publishEvent(organizer.id(),
                service.createEventDraft(organizer.id(), details("Раньше", start, null)).id());
        List<EventListing> found = service.findUpcomingEvents(null, null, false);
        assertEquals("Раньше", found.get(0).details().title());
        assertEquals("Позже", found.get(1).details().title());
    }

    @Test
    void draftsAreNotUpcoming() {
        draft("Кино");
        assertTrue(service.findUpcomingEvents(null, null, false).isEmpty());
    }

    @Test
    void finishedEventIsNotUpcoming() {
        OffsetDateTime yesterday = OffsetDateTime.now().minusDays(1);
        EventListing event = events.create(organizer.id(), new EventListing.Details("Кино", "Смотрим фильм",
                "Игры и кино", "Клуб", yesterday, null, null));
        events.publish(event.id(), organizer.id());
        assertTrue(service.findUpcomingEvents(null, null, false).isEmpty());
    }

    @Test
    void runningEventIsStillUpcoming() {
        OffsetDateTime hourAgo = OffsetDateTime.now().minusHours(1);
        EventListing event = events.create(organizer.id(), details("Кино", hourAgo, null));
        events.publish(event.id(), organizer.id());
        assertEquals(1, service.findUpcomingEvents(null, null, false).size());
    }

    @Test
    void eventsOfBlockedOrganizerAreNotUpcoming() {
        published("Кино");
        users.block(organizer.id(), TestUsers.id(3), "Спам");
        assertTrue(service.findUpcomingEvents(null, null, false).isEmpty());
    }

    @Test
    void hiddenEventsAreNotUpcoming() {
        EventListing event = published("Кино");
        events.hide(event.id(), "Спам");
        assertTrue(service.findUpcomingEvents(null, null, false).isEmpty());
    }

    @Test
    void upcomingEventsFilterByWord() {
        published("Кино под звёздами");
        published("Турнир по шахматам");
        List<EventListing> found = service.findUpcomingEvents("КИНО", null, false);
        assertEquals(1, found.size());
        assertEquals("Кино под звёздами", found.getFirst().details().title());
    }

    @Test
    void upcomingEventsFilterByCategory() {
        published("Кино под звёздами");
        assertTrue(service.findUpcomingEvents(null, "Спорт", false).isEmpty());
        assertEquals(1, service.findUpcomingEvents(null, "Игры и кино", false).size());
    }

    @Test
    void onlyFreeSkipsPaidEvents() {
        service.publishEvent(organizer.id(),
                service.createEventDraft(organizer.id(), details("Платный квиз", start, new BigDecimal("200"))).id());
        service.publishEvent(organizer.id(),
                service.createEventDraft(organizer.id(), details("Бесплатный квиз", start, BigDecimal.ZERO)).id());
        List<EventListing> found = service.findUpcomingEvents(null, null, true);
        assertEquals(1, found.size());
        assertEquals("Бесплатный квиз", found.getFirst().details().title());
    }

    @Test
    void capacityIsKept() {
        EventListing event = publishedWithCapacity("Квиз", 20, start);
        assertEquals(20, event.details().capacity());
    }

    @Test
    void zeroCapacityIsRejected() {
        EventListing.Details details = new EventListing.Details("Кино", "Смотрим фильм", "Игры и кино",
                "Клуб", start, null, null, 0);
        assertEquals("Число мест должно быть больше нуля.", createError(details));
    }

    @Test
    void userCanRegister() {
        EventListing event = published("Кино");
        EventRegistrations registrations = service.register(other.id(), event.id());
        assertEquals(List.of(other.id()), registrations.participants());
    }

    @Test
    void lateUserGoesToWaitingList() {
        EventListing event = publishedWithCapacity("Квиз", 1, start);
        service.register(other.id(), event.id());
        EventRegistrations registrations = service.register(third.id(), event.id());
        assertEquals(List.of(other.id()), registrations.participants());
        assertEquals(1, registrations.waitingPlace(third.id()));
    }

    @Test
    void cancelMovesWaitingUserToParticipants() {
        EventListing event = publishedWithCapacity("Квиз", 1, start);
        service.register(other.id(), event.id());
        service.register(third.id(), event.id());
        service.cancelRegistration(other.id(), event.id());
        EventRegistrations registrations = service.findRegistrations(event.id());
        assertEquals(List.of(third.id()), registrations.participants());
        assertTrue(registrations.waitingList().isEmpty());
    }

    @Test
    void registrationsKeepCapacity() {
        EventListing event = publishedWithCapacity("Квиз", 5, start);
        assertEquals(5, service.findRegistrations(event.id()).capacity());
    }

    @Test
    void registrationsOfUnknownEventAreNotFound() {
        assertThrows(IllegalArgumentException.class, () -> service.findRegistrations(UUID.randomUUID()));
    }

    @Test
    void secondRegistrationIsRejected() {
        EventListing event = published("Кино");
        service.register(other.id(), event.id());
        assertEquals("Вы уже записаны на это событие.", registerError(other.id(), event));
    }

    @Test
    void organizerCannotRegister() {
        EventListing event = published("Кино");
        assertEquals("Организатор не может записаться на своё событие.", registerError(organizer.id(), event));
    }

    @Test
    void draftIsClosedForRegistration() {
        EventListing event = draft("Кино");
        assertEquals("Событие ещё не опубликовано, запись закрыта.", registerError(other.id(), event));
    }

    @Test
    void archivedEventIsClosedForRegistration() {
        EventListing event = published("Кино");
        service.archiveEvent(organizer.id(), event.id());
        assertEquals("Событие убрано в архив, запись закрыта.", registerError(other.id(), event));
    }

    @Test
    void hiddenEventIsClosedForRegistration() {
        EventListing event = published("Кино");
        events.hide(event.id(), "Спам");
        assertEquals("Событие скрыто модератором, запись закрыта.", registerError(other.id(), event));
    }

    @Test
    void startedEventIsClosedForRegistration() {
        assertEquals("Событие уже началось, запись закрыта.", registerError(other.id(), startedEvent()));
    }

    @Test
    void publishedFutureEventIsOpen() {
        assertNull(service.registrationClosedReason(published("Кино")));
    }

    @Test
    void registerRequiresUserId() {
        EventListing event = published("Кино");
        assertThrows(NullPointerException.class, () -> service.register(null, event.id()));
    }

    @Test
    void cancelWithoutRegistrationIsRejected() {
        EventListing event = published("Кино");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.cancelRegistration(other.id(), event.id()));
        assertEquals("Вы не записаны на это событие.", error.getMessage());
    }

    @Test
    void cancelRequiresIds() {
        assertThrows(NullPointerException.class, () -> service.cancelRegistration(null, UUID.randomUUID()));
        assertThrows(NullPointerException.class, () -> service.cancelRegistration(other.id(), null));
    }

    @Test
    void myRegistrationsAreSortedByStart() {
        EventListing later = publishedWithCapacity("Позже", null, start.plusDays(2));
        EventListing earlier = publishedWithCapacity("Раньше", null, start);
        service.register(other.id(), later.id());
        service.register(other.id(), earlier.id());
        List<EventListing> found = service.findMyRegistrations(other.id());
        assertEquals("Раньше", found.get(0).details().title());
        assertEquals("Позже", found.get(1).details().title());
    }

    @Test
    void oldFinishedEventsLeaveMyRegistrations() {
        EventListing event = events.create(organizer.id(), new EventListing.Details("Кино", "Смотрим фильм",
                "Игры и кино", "Клуб", OffsetDateTime.now().minusDays(40), null, null));
        registrations.add(event.id(), other.id());
        assertTrue(service.findMyRegistrations(other.id()).isEmpty());
    }

    @Test
    void recentlyFinishedEventStaysInMyRegistrations() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), other.id());
        assertEquals(List.of(event), service.findMyRegistrations(other.id()));
    }

    @Test
    void myRegistrationsRequireUserId() {
        assertThrows(NullPointerException.class, () -> service.findMyRegistrations(null));
    }

    @Test
    void otherUsersDoNotSeeMyRegistrations() {
        service.register(other.id(), published("Кино").id());
        assertFalse(service.findMyRegistrations(other.id()).isEmpty());
        assertTrue(service.findMyRegistrations(third.id()).isEmpty());
    }

    @Test
    void finishedEventIsFinished() {
        assertTrue(service.isFinished(finishedEvent(null)));
        assertFalse(service.isFinished(published("Кино")));
    }

    @Test
    void finishedEventIsClosedForRegistration() {
        assertEquals("Событие уже прошло, запись закрыта.", registerError(other.id(), finishedEvent(null)));
    }

    @Test
    void organizerCanCancelEvent() {
        EventListing event = published("Кино");
        service.cancelEvent(organizer.id(), event.id(), "  Заболел ведущий ");
        EventListing cancelled = events.findById(event.id()).orElseThrow();
        assertEquals("Заболел ведущий", cancelled.cancelReason());
        assertEquals(ListingStatus.ARCHIVED, cancelled.status());
        assertTrue(service.findUpcomingEvents(null, null, false).isEmpty());
    }

    @Test
    void cancelNotifiesParticipantsAndWaitingList() {
        EventListing event = publishedWithCapacity("Квиз", 1, start);
        service.register(other.id(), event.id());
        service.register(third.id(), event.id());
        service.cancelEvent(organizer.id(), event.id(), "Заболел ведущий");
        assertEquals("Событие «Квиз» отменено: Заболел ведущий", inbox(other).getFirst());
        assertEquals("Событие «Квиз» отменено: Заболел ведущий", inbox(third).getFirst());
    }

    @Test
    void cancelledEventIsClosedForRegistration() {
        EventListing event = published("Кино");
        service.cancelEvent(organizer.id(), event.id(), "Заболел ведущий");
        assertEquals("Событие отменено, запись закрыта.", registerError(other.id(), event));
    }

    @Test
    void otherUserCannotCancelEvent() {
        EventListing event = published("Кино");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.cancelEvent(other.id(), event.id(), "Не хочу"));
        assertEquals("Отменить можно только собственное событие.", error.getMessage());
    }

    @Test
    void draftCannotBeCancelled() {
        EventListing event = draft("Кино");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.cancelEvent(organizer.id(), event.id(), "Не хочу"));
        assertEquals("Отменить можно только опубликованное событие.", error.getMessage());
    }

    @Test
    void finishedEventCannotBeCancelled() {
        EventListing event = finishedEvent(null);
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.cancelEvent(organizer.id(), event.id(), "Не хочу"));
        assertEquals("Событие уже прошло, отменить его нельзя.", error.getMessage());
    }

    @Test
    void cancelNeedsReason() {
        EventListing event = published("Кино");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.cancelEvent(organizer.id(), event.id(), " "));
        assertEquals("Поле «Причина отмены» обязательно.", error.getMessage());
    }

    @Test
    void movedEventNotifiesEveryone() {
        EventListing event = publishedWithCapacity("Квиз", 1, start);
        service.register(other.id(), event.id());
        service.register(third.id(), event.id());
        OffsetDateTime later = start.plusDays(1);
        service.updateEvent(organizer.id(), event.id(), new EventListing.Details("Квиз", "Приходите играть",
                "Игры и кино", "Читальный зал", later, null, null, 1));
        String time = later.atZoneSameInstant(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
        String text = "Событие «Квиз» перенесено: теперь " + time + ", Читальный зал";
        assertEquals(text, inbox(other).getFirst());
        assertEquals(text, inbox(third).getFirst());
    }

    @Test
    void newPlaceAloneNotifiesEveryone() {
        EventListing event = published("Кино");
        service.register(other.id(), event.id());
        service.updateEvent(organizer.id(), event.id(), new EventListing.Details("Кино", "Приходите играть",
                "Игры и кино", "Читальный зал", start, start.plusHours(2), null));
        assertTrue(inbox(other).getFirst().endsWith(", Читальный зал"));
    }

    @Test
    void newTitleSendsNothing() {
        EventListing event = published("Кино");
        service.register(other.id(), event.id());
        service.updateEvent(organizer.id(), event.id(), details("Большое кино"));
        assertTrue(inbox(other).isEmpty());
    }

    @Test
    void moreCapacityMovesWaitingUserUp() {
        EventListing event = publishedWithCapacity("Квиз", 1, start);
        service.register(other.id(), event.id());
        service.register(third.id(), event.id());
        service.updateEvent(organizer.id(), event.id(), new EventListing.Details("Квиз", "Приходите играть",
                "Игры и кино", "Клуб общежития 6", start, null, null, 2));
        assertEquals(List.of("Событие «Квиз»: освободилось место, вы в списке участников"), inbox(third));
        assertTrue(inbox(other).isEmpty());
    }

    @Test
    void registrationNotifiesOrganizer() {
        EventListing event = publishedWithCapacity("Квиз", 1, start);
        service.register(other.id(), event.id());
        service.register(third.id(), event.id());
        assertEquals(List.of("Событие «Квиз»: в листе ожидания — Пользователь Номер3",
                "Событие «Квиз»: новый участник — Пользователь Номер2"), inbox(organizer));
    }

    @Test
    void unknownUserIsNamedInNotification() {
        EventListing event = published("Кино");
        service.register(TestUsers.id(9), event.id());
        assertEquals("Событие «Кино»: новый участник — неизвестный пользователь", inbox(organizer).getFirst());
    }

    @Test
    void cancelledRegistrationNotifiesOrganizer() {
        EventListing event = published("Кино");
        service.register(other.id(), event.id());
        service.cancelRegistration(other.id(), event.id());
        assertEquals("Событие «Кино»: запись отменена — Пользователь Номер2", inbox(organizer).getFirst());
    }

    @Test
    void movedUpUserIsNotified() {
        EventListing event = publishedWithCapacity("Квиз", 1, start);
        service.register(other.id(), event.id());
        service.register(third.id(), event.id());
        service.cancelRegistration(other.id(), event.id());
        assertEquals(List.of("Событие «Квиз»: освободилось место, вы в списке участников"), inbox(third));
    }

    @Test
    void leavingWaitingListMovesNobody() {
        EventListing event = publishedWithCapacity("Квиз", 1, start);
        service.register(other.id(), event.id());
        service.register(third.id(), event.id());
        service.cancelRegistration(third.id(), event.id());
        assertTrue(inbox(other).isEmpty());
    }

    @Test
    void finishedRegistrationCannotBeCancelled() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), other.id());
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.cancelRegistration(other.id(), event.id()));
        assertEquals("Событие уже прошло, запись отменить нельзя.", error.getMessage());
    }

    @Test
    void participantCanReviewFinishedEvent() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), other.id());
        assertTrue(service.canReview(other.id(), event));
        assertFalse(service.canReview(third.id(), event));
    }

    @Test
    void upcomingEventCannotBeReviewed() {
        EventListing event = published("Кино");
        service.register(other.id(), event.id());
        assertFalse(service.canReview(other.id(), event));
    }

    @Test
    void waitingUserCannotReview() {
        EventListing event = finishedEvent(1);
        registrations.add(event.id(), other.id());
        registrations.add(event.id(), third.id());
        assertFalse(service.canReview(third.id(), event));
    }

    @Test
    void cancelledEventCannotBeReviewed() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), other.id());
        events.cancel(event.id(), organizer.id(), "Дождь");
        assertFalse(service.canReview(other.id(), events.findById(event.id()).orElseThrow()));
    }

    @Test
    void participantLeavesReviewOfOrganizer() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), other.id());
        service.leaveReview(other.id(), event.id(), 5, "Было весело");
        Review review = service.findEventReviews(event.id()).getFirst();
        assertEquals(organizer.id(), review.targetUserId());
        assertEquals(ReviewRole.EVENT_ORGANIZER, review.targetRole());
        assertEquals("Было весело", review.comment());
        assertFalse(service.canReview(other.id(), event));
        assertEquals("Событие «Кино»: новый отзыв, оценка 5 из 5", inbox(organizer).getFirst());
    }

    @Test
    void secondReviewIsRejected() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), other.id());
        service.leaveReview(other.id(), event.id(), 5, "");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.leaveReview(other.id(), event.id(), 4, ""));
        assertEquals("Отзыв оставляют участники прошедшего события, один раз.", error.getMessage());
    }

    @Test
    void wrongRatingIsRejected() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), other.id());
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.leaveReview(other.id(), event.id(), 6, ""));
        assertEquals("Оценка — число от 1 до 5.", error.getMessage());
        assertThrows(IllegalArgumentException.class, () -> service.leaveReview(other.id(), event.id(), 0, ""));
    }

    @Test
    void organizerRatingIsAverageOfEventReviews() {
        EventListing event = finishedEvent(null);
        registrations.add(event.id(), other.id());
        registrations.add(event.id(), third.id());
        service.leaveReview(other.id(), event.id(), 5, "");
        service.leaveReview(third.id(), event.id(), 4, "");
        assertEquals(new BigDecimal("4.50"), service.organizerRating(organizer.id()));
        assertEquals(2, service.findEventReviews(event.id()).size());
    }

    @Test
    void organizerWithoutReviewsHasNoRating() {
        assertNull(service.organizerRating(organizer.id()));
    }

    @Test
    void otherReviewsDoNotCount() {
        EventListing event = finishedEvent(null);
        reviews.save(new Review(UUID.randomUUID(), other.id(), organizer.id(), UUID.randomUUID(),
                ReviewRole.PERFORMER, 1, "", Instant.now(), false, false));
        assertNull(service.organizerRating(organizer.id()));
        assertTrue(service.findEventReviews(event.id()).isEmpty());
    }
}
