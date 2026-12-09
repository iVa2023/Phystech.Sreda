package phystechsreda.service.events;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.RestrictionType;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.events.EventRegistrations;
import phystechsreda.repository.account.AccountRepository;
import phystechsreda.repository.account.ReviewRepository;
import phystechsreda.repository.auth.UserRepository;
import phystechsreda.repository.events.EventRegistrationRepository;
import phystechsreda.repository.events.EventRepository;
import phystechsreda.service.account.AccountService;
import phystechsreda.service.notifications.NotificationService;

public final class DefaultEventService implements EventService {
    private static final int LIST_SIZE = 100;
    private static final int RECENT_DAYS = 30;
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_LOCATION_LENGTH = 250;
    private static final int MAX_REASON_LENGTH = 500;
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final EventRepository events;
    private final EventRegistrationRepository registrations;
    private final AccountRepository accounts;
    private final UserRepository users;
    private final ReviewRepository reviews;
    private final AccountService accountService;
    private final NotificationService notifications;

    public DefaultEventService(EventRepository events, EventRegistrationRepository registrations,
                               AccountRepository accounts, UserRepository users, ReviewRepository reviews,
                               AccountService accountService, NotificationService notifications) {
        this.events = Objects.requireNonNull(events);
        this.registrations = Objects.requireNonNull(registrations);
        this.accounts = Objects.requireNonNull(accounts);
        this.users = Objects.requireNonNull(users);
        this.reviews = Objects.requireNonNull(reviews);
        this.accountService = Objects.requireNonNull(accountService);
        this.notifications = Objects.requireNonNull(notifications);
    }

    @Override
    public EventListing createEventDraft(UUID organizerId, EventListing.Details details) {
        requireCanPublish(organizerId);
        return events.create(organizerId, validateEventDetails(details, false));
    }

    @Override
    public EventListing updateEvent(UUID organizerId, UUID eventId, EventListing.Details details) {
        requireCanPublish(organizerId);
        EventListing existing = findEventOrThrow(eventId);
        if (!existing.organizerId().equals(organizerId)) {
            throw new IllegalStateException("Редактировать можно только собственные события.");
        }
        if (existing.status() == ListingStatus.ARCHIVED) {
            throw new IllegalStateException("Архивное событие нельзя редактировать.");
        }
        boolean requireFuture = existing.status() == ListingStatus.PUBLISHED;
        EventRegistrations before = registrationsOf(existing);
        EventListing updated = events.update(eventId, organizerId, validateEventDetails(details, requireFuture))
                .orElseThrow(() -> new IllegalStateException("Не удалось обновить событие."));
        EventListing.Details newDetails = updated.details();
        boolean moved = !existing.details().startsAt().isEqual(newDetails.startsAt())
                || !existing.details().location().equals(newDetails.location());
        if (moved) {
            String start = TIME.format(newDetails.startsAt().atZoneSameInstant(ZoneId.systemDefault()));
            notifyEveryone(updated, "перенесено: теперь " + start + ", " + newDetails.location());
        }
        notifyNewParticipants(updated, before);
        return updated;
    }

    @Override
    public EventListing publishEvent(UUID organizerId, UUID eventId) {
        requireCanPublish(organizerId);
        EventListing existing = findEventOrThrow(eventId);
        if (!existing.organizerId().equals(organizerId)) {
            throw new IllegalStateException("Опубликовать можно только собственное событие.");
        }
        if (existing.status() != ListingStatus.DRAFT) {
            throw new IllegalStateException("Опубликовать можно только черновик события.");
        }
        validateEventDetails(existing.details(), true);
        if (!events.publish(eventId, organizerId)) {
            throw new IllegalStateException("Не удалось опубликовать событие.");
        }
        return findEventOrThrow(eventId);
    }

