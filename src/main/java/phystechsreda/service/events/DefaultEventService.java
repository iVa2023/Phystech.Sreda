package phystechsreda.service.events;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.RestrictionType;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.repository.account.AccountRepository;
import phystechsreda.repository.auth.UserRepository;
import phystechsreda.repository.common.PublishableListingRepository;

public final class DefaultEventService implements EventService {
    private static final int LIST_SIZE = 100;
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_LOCATION_LENGTH = 250;
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");

    private final PublishableListingRepository<EventListing, EventListing.Details> events;
    private final AccountRepository accounts;
    private final UserRepository users;

    public DefaultEventService(
            PublishableListingRepository<EventListing, EventListing.Details> events,
            AccountRepository accounts, UserRepository users) {
        this.events = Objects.requireNonNull(events);
        this.accounts = Objects.requireNonNull(accounts);
        this.users = Objects.requireNonNull(users);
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
        return events.update(eventId, organizerId, validateEventDetails(details, requireFuture))
                .orElseThrow(() -> new IllegalStateException("Не удалось обновить событие."));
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
    public List<EventListing> findMyEvents(UUID organizerId) {
        Objects.requireNonNull(organizerId, "organizerId is null");
        return events.findByAuthor(organizerId);
    }

    @Override
    public List<EventListing> findUpcomingEvents(String word, String category, boolean onlyFree) {
        List<EventListing> upcoming = new ArrayList<>();
        for (EventListing event : events.findVisible(LIST_SIZE, 0)) {
            EventListing.Details details = event.details();
            OffsetDateTime finish = details.endsAt() == null ? details.startsAt() : details.endsAt();
            String text = (details.title() + " " + details.description()).toLowerCase(Locale.ROOT);
            boolean free = details.price() == null || details.price().signum() == 0;
            if (!finish.isAfter(OffsetDateTime.now())) continue;
            if (isBlocked(event.organizerId())) continue;
            if (word != null && !text.contains(word.toLowerCase(Locale.ROOT))) continue;
            if (category != null && !category.equals(details.category())) continue;
            if (onlyFree && !free) continue;
            upcoming.add(event);
        }
        upcoming.sort(Comparator.comparing((EventListing event) -> event.details().startsAt()));
        return upcoming;
    }

    private boolean isBlocked(UUID userId) {
        Optional<StoredUser> user = users.findById(userId);
        return user.isPresent() && user.get().user().blocked();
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
        return new EventListing.Details(title, description, category, location, startsAt, endsAt, price);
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
