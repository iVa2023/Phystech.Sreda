package phystechsreda.controller.events;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import phystechsreda.controller.common.Dates;
import phystechsreda.controller.common.Screen;
import phystechsreda.controller.common.Section;
import phystechsreda.controller.goods.GoodsController;
import phystechsreda.controller.moderation.ModerationActions;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.repository.auth.UserRepository;
import phystechsreda.service.events.EventService;
import phystechsreda.service.moderation.ModerationService;

public class DefaultEventController implements Section {
    private static final String TITLE = "События";
    private static final String FORM = "События / Событие — ";
    private static final String SEARCH = "События / Поиск — ";
    private static final String[] CATEGORIES = {
            "Досуг и отдых", "Спорт", "Учёба и лекции", "Игры и кино", "Праздник", "Другое"};

    private static final String EDIT = "Изменить";
    private static final String PUBLISH = "Опубликовать";
    private static final String RENT = "Взять вещь в аренду для события";
    private static final String ARCHIVE = "Убрать в архив";

    private final EventService eventService;
    private final UserRepository users;
    private final GoodsController goods;
    private final ModerationActions moderation;
    private final Screen screen;

    public DefaultEventController(EventService eventService, UserRepository users, GoodsController goods,
                                  ModerationService moderation, Screen screen) {
        if (eventService == null) throw new NullPointerException("Принят null в качестве сервиса событий!");
        if (users == null) throw new NullPointerException("Принят null в качестве хранилища пользователей!");
        if (screen == null) throw new NullPointerException("Принят null в качестве экрана!");
        this.eventService = eventService;
        this.users = users;
        this.goods = goods;
        this.moderation = new ModerationActions(moderation, screen);
        this.screen = screen;
    }

    @Override
    public void open(User user) {
        while (true) {
            screen.open(TITLE);
            int choice = screen.menu("Назад", "Все события", "Найти событие", "Создать событие", "Мои события");
            if (choice == 0) return;
            try {
                if (choice == 1) showCatalog(user, new Search(), "Все события");
                if (choice == 2) search(user);
                if (choice == 3) create(user);
                if (choice == 4) showMine(user);
            } catch (IllegalArgumentException | IllegalStateException e) {
                screen.notice(e.getMessage());
            }
        }
    }

