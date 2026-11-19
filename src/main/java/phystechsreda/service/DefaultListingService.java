package phystechsreda.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import phystechsreda.model.AccountProfile;
import phystechsreda.model.EventFilter;
import phystechsreda.model.EventListing;
import phystechsreda.model.GoodFilter;
import phystechsreda.model.GoodListing;
import phystechsreda.model.ListingStatus;
import phystechsreda.model.RestrictionType;
import phystechsreda.model.TaskFilter;
import phystechsreda.model.TaskListing;
import phystechsreda.model.UserRole;
import phystechsreda.repository.AccountRepository;
import phystechsreda.repository.ListingRepository;
import phystechsreda.repository.PublishableListingRepository;

public final class DefaultListingService implements ListingService {
    private static final int PAGE_SIZE = 100;
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_CONDITION_LENGTH = 30;
    private static final int MAX_LOCATION_LENGTH = 250;
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");
    private static final BigDecimal MAX_RATING = new BigDecimal("5.00");

    private final PublishableListingRepository<GoodListing, GoodListing.Details> goods;
    private final PublishableListingRepository<EventListing, EventListing.Details> events;
    private final ListingRepository<TaskListing, TaskListing.Details> tasks;
    private final AccountRepository accounts;
    private final Clock clock;

    public DefaultListingService(
            PublishableListingRepository<GoodListing, GoodListing.Details> goods,
            PublishableListingRepository<EventListing, EventListing.Details> events,
            ListingRepository<TaskListing, TaskListing.Details> tasks,
            AccountRepository accounts) {
        this(goods, events, tasks, accounts, Clock.systemDefaultZone());
    }

    public DefaultListingService(
            PublishableListingRepository<GoodListing, GoodListing.Details> goods,
            PublishableListingRepository<EventListing, EventListing.Details> events,
            ListingRepository<TaskListing, TaskListing.Details> tasks,
            AccountRepository accounts,
            Clock clock) {
        this.goods = Objects.requireNonNull(goods);
        this.events = Objects.requireNonNull(events);
        this.tasks = Objects.requireNonNull(tasks);
        this.accounts = Objects.requireNonNull(accounts);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public GoodListing createGood(UUID sellerId, GoodListing.Details details) {
        requireCanPublish(sellerId, false, false);
        return goods.create(sellerId, validateGoodDetails(details));
    }

    @Override
    public GoodListing updateGood(UUID sellerId, UUID goodId, GoodListing.Details details) {
        requireCanPublish(sellerId, false, false);
        GoodListing existing = findGoodOrThrow(goodId);
        if (!existing.sellerId().equals(sellerId)) {
            throw new IllegalStateException("Редактировать можно только собственные вещи.");
        }
        if (existing.status() == ListingStatus.ARCHIVED) {
            throw new IllegalStateException("Архивную вещь нельзя редактировать.");
        }
        return goods.update(goodId, sellerId, validateGoodDetails(details))
                .orElseThrow(() -> new IllegalStateException("Не удалось обновить вещь."));
    }

    @Override
    public GoodListing publishGood(UUID sellerId, UUID goodId) {
        requireCanPublish(sellerId, false, false);
        GoodListing existing = findGoodOrThrow(goodId);
        if (!existing.sellerId().equals(sellerId)) {
            throw new IllegalStateException("Опубликовать можно только собственную вещь.");
        }
        if (existing.status() != ListingStatus.DRAFT) {
            throw new IllegalStateException("Опубликовать можно только черновик.");
        }
        validateGoodDetails(existing.details());
        if (!goods.publish(goodId, sellerId)) {
            throw new IllegalStateException("Не удалось опубликовать вещь.");
        }
        return findGoodOrThrow(goodId);
    }

    @Override
    public void archiveGood(UUID sellerId, UUID goodId) {
        GoodListing existing = findGoodOrThrow(goodId);
        if (!existing.sellerId().equals(sellerId)) {
            throw new IllegalStateException("Снять с публикации можно только собственную вещь.");
        }
        if (existing.status() == ListingStatus.ARCHIVED) {
            throw new IllegalStateException("Вещь уже находится в архиве.");
        }
        if (!goods.withdraw(goodId, sellerId)) {
            throw new IllegalStateException("Не удалось архивировать вещь.");
        }
    }

    @Override
    public List<GoodListing> findMyGoods(UUID sellerId) {
        Objects.requireNonNull(sellerId, "sellerId is null");
        return goods.findByAuthor(sellerId);
    }

    @Override
    public List<GoodListing> searchGoods(GoodFilter filter) {
        GoodFilter criteria = (filter == null) ? GoodFilter.all() : filter;
        return loadAllVisible(goods).stream()
                .filter(good -> matchesQuery(criteria.query(),
                        good.details().title(), good.details().description(), good.details().category()))
                .filter(good -> matchesExactIgnoreCase(criteria.category(), good.details().category()))
                .filter(good -> matchesExactIgnoreCase(criteria.condition(), good.details().condition()))
                .filter(good -> matchesMaxPrice(criteria.maxPrice(), good.details().price()))
                .toList();
    }

    @Override
    public GoodListing getGood(UUID viewerId, UUID goodId) {
        GoodListing good = findGoodOrThrow(goodId);
        if (good.status() != ListingStatus.PUBLISHED
                && !good.sellerId().equals(viewerId)
                && !isModeratorOrAdmin(viewerId)) {
            throw new IllegalStateException("Это объявление недоступно для просмотра.");
        }
        return good;
    }

    @Override
    public EventListing createEventDraft(UUID organizerId, EventListing.Details details) {
        requireCanPublish(organizerId, false, true);
        return events.create(organizerId, validateEventDetails(details, false));
    }

    @Override
    public EventListing updateEvent(UUID organizerId, UUID eventId, EventListing.Details details) {
        requireCanPublish(organizerId, false, true);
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
        requireCanPublish(organizerId, false, true);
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
            throw new IllegalStateException("Скрыть или архивировать можно только собственное событие.");
        }
        if (existing.status() == ListingStatus.ARCHIVED) {
            throw new IllegalStateException("Событие уже находится в архиве.");
        }
        if (!events.withdraw(eventId, organizerId)) {
            throw new IllegalStateException("Не удалось архивировать событие.");
        }
    }