    @Override
    public void archiveEvent(UUID organizerId, UUID eventId) {
        EventListing existing = findEventOrThrow(eventId);
        if (!existing.organizerId().equals(organizerId)) {
            throw new IllegalStateException("Убрать в архив можно только собственное событие.");
        }
        if (existing.status() == ListingStatus.ARCHIVED) {
            throw new IllegalStateException("Событие уже находится в архиве.");
        }
        if (!events.withdraw(eventId, organizerId)) {
            throw new IllegalStateException("Не удалось убрать событие в архив.");
        }
    }

    @Override
    public void cancelEvent(UUID organizerId, UUID eventId, String reason) {
        EventListing existing = findEventOrThrow(eventId);
        if (!existing.organizerId().equals(organizerId)) {
            throw new IllegalStateException("Отменить можно только собственное событие.");
        }
        if (existing.status() != ListingStatus.PUBLISHED) {
            throw new IllegalStateException("Отменить можно только опубликованное событие.");
        }
        if (isFinished(existing)) {
            throw new IllegalStateException("Событие уже прошло, отменить его нельзя.");
        }
        String text = requireBoundedText(reason, "Причина отмены", MAX_REASON_LENGTH);
        if (!events.cancel(eventId, organizerId, text)) {
            throw new IllegalStateException("Не удалось отменить событие.");
        }
        notifyEveryone(existing, "отменено: " + text);
    }

    @Override
    public List<EventListing> findMyEvents(UUID organizerId) {
        Objects.requireNonNull(organizerId, "organizerId is null");
        return events.findByAuthor(organizerId);
    }

    @Override
    public List<EventListing> findUpcomingEvents(String word, String category, boolean onlyFree) {
        List<EventListing> upcoming = new ArrayList<>();
        for (EventListing event : events.findVisible(LIST_SIZE, 0)) {
            EventListing.Details details = event.details();
            String text = (details.title() + " " + details.description()).toLowerCase(Locale.ROOT);
            boolean free = details.price() == null || details.price().signum() == 0;
            if (isFinished(event)) continue;
            if (isBlocked(event.organizerId())) continue;
            if (word != null && !text.contains(word.toLowerCase(Locale.ROOT))) continue;
            if (category != null && !category.equals(details.category())) continue;
            if (onlyFree && !free) continue;
            upcoming.add(event);
        }
        upcoming.sort(Comparator.comparing((EventListing event) -> event.details().startsAt()));
        return upcoming;
    }

    @Override
    public boolean isFinished(EventListing event) {
        return !finishOf(event).isAfter(OffsetDateTime.now());
    }

    @Override
    public EventRegistrations findRegistrations(UUID eventId) {
        return registrationsOf(findEventOrThrow(eventId));
    }

    @Override
    public String registrationClosedReason(EventListing event) {
        if (event.cancelReason() != null) {
            return "Событие отменено, запись закрыта.";
        }
        if (event.status() == ListingStatus.DRAFT) {
            return "Событие ещё не опубликовано, запись закрыта.";
        }
        if (event.status() == ListingStatus.ARCHIVED) {
            return "Событие убрано в архив, запись закрыта.";
        }
        if (event.hiddenReason() != null) {
            return "Событие скрыто модератором, запись закрыта.";
        }
        if (isFinished(event)) {
            return "Событие уже прошло, запись закрыта.";
        }
        if (!event.details().startsAt().isAfter(OffsetDateTime.now())) {
            return "Событие уже началось, запись закрыта.";
        }
        return null;
    }

    @Override
    public EventRegistrations register(UUID userId, UUID eventId) {
        Objects.requireNonNull(userId, "userId is null");
        EventListing event = findEventOrThrow(eventId);
        String closedReason = registrationClosedReason(event);
        if (closedReason != null) {
            throw new IllegalStateException(closedReason);
        }
        if (event.organizerId().equals(userId)) {
            throw new IllegalStateException("Организатор не может записаться на своё событие.");
        }
        if (!registrations.add(eventId, userId)) {
            throw new IllegalStateException("Вы уже записаны на это событие.");
        }
        EventRegistrations result = registrationsOf(event);
        String what = result.waitingPlace(userId) == 0 ? "новый участник — " : "в листе ожидания — ";
        notifications.notify(event.organizerId(), eventTitle(event) + ": " + what + nameOf(userId));
        return result;
    }

