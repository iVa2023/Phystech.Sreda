package phystechsreda.service.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.AccountStatus;
import phystechsreda.model.account.ModerationStanding;
import phystechsreda.model.account.RestrictionType;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.repository.account.InMemoryAccountRepository;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.repository.events.InMemoryEventsRepository;
import phystechsreda.support.TestUsers;

class DefaultEventServiceTest {
    private final InMemoryEventsRepository events = new InMemoryEventsRepository();
    private final InMemoryAccountRepository profiles = new InMemoryAccountRepository();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final DefaultEventService service = new DefaultEventService(events, profiles, users);
    private final User organizer = TestUsers.user(1);
    private final User other = TestUsers.user(2);
    private final OffsetDateTime start = OffsetDateTime.now().plusDays(5);

    @BeforeEach
    void addUsers() {
        users.insert(TestUsers.stored(organizer));
        users.insert(TestUsers.stored(other));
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
        assertThrows(NullPointerException.class, () -> new DefaultEventService(null, profiles, users));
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
}