    @Override
    public List<EventListing> findMyEvents(UUID organizerId) {
        Objects.requireNonNull(organizerId, "organizerId is null");
        return events.findByAuthor(organizerId);
    }

    @Override
    public List<EventListing> searchEvents(EventFilter filter) {
        EventFilter criteria = (filter == null) ? EventFilter.all() : filter;
        return loadAllVisible(events).stream()
                .filter(event -> matchesQuery(criteria.query(),
                        event.details().title(), event.details().description(),
                        event.details().category(), event.details().location()))
                .filter(event -> matchesExactIgnoreCase(criteria.category(), event.details().category()))
                .filter(event -> matchesMaxPrice(criteria.maxPrice(), event.details().price()))
                .filter(event -> criteria.from() == null || !event.details().startsAt().isBefore(criteria.from()))
                .filter(event -> criteria.to() == null || !event.details().startsAt().isAfter(criteria.to()))
                .toList();
    }

    @Override
    public EventListing getEvent(UUID viewerId, UUID eventId) {
        EventListing event = findEventOrThrow(eventId);
        if (event.status() != ListingStatus.PUBLISHED
                && !event.organizerId().equals(viewerId)
                && !isModeratorOrAdmin(viewerId)) {
            throw new IllegalStateException("Это событие недоступно для просмотра.");
        }
        return event;
    }

    @Override
    public TaskListing createTask(UUID customerId, TaskListing.Details details) {
        requireCanPublish(customerId, true, false);
        return tasks.create(customerId, validateTaskDetails(details));
    }

    @Override
    public TaskListing updateTask(UUID customerId, UUID taskId, TaskListing.Details details) {
        requireCanPublish(customerId, true, false);
        TaskListing existing = findTaskOrThrow(taskId);
        if (!existing.customerId().equals(customerId)) {
            throw new IllegalStateException("Изменять можно только собственные задания.");
        }
        if (!isOpenTask(existing)) {
            throw new IllegalStateException(
                    "Изменить условия можно только у открытого задания до выбора исполнителя.");
        }
        return tasks.update(taskId, customerId, validateTaskDetails(details))
                .orElseThrow(() -> new IllegalStateException("Не удалось обновить задание."));
    }

    @Override
    public void cancelTask(UUID customerId, UUID taskId) {
        TaskListing existing = findTaskOrThrow(taskId);
        if (!existing.customerId().equals(customerId)) {
            throw new IllegalStateException("Снять с публикации можно только собственное задание.");
        }
        if (!isOpenTask(existing)) {
            throw new IllegalStateException(
                    "Прямая отмена недоступна: исполнитель уже выбран или задание закрыто.");
        }
        if (!tasks.withdraw(taskId, customerId)) {
            throw new IllegalStateException("Не удалось снять задание с публикации.");
        }
    }

