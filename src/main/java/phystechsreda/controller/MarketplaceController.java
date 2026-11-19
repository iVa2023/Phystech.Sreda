package phystechsreda.controller;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Scanner;
import java.util.UUID;
import java.util.function.Consumer;
import phystechsreda.model.EventFilter;
import phystechsreda.model.EventListing;
import phystechsreda.model.GoodFilter;
import phystechsreda.model.GoodListing;
import phystechsreda.model.ListingStatus;
import phystechsreda.model.PublicAccountView;
import phystechsreda.model.TaskFilter;
import phystechsreda.model.TaskListing;
import phystechsreda.service.AccountService;
import phystechsreda.service.ListingService;

public final class MarketplaceController {
    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ListingService listings;
    private final AccountService accounts;
    private final Scanner scanner;

    public MarketplaceController(ListingService listings, AccountService accounts, Scanner scanner) {
        this.listings = Objects.requireNonNull(listings);
        this.accounts = Objects.requireNonNull(accounts);
        this.scanner = Objects.requireNonNull(scanner);
    }

    public void openGoodsMenu(UUID userId) {
        String menu = """

                Барахолка (вещи)
                1. Каталог и поиск вещей
                2. Открыть карточку вещи по ID
                3. Мои вещи
                4. Добавить вещь (черновик)
                5. Опубликовать черновик вещи
                6. Редактировать вещь
                7. Снять вещь в архив
                Введите esc, чтобы вернуться в личный кабинет.""";
        runMenu(menu, command -> {
            switch (command) {
                case "1" -> searchGoods();
                case "2" -> showGoodCard(userId, readId("ID вещи: "));
                case "3" -> printGoodList(listings.findMyGoods(userId));
                case "4" -> createGood(userId);
                case "5" -> {
                    GoodListing published = listings.publishGood(userId, readId("ID черновика вещи: "));
                    System.out.println("Вещь опубликована. ID: " + published.id());
                }
                case "6" -> editGood(userId);
                case "7" -> {
                    listings.archiveGood(userId, readId("ID вещи: "));
                    System.out.println("Вещь перемещена в архив.");
                }
                default -> System.out.println("Неизвестная команда.");
            }
        });
    }

    public void openEventsMenu(UUID userId) {
        String menu = """

                События
                1. Каталог и поиск событий
                2. Открыть карточку события по ID
                3. Мои события
                4. Создать черновик события
                5. Опубликовать черновик события
                6. Редактировать событие
                7. Снять событие в архив
                Введите esc, чтобы вернуться в личный кабинет.""";
        runMenu(menu, command -> {
            switch (command) {
                case "1" -> searchEvents();
                case "2" -> showEventCard(userId, readId("ID события: "));
                case "3" -> printEventList(listings.findMyEvents(userId));
                case "4" -> createEvent(userId);
                case "5" -> {
                    EventListing published = listings.publishEvent(userId, readId("ID черновика события: "));
                    System.out.println("Событие опубликовано. ID: " + published.id());
                }
                case "6" -> editEvent(userId);
                case "7" -> {
                    listings.archiveEvent(userId, readId("ID события: "));
                    System.out.println("Событие перемещено в архив.");
                }
                default -> System.out.println("Неизвестная команда.");
            }
        });
    }

    public void openTasksMenu(UUID userId) {
        String menu = """

                Обмен услугами (задания)
                1. Каталог и поиск заданий
                2. Открыть карточку задания по ID
                3. Мои задания
                4. Опубликовать задание
                5. Редактировать открытое задание
                6. Снять задание с публикации
                Введите esc, чтобы вернуться в личный кабинет.""";
        runMenu(menu, command -> {
            switch (command) {
                case "1" -> searchTasks();
                case "2" -> showTaskCard(userId, readId("ID задания: "));
                case "3" -> printTaskList(listings.findMyTasks(userId));
                case "4" -> createTask(userId);
                case "5" -> editTask(userId);
                case "6" -> {
                    listings.cancelTask(userId, readId("ID задания: "));
                    System.out.println("Задание снято с публикации.");
                }
                default -> System.out.println("Неизвестная команда.");
            }
        });
    }