    @Override
    public void cancelRegistration(UUID userId, UUID eventId) {
        Objects.requireNonNull(userId, "userId is null");
        EventListing event = findEventOrThrow(eventId);
        if (isFinished(event)) {
            throw new IllegalStateException("Событие уже прошло, запись отменить нельзя.");
        }
        EventRegistrations before = registrationsOf(event);
        if (!registrations.remove(eventId, userId)) {
            throw new IllegalStateException("Вы не записаны на это событие.");
        }
        notifications.notify(event.organizerId(), eventTitle(event) + ": запись отменена — " + nameOf(userId));
        notifyNewParticipants(event, before);
    }

    @Override
    public List<EventListing> findMyRegistrations(UUID userId) {
        Objects.requireNonNull(userId, "userId is null");
        OffsetDateTime oldest = OffsetDateTime.now().minusDays(RECENT_DAYS);
        List<EventListing> found = new ArrayList<>();
        for (UUID eventId : registrations.findEvents(userId)) {
            EventListing event = findEventOrThrow(eventId);
            if (finishOf(event).isAfter(oldest)) found.add(event);
        }
        found.sort(Comparator.comparing((EventListing event) -> event.details().startsAt()));
        return found;
    }

    @Override
    public BigDecimal organizerRating(UUID organizerId) {
        int sum = 0;
        int count = 0;
        for (Review review : reviews.findByTargetUserId(organizerId)) {
            if (review.targetRole() == ReviewRole.EVENT_ORGANIZER) {
                sum = sum + review.rating();
                count = count + 1;
            }
        }
        if (count == 0) {
            return null;
        }
        return BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
    }

    @Override
    public List<Review> findEventReviews(UUID eventId) {
        EventListing event = findEventOrThrow(eventId);
        List<Review> found = new ArrayList<>();
        for (Review review : reviews.findByTargetUserId(event.organizerId())) {
            if (review.dealId().equals(eventId)) found.add(review);
        }
        return found;
    }

    @Override
    public boolean canReview(UUID userId, EventListing event) {
        if (event.cancelReason() != null || !isFinished(event)) {
            return false;
        }
        if (!registrationsOf(event).participants().contains(userId)) {
            return false;
        }
        for (Review review : findEventReviews(event.id())) {
            if (review.authorId().equals(userId)) return false;
        }
        return true;
    }