    @Override
    public List<TaskListing> findMyTasks(UUID customerId) {
        Objects.requireNonNull(customerId, "customerId is null");
        return tasks.findByAuthor(customerId);
    }

    @Override
    public List<TaskListing> searchTasks(TaskFilter filter) {
        TaskFilter criteria = (filter == null) ? TaskFilter.all() : filter;
        return loadAllVisible(tasks).stream()
                .filter(task -> matchesQuery(criteria.query(),
                        task.details().title(), task.details().description(),
                        task.details().category(), String.join(" ", task.details().requiredSkills())))
                .filter(task -> matchesExactIgnoreCase(criteria.category(), task.details().category()))
                .filter(task -> criteria.rewardKind() == null
                        || task.details().rewardKind() == criteria.rewardKind())
                .toList();
    }

    @Override
    public TaskListing getTask(UUID viewerId, UUID taskId) {
        TaskListing task = findTaskOrThrow(taskId);
        if (!isOpenTask(task)
                && !task.customerId().equals(viewerId)
                && !Objects.equals(task.assigneeId(), viewerId)
                && !isModeratorOrAdmin(viewerId)) {
            throw new IllegalStateException("Это задание недоступно для просмотра.");
        }
        return task;
    }

    private void requireCanPublish(UUID userId, boolean requireContact, boolean organizingEvent) {
        Objects.requireNonNull(userId, "userId is null");
        AccountProfile profile = accounts.findByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("Профиль пользователя не найден."));
        if (!profile.emailVerified()) {
            throw new IllegalStateException(
                    "Подтвердите почту @phystech.edu, чтобы создавать и публиковать объявления.");
        }
        if (!profile.standing().canPublish()) {
            String reason = profile.standing().reason();
            throw new IllegalStateException(reason.isEmpty()
                    ? "Публикация запрещена ограничениями аккаунта."
                    : "Публикация запрещена: " + reason);
        }
        if (organizingEvent
                && profile.standing().activeRestrictions().contains(RestrictionType.CANNOT_ORGANIZE_EVENTS)) {
            throw new IllegalStateException("Вам запрещено организовывать мероприятия.");
        }
        if (requireContact && !profile.contactInfo().isCompleteForDeals()) {
            throw new IllegalStateException(
                    "Заполните Telegram или телефон в профиле перед публикацией задания.");
        }
    }

    private boolean isModeratorOrAdmin(UUID userId) {
        if (userId == null) {
            return false;
        }
        return accounts.findByUserId(userId)
                .map(profile -> profile.roles().contains(UserRole.MODERATOR)
                        || profile.roles().contains(UserRole.DORM_ADMIN))
                .orElse(false);
    }

    private GoodListing findGoodOrThrow(UUID goodId) {
        Objects.requireNonNull(goodId, "goodId is null");
        return goods.findById(goodId)
                .orElseThrow(() -> new IllegalArgumentException("Вещь не найдена."));
    }

    private EventListing findEventOrThrow(UUID eventId) {
        Objects.requireNonNull(eventId, "eventId is null");
        return events.findById(eventId)
                .orElseThrow(() -> new IllegalArgumentException("Событие не найдено."));
    }

    private TaskListing findTaskOrThrow(UUID taskId) {
        Objects.requireNonNull(taskId, "taskId is null");
        return tasks.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("Задание не найдено."));
    }

    private GoodListing.Details validateGoodDetails(GoodListing.Details details) {
        if (details == null) {
            throw new IllegalArgumentException("Данные вещи не указаны.");
        }
        String title = requireBoundedText(details.title(), "Название", MAX_TITLE_LENGTH);
        String description = requireText(details.description(), "Описание");
        String category = requireText(details.category(), "Категория");
        String condition = requireBoundedText(details.condition(), "Состояние", MAX_CONDITION_LENGTH);
        BigDecimal price = validatePrice(details.price(), false);
        return new GoodListing.Details(title, description, category, condition, price);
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
        if (requireFuture && !startsAt.isAfter(OffsetDateTime.now(clock))) {
            throw new IllegalArgumentException("Дата начала события должна быть в будущем.");
        }
        OffsetDateTime endsAt = details.endsAt();
        if (endsAt != null && !endsAt.isAfter(startsAt)) {
            throw new IllegalArgumentException("Время окончания должно быть позже времени начала.");
        }
        BigDecimal price = validatePrice(details.price(), false);
        return new EventListing.Details(title, description, category, location, startsAt, endsAt, price);
    }

    private TaskListing.Details validateTaskDetails(TaskListing.Details details) {
        if (details == null) {
            throw new IllegalArgumentException("Данные задания не указаны.");
        }
        String title = requireBoundedText(details.title(), "Название", MAX_TITLE_LENGTH);
        String description = requireText(details.description(), "Описание");
        String category = requireText(details.category(), "Категория");
        OffsetDateTime deadlineAt = details.deadlineAt();
        if (deadlineAt == null || !deadlineAt.isAfter(OffsetDateTime.now(clock))) {
            throw new IllegalArgumentException("Срок выполнения должен быть указан в будущем.");
        }
        String room = blankToNull(details.room());
        List<String> skills = normalizeSkills(details.requiredSkills());
        BigDecimal minRating = validateMinRating(details.minRating());
        TaskListing.RewardKind rewardKind = details.rewardKind();
        if (rewardKind == null) {
            throw new IllegalArgumentException("Выберите тип вознаграждения.");
        }

        BigDecimal price = null;
        String barterDescription = blankToNull(details.barterDescription());
        switch (rewardKind) {
            case PAID -> {
                if (barterDescription != null) {
                    throw new IllegalArgumentException(
                            "Для оплачиваемого задания описание бартера не указывается.");
                }
                price = validatePrice(details.price(), true);
            }
            case BARTER -> {
                if (details.price() != null) {
                    throw new IllegalArgumentException("Для бартера денежная цена не указывается.");
                }
                price = null;
            }
            case FREE -> {
                if (details.price() != null || barterDescription != null) {
                    throw new IllegalArgumentException(
                            "Для бесплатного задания цена и условия бартера не указываются.");
                }
                price = null;
            }
        }
        return new TaskListing.Details(
                title, description, category, deadlineAt, room, skills,
                minRating, rewardKind, price, barterDescription);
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

    private static BigDecimal validatePrice(BigDecimal price, boolean strictlyPositive) {
        if (price == null) {
            return null;
        }
        if (strictlyPositive && price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Цена должна быть больше 0.");
        }
        if (!strictlyPositive && price.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Цена не может быть отрицательной.");
        }
        if (price.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Цена указывается не точнее копеек (до 2 знаков).");
        }
        if (price.compareTo(MAX_PRICE) > 0) {
            throw new IllegalArgumentException("Цена превышает допустимый предел.");
        }
        return price;
    }

    private static BigDecimal validateMinRating(BigDecimal minRating) {
        if (minRating == null) {
            return null;
        }
        if (minRating.compareTo(BigDecimal.ONE) < 0 || minRating.compareTo(MAX_RATING) > 0) {
            throw new IllegalArgumentException("Порог рейтинга должен быть от 1.00 до 5.00.");
        }
        if (minRating.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Порог рейтинга указывается с точностью до 2 знаков.");
        }
        return minRating;
    }

    private static List<String> normalizeSkills(List<String> rawSkills) {
        if (rawSkills == null || rawSkills.isEmpty()) {
            return List.of();
        }
        var unique = new LinkedHashSet<String>();
        for (String skill : rawSkills) {
            if (skill != null && !skill.isBlank()) {
                unique.add(skill.strip());
            }
        }
        return List.copyOf(unique);
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.strip();
    }

    private static boolean isOpenTask(TaskListing task) {
        return task.status() == TaskListing.Status.OPEN
                || task.status() == TaskListing.Status.REOPENED;
    }

    private static <T> List<T> loadAllVisible(ListingRepository<T, ?> repository) {
        List<T> all = new ArrayList<>();
        int offset = 0;
        while (true) {
            List<T> page = repository.findVisible(PAGE_SIZE, offset);
            all.addAll(page);
            if (page.size() < PAGE_SIZE) {
                return List.copyOf(all);
            }
            offset += PAGE_SIZE;
        }
    }

    private static boolean matchesQuery(String query, String... fields) {
        if (query.isEmpty()) {
            return true;
        }
        String needle = query.toLowerCase(Locale.ROOT);
        for (String field : fields) {
            if (field != null && field.toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesExactIgnoreCase(String filterValue, String actualValue) {
        return filterValue.isEmpty()
                || (actualValue != null && actualValue.equalsIgnoreCase(filterValue));
    }

    private static boolean matchesMaxPrice(BigDecimal maxPrice, BigDecimal actualPrice) {
        return maxPrice == null || actualPrice == null || actualPrice.compareTo(maxPrice) <= 0;
    }
}