    private void runMenu(String menuText, Consumer<String> handler) {
        while (true) {
            System.out.println(menuText);
            String command;
            try {
                command = read("Действие: ");
            } catch (InputCancelled e) {
                return;
            }
            try {
                handler.accept(command);
            } catch (InputCancelled e) {
                System.out.println("Действие отменено.");
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void searchGoods() {
        String query = read("Поиск по словам (Enter — без фильтра): ");
        String category = read("Категория (Enter — любая): ");
        String condition = read("Состояние (Enter — любое): ");
        BigDecimal maxPrice = readOptionalDecimal("Максимальная цена в рублях (Enter — любая): ");
        printGoodList(listings.searchGoods(new GoodFilter(query, category, condition, maxPrice)));
    }

    private void createGood(UUID userId) {
        String title = read("Название: ");
        String description = read("Описание: ");
        String category = read("Категория: ");
        String condition = read("Состояние (например Новое / Б/у): ");
        BigDecimal price = readOptionalDecimal("Цена в рублях (Enter — бесплатно / договорная): ");
        GoodListing created = listings.createGood(
                userId, new GoodListing.Details(title, description, category, condition, price));
        System.out.println("Черновик вещи создан. ID: " + created.id());
        if (readYesNo("Опубликовать сразу? (да/нет): ")) {
            listings.publishGood(userId, created.id());
            System.out.println("Вещь опубликована в каталоге.");
        }
    }

    private void editGood(UUID userId) {
        UUID id = readId("ID вещи: ");
        var d = listings.getGood(userId, id).details();
        listings.updateGood(userId, id, new GoodListing.Details(
                readOrKeep("Название", d.title()),
                readOrKeep("Описание", d.description()),
                readOrKeep("Категория", d.category()),
                readOrKeep("Состояние", d.condition()),
                readDecimalOrKeep("Цена", d.price())));
        System.out.println("Вещь обновлена.");
    }

    private void showGoodCard(UUID viewerId, UUID goodId) {
        GoodListing good = listings.getGood(viewerId, goodId);
        var d = good.details();
        System.out.println("Вещь: " + d.title() + " [" + formatListingStatus(good.status()) + "]");
        System.out.println("ID: " + good.id());
        System.out.println("Категория: " + d.category() + " | Состояние: " + d.condition());
        System.out.println("Цена: " + formatPrice(d.price(), "Бесплатно / договорная"));
        System.out.println("Описание: " + d.description());
        printAuthorSummary("Владелец", accounts.getAccountView(viewerId, good.sellerId()));
    }

    private void searchEvents() {
        String query = read("Поиск по словам (Enter — без фильтра): ");
        String category = read("Категория (Enter — любая): ");
        BigDecimal maxPrice = readOptionalDecimal("Максимальная стоимость (Enter — любая): ");
        OffsetDateTime from = readOptionalDateTime("Не раньше (ГГГГ-ММ-ДД ЧЧ:ММ, Enter — без фильтра): ");
        OffsetDateTime to = readOptionalDateTime("Не позже (ГГГГ-ММ-ДД ЧЧ:ММ, Enter — без фильтра): ");
        printEventList(listings.searchEvents(new EventFilter(query, category, maxPrice, from, to)));
    }

    private void createEvent(UUID userId) {
        String title = read("Название события: ");
        String description = read("Описание: ");
        String category = read("Категория: ");
        String location = read("Место проведения: ");
        OffsetDateTime startsAt = readDateTime("Начало (ГГГГ-ММ-ДД ЧЧ:ММ): ");
        OffsetDateTime endsAt = readOptionalDateTime("Окончание (ГГГГ-ММ-ДД ЧЧ:ММ, Enter — не указывать): ");
        BigDecimal price = readOptionalDecimal("Стоимость участия (Enter — бесплатно): ");
        EventListing created = listings.createEventDraft(
                userId, new EventListing.Details(title, description, category, location, startsAt, endsAt, price));
        System.out.println("Черновик события создан. ID: " + created.id());
        if (readYesNo("Опубликовать сразу? (да/нет): ")) {
            listings.publishEvent(userId, created.id());
            System.out.println("Событие опубликовано в каталоге.");
        }
    }

    private void editEvent(UUID userId) {
        UUID id = readId("ID события: ");
        var d = listings.getEvent(userId, id).details();
        listings.updateEvent(userId, id, new EventListing.Details(
                readOrKeep("Название", d.title()),
                readOrKeep("Описание", d.description()),
                readOrKeep("Категория", d.category()),
                readOrKeep("Место проведения", d.location()),
                readDateTimeOrKeep("Начало", d.startsAt()),
                readOptionalDateTimeOrKeep("Окончание", d.endsAt()),
                readDecimalOrKeep("Стоимость", d.price())));
        System.out.println("Событие обновлено.");
    }

    private void showEventCard(UUID viewerId, UUID eventId) {
        EventListing event = listings.getEvent(viewerId, eventId);
        var d = event.details();
        System.out.println("Событие: " + d.title() + " [" + formatListingStatus(event.status()) + "]");
        System.out.println("ID: " + event.id());
        System.out.println("Категория: " + d.category() + " | Место: " + d.location());
        System.out.println("Начало: " + formatDateTime(d.startsAt())
                + (d.endsAt() == null ? "" : " | Окончание: " + formatDateTime(d.endsAt())));
        System.out.println("Участие: " + formatPrice(d.price(), "Бесплатно"));
        System.out.println("Описание: " + d.description());
        printAuthorSummary("Организатор", accounts.getAccountView(viewerId, event.organizerId()));
    }

    private void searchTasks() {
        String query = read("Поиск по словам (Enter — без фильтра): ");
        String category = read("Категория (Enter — любая): ");
        TaskListing.RewardKind rewardKind = readOptionalRewardKind();
        printTaskList(listings.searchTasks(new TaskFilter(query, category, rewardKind)));
    }

    private void createTask(UUID userId) {
        System.out.println("Подсказка: порог рейтинга (1.00–5.00) ограничивает отклики исполнителей с рейтингом ниже порога.");
        String title = read("Название задания: ");
        String description = read("Описание: ");
        String category = read("Категория: ");
        OffsetDateTime deadlineAt = readDateTime("Срок выполнения (ГГГГ-ММ-ДД ЧЧ:ММ): ");
        String room = read("Комната / корпус (Enter — не указывать): ");
        List<String> skills = parseCommaList(read("Требуемые навыки через запятую (Enter — любые): "));
        BigDecimal minRating = readOptionalDecimal("Минимальный рейтинг 1.00–5.00 (Enter — без порога): ");
        TaskListing.RewardKind rewardKind = readRewardKind();
        BigDecimal price = rewardKind == TaskListing.RewardKind.PAID
                ? readOptionalDecimal("Оплата в рублях (Enter — договорная): ") : null;
        String barter = rewardKind == TaskListing.RewardKind.BARTER
                ? read("Условия бартера (Enter — обсуждается): ") : null;
        TaskListing created = listings.createTask(userId, new TaskListing.Details(
                title, description, category, deadlineAt, room, skills, minRating, rewardKind, price, barter));
        System.out.println("Задание опубликовано. ID: " + created.id());
    }

    private void editTask(UUID userId) {
        UUID id = readId("ID задания: ");
        var d = listings.getTask(userId, id).details();
        String title = readOrKeep("Название", d.title());
        String description = readOrKeep("Описание", d.description());
        String category = readOrKeep("Категория", d.category());
        OffsetDateTime deadlineAt = readDateTimeOrKeep("Срок выполнения", d.deadlineAt());
        String room = readOptionalStringOrKeep("Комната / корпус", d.room());
        List<String> skills = parseCommaList(
                readOrKeep("Навыки через запятую", String.join(", ", d.requiredSkills())));
        BigDecimal minRating = readDecimalOrKeep("Минимальный рейтинг", d.minRating());
        TaskListing.RewardKind rewardKind = readRewardKindOrKeep(d.rewardKind());
        BigDecimal price = rewardKind == TaskListing.RewardKind.PAID
                ? readDecimalOrKeep("Оплата в рублях", d.price()) : null;
        String barter = rewardKind == TaskListing.RewardKind.BARTER
                ? readOptionalStringOrKeep("Условия бартера", d.barterDescription()) : null;
        listings.updateTask(userId, id, new TaskListing.Details(
                title, description, category, deadlineAt, room, skills, minRating, rewardKind, price, barter));
        System.out.println("Условия задания обновлены.");
    }

    private void showTaskCard(UUID viewerId, UUID taskId) {
        TaskListing task = listings.getTask(viewerId, taskId);
        var d = task.details();
        System.out.println("Задание: " + d.title() + " [" + formatTaskStatus(task.status()) + "]");
        System.out.println("ID: " + task.id());
        System.out.println("Категория: " + d.category() + " | Срок: " + formatDateTime(d.deadlineAt()));
        System.out.println("Вознаграждение: " + formatReward(d));
        if (d.room() != null) {
            System.out.println("Локация: " + d.room());
        }
        if (!d.requiredSkills().isEmpty()) {
            System.out.println("Навыки: " + String.join(", ", d.requiredSkills()));
        }
        System.out.println("Порог рейтинга: " + (d.minRating() == null ? "Нет" : d.minRating()));
        System.out.println("Описание: " + d.description());
        printAuthorSummary("Заказчик", accounts.getAccountView(viewerId, task.customerId()));
    }

    private static void printAuthorSummary(String label, PublicAccountView view) {
        String name = view.profile().fullName().isEmpty()
                ? view.profile().userId().toString()
                : view.profile().fullName();
        System.out.println(label + ": " + name
                + " | Рейтинг: " + view.compositeRatingDisplay()
                + " | Токены доверия: " + view.profile().trustTokens());
        view.visibleContactInfo().ifPresent(contact ->
                System.out.printf("Контакты: Telegram %s, телефон %s%n",
                        contact.telegramHandle(), contact.phoneNumber()));
    }

    private static void printGoodList(List<GoodListing> items) {
        if (items.isEmpty()) {
            System.out.println("Ничего не найдено.");
            return;
        }
        for (GoodListing good : items) {
            var d = good.details();
            System.out.printf("  %s | [%s] %s | %s (%s) | %s%n",
                    good.id(), formatListingStatus(good.status()), d.title(),
                    d.category(), d.condition(), formatPrice(d.price(), "Бесплатно / договорная"));
        }
    }

    private static void printEventList(List<EventListing> items) {
        if (items.isEmpty()) {
            System.out.println("События не найдены.");
            return;
        }
        for (EventListing event : items) {
            var d = event.details();
            System.out.printf("  %s | [%s] %s | %s | %s | %s%n",
                    event.id(), formatListingStatus(event.status()), d.title(),
                    d.category(), formatDateTime(d.startsAt()), formatPrice(d.price(), "Бесплатно"));
        }
    }

    private static void printTaskList(List<TaskListing> items) {
        if (items.isEmpty()) {
            System.out.println("Задания не найдены.");
            return;
        }
        for (TaskListing task : items) {
            var d = task.details();
            System.out.printf("  %s | [%s] %s | %s | до %s | %s%n",
                    task.id(), formatTaskStatus(task.status()), d.title(),
                    d.category(), formatDateTime(d.deadlineAt()), formatReward(d));
        }
    }

    private static String formatListingStatus(ListingStatus status) {
        return switch (status) {
            case DRAFT -> "Черновик";
            case PUBLISHED -> "Опубликовано";
            case ARCHIVED -> "В архиве";
        };
    }

    private static String formatTaskStatus(TaskListing.Status status) {
        return switch (status) {
            case OPEN -> "Открыто";
            case REOPENED -> "Открыто снова";
            case IN_PROGRESS -> "В работе";
            case IN_REVIEW -> "На проверке";
            case REWORK -> "На доработке";
            case DISPUTED -> "Спор";
            case COMPLETED -> "Завершено";
            case CANCELLED -> "Отменено";
        };
    }

    private static String formatReward(TaskListing.Details details) {
        return switch (details.rewardKind()) {
            case PAID -> "Оплата: " + formatPrice(details.price(), "Договорная");
            case BARTER -> details.barterDescription() == null
                    ? "Бартер"
                    : "Бартер: " + details.barterDescription();
            case FREE -> "Бесплатно";
        };
    }

    private static String formatPrice(BigDecimal price, String emptyLabel) {
        if (price == null) {
            return emptyLabel;
        }
        return price.compareTo(BigDecimal.ZERO) == 0 ? "Бесплатно" : price.toPlainString() + " ₽";
    }

    private static String formatDateTime(OffsetDateTime dateTime) {
        return dateTime.atZoneSameInstant(ZoneId.systemDefault()).format(DATE_TIME_FORMAT);
    }

    private static List<String> parseCommaList(String line) {
        if (line.isBlank()) {
            return List.of();
        }
        return Arrays.stream(line.split(","))
                .map(String::strip)
                .filter(item -> !item.isEmpty())
                .toList();
    }

    private TaskListing.RewardKind readRewardKind() {
        System.out.println("Тип вознаграждения — " + Arrays.toString(TaskListing.RewardKind.values()));
        return parseRewardKind(read("Вариант: "));
    }

    private TaskListing.RewardKind readOptionalRewardKind() {
        System.out.println("Тип вознаграждения — " + Arrays.toString(TaskListing.RewardKind.values()));
        String raw = read("Вариант (Enter — любой): ");
        return raw.isEmpty() ? null : parseRewardKind(raw);
    }

    private TaskListing.RewardKind readRewardKindOrKeep(TaskListing.RewardKind current) {
        System.out.println("Тип вознаграждения — " + Arrays.toString(TaskListing.RewardKind.values()));
        String raw = read("Вариант [" + current + "] (Enter — оставить): ");
        return raw.isEmpty() ? current : parseRewardKind(raw);
    }

    private static TaskListing.RewardKind parseRewardKind(String raw) {
        try {
            return TaskListing.RewardKind.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Выберите один из вариантов: PAID, BARTER, FREE.");
        }
    }

    private String readOrKeep(String label, String current) {
        String value = read(label + " [" + current + "] (Enter — оставить): ");
        return value.isEmpty() ? current : value;
    }

    private String readOptionalStringOrKeep(String label, String current) {
        String shown = current == null ? "не указано" : current;
        String value = read(label + " [" + shown + "] (Enter — оставить, '-' — очистить): ");
        if (value.isEmpty()) {
            return current;
        }
        return "-".equals(value) ? null : value;
    }

    private BigDecimal readOptionalDecimal(String prompt) {
        String raw = read(prompt);
        return raw.isEmpty() ? null : parseDecimal(raw);
    }

    private BigDecimal readDecimalOrKeep(String label, BigDecimal current) {
        String shown = current == null ? "не указано" : current.toPlainString();
        String raw = read(label + " [" + shown + "] (Enter — оставить, '-' — очистить): ");
        if (raw.isEmpty()) {
            return current;
        }
        return "-".equals(raw) ? null : parseDecimal(raw);
    }

    private static BigDecimal parseDecimal(String raw) {
        try {
            return new BigDecimal(raw.replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Введите корректное число.");
        }
    }

    private OffsetDateTime readDateTime(String prompt) {
        return parseDateTime(read(prompt));
    }

    private OffsetDateTime readOptionalDateTime(String prompt) {
        String raw = read(prompt);
        return raw.isEmpty() ? null : parseDateTime(raw);
    }

    private OffsetDateTime readDateTimeOrKeep(String label, OffsetDateTime current) {
        String raw = read(label + " [" + formatDateTime(current) + "] (Enter — оставить): ");
        return raw.isEmpty() ? current : parseDateTime(raw);
    }

    private OffsetDateTime readOptionalDateTimeOrKeep(String label, OffsetDateTime current) {
        String shown = current == null ? "не указано" : formatDateTime(current);
        String raw = read(label + " [" + shown + "] (Enter — оставить, '-' — очистить): ");
        if (raw.isEmpty()) {
            return current;
        }
        return "-".equals(raw) ? null : parseDateTime(raw);
    }

    private static OffsetDateTime parseDateTime(String raw) {
        try {
            return LocalDateTime.parse(raw, DATE_TIME_FORMAT)
                    .atZone(ZoneId.systemDefault())
                    .toOffsetDateTime();
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Используйте формат даты и времени ГГГГ-ММ-ДД ЧЧ:ММ.");
        }
    }

    private UUID readId(String prompt) {
        try {
            return UUID.fromString(read(prompt));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Некорректный UUID.");
        }
    }

    private boolean readYesNo(String prompt) {
        return switch (read(prompt).toLowerCase(Locale.ROOT)) {
            case "да" -> true;
            case "нет" -> false;
            default -> throw new IllegalArgumentException("Введите да или нет.");
        };
    }

    private String read(String prompt) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            throw new InputCancelled();
        }
        String line = scanner.nextLine().strip();
        if (line.equalsIgnoreCase("esc")) {
            throw new InputCancelled();
        }
        return line;
    }

    private static final class InputCancelled extends RuntimeException {
    }
}