    @Override
    public void leaveReview(UUID userId, UUID eventId, int rating, String comment) {
        EventListing event = findEventOrThrow(eventId);
        if (!canReview(userId, event)) {
            throw new IllegalStateException("Отзыв оставляют участники прошедшего события, один раз.");
        }
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("Оценка — число от 1 до 5.");
        }
        accountService.leaveReview(userId, event.organizerId(), eventId, ReviewRole.EVENT_ORGANIZER, rating, comment);
        notifications.notify(event.organizerId(), eventTitle(event) + ": новый отзыв, оценка " + rating + " из 5");
    }

    private EventRegistrations registrationsOf(EventListing event) {
        return new EventRegistrations(event.details().capacity(), registrations.findUsers(event.id()));
    }

    private void notifyEveryone(EventListing event, String text) {
        for (UUID userId : registrations.findUsers(event.id())) {
            notifications.notify(userId, eventTitle(event) + " " + text);
        }
    }

    private void notifyNewParticipants(EventListing event, EventRegistrations before) {
        for (UUID userId : registrationsOf(event).participants()) {
            if (!before.participants().contains(userId)) {
                notifications.notify(userId, eventTitle(event) + ": освободилось место, вы в списке участников");
            }
        }
    }

    private String eventTitle(EventListing event) {
        return "Событие «" + event.details().title() + "»";
    }

    private String nameOf(UUID userId) {
        Optional<StoredUser> user = users.findById(userId);
        if (user.isEmpty()) return "неизвестный пользователь";
        return user.get().user().name();
    }

    private static OffsetDateTime finishOf(EventListing event) {
        EventListing.Details details = event.details();
        return details.endsAt() == null ? details.startsAt() : details.endsAt();
    }

    private boolean isBlocked(UUID userId) {
        Optional<StoredUser> user = users.findById(userId);
        return user.isPresent() && user.get().user().blocked();
    }

    @Override
    public void checkCanCreate(UUID organizerId) {
        requireCanPublish(organizerId);
    }

    private void requireCanPublish(UUID userId) {
        Objects.requireNonNull(userId, "userId is null");
        AccountProfile profile = accounts.findByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("Профиль пользователя не найден."));
        if (!profile.emailVerified()) {
            throw new IllegalStateException(
                    "Подтвердите почту @phystech.edu, чтобы создавать и публиковать события.");
        }
        if (!profile.standing().canPublish()) {
            String reason = profile.standing().reason();
            throw new IllegalStateException(reason.isEmpty()
                    ? "Публикация запрещена ограничениями аккаунта."
                    : "Публикация запрещена: " + reason);
        }
        if (profile.standing().activeRestrictions().contains(RestrictionType.CANNOT_ORGANIZE_EVENTS)) {
            throw new IllegalStateException("Вам запрещено организовывать мероприятия.");
        }
    }

    private EventListing findEventOrThrow(UUID eventId) {
        Objects.requireNonNull(eventId, "eventId is null");
        return events.findById(eventId)
                .orElseThrow(() -> new IllegalArgumentException("Событие не найдено."));
    }

    private EventListing.Details validateEventDetails(EventListing.Details details, boolean requireFuture) {
        if (details == null) {
            throw new IllegalArgumentException("Данные события не указаны.");
        }
        String title = requireBoundedText(details.title(), "Название", MAX_TITLE_LENGTH);
        String description = requireText(details.description(), "Описание");
        String category = requireText(details.category(), "Категория");
        String location = requireBoundedText(details.location(), "Место проведения", MAX_LOCATION_LENGTH);
        OffsetDateTime startsAt = details.startsAt();
        if (startsAt == null) {
            throw new IllegalArgumentException("Укажите дату и время начала события.");
        }
        if (requireFuture && !startsAt.isAfter(OffsetDateTime.now())) {
            throw new IllegalArgumentException("Дата начала события должна быть в будущем.");
        }
        OffsetDateTime endsAt = details.endsAt();
        if (endsAt != null && !endsAt.isAfter(startsAt)) {
            throw new IllegalArgumentException("Время окончания должно быть позже времени начала.");
        }
        BigDecimal price = validatePrice(details.price());
        Integer capacity = details.capacity();
        if (capacity != null && capacity < 1) {
            throw new IllegalArgumentException("Число мест должно быть больше нуля.");
        }
        return new EventListing.Details(title, description, category, location, startsAt, endsAt, price, capacity);
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Поле «" + fieldName + "» обязательно.");
        }
        return value.strip();
    }

    private static String requireBoundedText(String value, String fieldName, int maxLength) {
        String stripped = requireText(value, fieldName);
        if (stripped.length() > maxLength) {
            throw new IllegalArgumentException(
                    "Поле «" + fieldName + "» не может быть длиннее " + maxLength + " символов.");
        }
        return stripped;
    }

    private static BigDecimal validatePrice(BigDecimal price) {
        if (price == null) {
            return null;
        }
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Цена не может быть отрицательной.");
        }
        if (price.compareTo(MAX_PRICE) > 0) {
            throw new IllegalArgumentException("Цена превышает допустимый предел.");
        }
        return price;
    }
}