    private void showCatalog(User user, Search search, String title) {
        while (true) {
            List<EventListing> events = eventService.findUpcomingEvents(search.word, search.category, search.onlyFree);
            screen.open(TITLE + " / " + title);
            if (events.isEmpty()) {
                screen.line("Ничего не найдено.");
                screen.pause();
                return;
            }
            String[] titles = new String[events.size()];
            for (int i = 0; i < titles.length; i++) {
                EventListing.Details details = events.get(i).details();
                titles[i] = details.title() + " — " + when(details) + " — " + details.location();
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            showEvent(user, events.get(choice - 1));
        }
    }

    private void showEvent(User user, EventListing event) {
        String title = TITLE + " / " + event.details().title();
        screen.open(title);
        printCard(event);
        screen.line("");
        if (event.organizerId().equals(user.id()) && !user.moderator()) {
            screen.pause();
            return;
        }
        if (screen.menu("Назад", moderation.title(user)) == 1) {
            moderation.perform(user, ListingKind.EVENT, event.id(), title);
        }
    }

    private void search(User user) {
        Search search = new Search();
        int step = 1;
        while (step >= 1 && step <= 3) {
            boolean answered = switch (step) {
                case 1 -> askWord(search);
                case 2 -> askSearchCategory(search);
                default -> askSearchPrice(search);
            };
            step = answered ? step + 1 : step - 1;
        }
        if (step > 3) showCatalog(user, search, "Поиск");
    }

    private boolean askWord(Search search) {
        screen.open(SEARCH + "шаг 1 из 3");
        screen.line("Какое слово искать в названии и описании?");
        screen.line("Например: кино");
        String word = screen.ask("искать любые события", line -> line);
        if (word == null) return false;
        search.word = word.isEmpty() ? null : word;
        return true;
    }

    private boolean askSearchCategory(Search search) {
        screen.open(SEARCH + "шаг 2 из 3");
        screen.line("Какая категория нужна?");
        screen.line("");
        String[] titles = new String[CATEGORIES.length + 1];
        titles[0] = "Любая категория";
        for (int i = 0; i < CATEGORIES.length; i++) {
            titles[i + 1] = CATEGORIES[i];
        }
        int choice = screen.menu("Назад", titles);
        if (choice == 0) return false;
        search.category = choice == 1 ? null : titles[choice - 1];
        return true;
    }

    private boolean askSearchPrice(Search search) {
        screen.open(SEARCH + "шаг 3 из 3");
        screen.line("Показывать платные события?");
        screen.line("");
        int choice = screen.menu("Назад", "Да, все события", "Нет, только бесплатные");
        if (choice == 0) return false;
        search.onlyFree = choice == 2;
        return true;
    }

    private void showMine(User user) {
        while (true) {
            List<EventListing> events = eventService.findMyEvents(user.id());
            screen.open(TITLE + " / Мои события");
            if (events.isEmpty()) {
                screen.line("У вас пока нет событий.");
                screen.pause();
                return;
            }
            String[] titles = new String[events.size()];
            for (int i = 0; i < titles.length; i++) {
                EventListing event = events.get(i);
                String status = event.hiddenReason() == null ? statusTitle(event.status()) : "скрыто модератором";
                titles[i] = event.details().title() + " — " + status + " — " + when(event.details());
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            manage(user, events.get(choice - 1));
        }
    }

    private void manage(User user, EventListing event) {
        screen.open(TITLE + " / " + event.details().title());
        printCard(event);
        screen.row("Статус", statusTitle(event.status()));
        if (event.hiddenReason() != null) screen.row("Скрыто модератором", event.hiddenReason());
        screen.line("");
        List<String> actions = new ArrayList<>();
        if (event.status() != ListingStatus.ARCHIVED) {
            actions.add(EDIT);
            if (event.status() == ListingStatus.DRAFT) actions.add(PUBLISH);
            actions.add(RENT);
            actions.add(ARCHIVE);
        }
        int choice = screen.menu("Назад", actions.toArray(new String[0]));
        if (choice == 0) return;
        String action = actions.get(choice - 1);
        if (action.equals(EDIT)) {
            review(user, new EventDraft(event));
        }
        if (action.equals(PUBLISH)) {
            eventService.publishEvent(user.id(), event.id());
            screen.notice("Событие опубликовано.");
        }
        if (action.equals(ARCHIVE)) {
            eventService.archiveEvent(user.id(), event.id());
            screen.notice("Событие убрано в архив.");
        }
        if (action.equals(RENT)) {
            if (goods == null) {
                screen.notice("Аренда вещей недоступна: нужна запущенная и обновлённая база данных.");
            } else {
                goods.rentForEvent(user, event.id());
            }
        }
    }

    private void create(User user) {
        EventDraft draft = new EventDraft();
        int step = 1;
        while (step >= 1 && step <= 7) {
            boolean answered = switch (step) {
                case 1 -> askTitle(draft, "шаг 1 из 7");
                case 2 -> askDescription(draft, "шаг 2 из 7");
                case 3 -> askCategory(draft, "шаг 3 из 7");
                case 4 -> askPlace(draft, "шаг 4 из 7");
                case 5 -> askStart(draft, "шаг 5 из 7");
                case 6 -> askDuration(draft, "шаг 6 из 7");
                default -> askPrice(draft, "шаг 7 из 7");
            };
            step = answered ? step + 1 : step - 1;
        }
        if (step < 1) {
            screen.notice("Событие не создано.");
            return;
        }
        review(user, draft);
    }

    private void review(User user, EventDraft draft) {
        while (true) {
            boolean published = draft.status == ListingStatus.PUBLISHED;
            screen.open(FORM + "проверка");
            screen.line("Проверьте событие. Чтобы изменить строку, введите её номер.");
            screen.line("");
            screen.row("1  Название", draft.title);
            screen.row("2  Описание", draft.description);
            screen.row("3  Категория", draft.category);
            screen.row("4  Место", draft.location);
            screen.row("5  Начало", Dates.show(draft.start));
            screen.row("6  Длительность", draft.hours == 0 ? "не указана" : draft.hours + " ч.");
            screen.row("7  Участие", priceTitle(draft.price));
            screen.line("");
            if (!published) screen.line("  8  Сохранить как черновик");
            screen.line("  9  " + (published ? "Сохранить изменения" : "Опубликовать"));
            screen.line("  0  Выйти без сохранения");
            int choice = screen.choose(9);
            try {
                if (choice == 1) askTitle(draft, "изменение");
                if (choice == 2) askDescription(draft, "изменение");
                if (choice == 3) askCategory(draft, "изменение");
                if (choice == 4) askPlace(draft, "изменение");
                if (choice == 5) askStart(draft, "изменение");
                if (choice == 6) askDuration(draft, "изменение");
                if (choice == 7) askPrice(draft, "изменение");
                if (choice == 8 && !published) {
                    save(user, draft, false);
                    screen.notice("Черновик сохранён. Он лежит в пункте «Мои события».");
                    return;
                }
                if (choice == 9) {
                    save(user, draft, !published);
                    screen.notice(published ? "Изменения сохранены." : "Событие опубликовано.");
                    return;
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                screen.notice(e.getMessage());
            }
            if (choice == 0) {
                screen.notice("Изменения не сохранены.");
                return;
            }
        }
    }

    private void save(User user, EventDraft draft, boolean publish) {
        if (draft.id == null) {
            draft.id = eventService.createEventDraft(user.id(), draft.details()).id();
            draft.status = ListingStatus.DRAFT;
        } else {
            eventService.updateEvent(user.id(), draft.id, draft.details());
        }
        if (publish) {
            eventService.publishEvent(user.id(), draft.id);
        }
    }

    private boolean askTitle(EventDraft draft, String step) {
        screen.open(FORM + step);
        screen.line("Как называется событие?");
        screen.line("Например: Вечер настольных игр");
        String title = screen.ask(null, line -> text(line, 200, "Название не может быть пустым."));
        if (title == null) return false;
        draft.title = title;
        return true;
    }

    private boolean askDescription(EventDraft draft, String step) {
        screen.open(FORM + step);
        screen.line("Расскажите о событии.");
        screen.line("Что будет, кого ждёте, что взять с собой.");
        String description = screen.ask(null, line -> text(line, 2000, "Опишите событие хотя бы парой слов."));
        if (description == null) return false;
        draft.description = description;
        return true;
    }

    private boolean askCategory(EventDraft draft, String step) {
        screen.open(FORM + step);
        screen.line("К какой категории относится событие?");
        screen.line("");
        int choice = screen.menu("Назад", CATEGORIES);
        if (choice == 0) return false;
        draft.category = CATEGORIES[choice - 1];
        return true;
    }

    private boolean askPlace(EventDraft draft, String step) {
        screen.open(FORM + step);
        screen.line("Где пройдёт событие?");
        screen.line("Например: клуб общежития 6");
        String location = screen.ask(null, line -> text(line, 250, "Укажите место."));
        if (location == null) return false;
        draft.location = location;
        return true;
    }

    private boolean askStart(EventDraft draft, String step) {
        screen.open(FORM + step);
        screen.line("Когда начнётся событие?");
        screen.line("Введите дату и время. Например: 25.11 19:00");
        LocalDateTime start = screen.ask(null, this::toStart);
        if (start == null) return false;
        draft.start = start;
        return true;
    }

    private boolean askDuration(EventDraft draft, String step) {
        screen.open(FORM + step);
        screen.line("Сколько часов продлится событие?");
        screen.line("Например: 2");
        Integer hours = screen.ask("не указывать", this::toHours);
        if (hours == null) return false;
        draft.hours = hours;
        return true;
    }

    private boolean askPrice(EventDraft draft, String step) {
        while (true) {
            screen.open(FORM + step);
            screen.line("Участие платное?");
            screen.line("");
            int choice = screen.menu("Назад", "Нет, бесплатно", "Да, платно");
            if (choice == 0) return false;
            if (choice == 1) {
                draft.price = null;
                return true;
            }
            screen.open(FORM + step);
            screen.line("Сколько стоит участие, в рублях?");
            screen.line("Например: 200");
            BigDecimal price = screen.ask(null, this::toAmount);
            if (price != null) {
                draft.price = price;
                return true;
            }
        }
    }

    private void printCard(EventListing event) {
        EventListing.Details details = event.details();
        screen.row("Когда", when(details));
        screen.row("Где", details.location());
        screen.row("Категория", details.category());
        screen.row("Участие", priceTitle(details.price()));
        screen.row("Описание", details.description());
        screen.row("Организатор", organizerName(event.organizerId()));
    }

    private String organizerName(UUID organizerId) {
        Optional<StoredUser> organizer = users.findById(organizerId);
        if (organizer.isEmpty()) return "неизвестен";
        return organizer.get().user().name();
    }

    private String when(EventListing.Details details) {
        LocalDateTime start = toLocal(details.startsAt());
        if (details.endsAt() == null) return Dates.show(start);
        LocalDateTime end = toLocal(details.endsAt());
        if (end.toLocalDate().equals(start.toLocalDate())) {
            return Dates.show(start) + "–" + Dates.showClock(end);
        }
        return Dates.show(start) + " — " + Dates.show(end);
    }

    private static LocalDateTime toLocal(OffsetDateTime dateTime) {
        return dateTime.atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    private String priceTitle(BigDecimal price) {
        if (price == null || price.signum() == 0) return "бесплатно";
        return price.stripTrailingZeros().toPlainString() + " руб.";
    }

    private String statusTitle(ListingStatus status) {
        return switch (status) {
            case DRAFT -> "черновик";
            case PUBLISHED -> "опубликовано";
            case ARCHIVED -> "в архиве";
        };
    }

    private String text(String line, int maxLength, String emptyMessage) {
        if (line.isEmpty()) throw new IllegalArgumentException(emptyMessage);
        if (line.length() > maxLength) throw new IllegalArgumentException("Слишком длинно: до " + maxLength + " символов.");
        return line;
    }

    private LocalDateTime toStart(String line) {
        LocalDateTime start = Dates.toDateTime(line);
        if (!start.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException(
                    "Это время уже прошло. Для следующего года допишите год: день.месяц.год часы:минуты");
        }
        return start;
    }

    private Integer toHours(String line) {
        if (line.isEmpty()) return 0;
        int hours = toInt(line);
        if (hours < 1 || hours > 72) throw new IllegalArgumentException("Введите число часов от 1 до 72.");
        return hours;
    }

    private BigDecimal toAmount(String line) {
        int rubles = toInt(line);
        if (rubles < 1) throw new IllegalArgumentException("Нужно целое число больше нуля. Например: 200");
        return BigDecimal.valueOf(rubles);
    }

    private int toInt(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static class Search {
        String word;
        String category;
        boolean onlyFree;
    }

    private static class EventDraft {
        UUID id;
        ListingStatus status;
        String title;
        String description;
        String category;
        String location;
        LocalDateTime start;
        int hours;
        BigDecimal price;

        EventDraft() {
        }

        EventDraft(EventListing event) {
            EventListing.Details details = event.details();
            id = event.id();
            status = event.status();
            title = details.title();
            description = details.description();
            category = details.category();
            location = details.location();
            start = toLocal(details.startsAt());
            if (details.endsAt() != null) {
                hours = (int) Math.max(1, Duration.between(details.startsAt(), details.endsAt()).toHours());
            }
            price = details.price();
        }

        EventListing.Details details() {
            OffsetDateTime startsAt = start.atZone(ZoneId.systemDefault()).toOffsetDateTime();
            OffsetDateTime endsAt = hours == 0 ? null : startsAt.plusHours(hours);
            return new EventListing.Details(title, description, category, location, startsAt, endsAt, price);
        }
    }
}
