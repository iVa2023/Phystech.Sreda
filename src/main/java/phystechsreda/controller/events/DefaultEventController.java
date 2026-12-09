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
import phystechsreda.model.account.Review;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.events.EventRegistrations;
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
    private static final String MOVE = "Перенести событие";
    private static final String CANCEL_EVENT = "Отменить событие";
    private static final String RENT = "Взять вещь в аренду для события";
    private static final String ARCHIVE = "Убрать в архив";
    private static final String REGISTER = "Записаться";
    private static final String WAIT = "Встать в лист ожидания";
    private static final String CANCEL = "Отменить запись";
    private static final String REVIEW = "Оставить отзыв";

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
            int choice = screen.menu("Назад", "Все события", "Найти событие", "Создать событие", "Мои события",
                    "Мои записи");
            if (choice == 0) return;
            try {
                if (choice == 1) showCatalog(user, new Search(), "Все события");
                if (choice == 2) search(user);
                if (choice == 3) create(user);
                if (choice == 4) showMine(user);
                if (choice == 5) showRegistrations(user);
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
        EventRegistrations registrations = eventService.findRegistrations(event.id());
        boolean organizer = event.organizerId().equals(user.id());
        boolean registered = registrations.users().contains(user.id());
        boolean finished = eventService.isFinished(event);
        String closedReason = eventService.registrationClosedReason(event);
        screen.open(title);
        printCard(event, registrations);
        if (event.cancelReason() != null) screen.row("Статус", statusTitle(event));
        if (registered) screen.row("Ваша запись", registrationTitle(registrations, user.id()));
        printReviews(event);
        screen.line("");
        if (!organizer && closedReason != null) {
            screen.line(closedReason);
            screen.line("");
        }
        List<String> actions = new ArrayList<>();
        if (eventService.canReview(user.id(), event)) actions.add(REVIEW);
        if (registered && !finished) actions.add(CANCEL);
        if (!registered && !organizer && closedReason == null) {
            actions.add(registrations.full() ? WAIT : REGISTER);
        }
        if (!organizer || user.moderator()) actions.add(moderation.title(user));
        if (actions.isEmpty()) {
            screen.pause();
            return;
        }
        int choice = screen.menu("Назад", actions.toArray(new String[0]));
        if (choice == 0) return;
        String action = actions.get(choice - 1);
        if (action.equals(REGISTER) || action.equals(WAIT)) register(user, event);
        if (action.equals(CANCEL)) {
            eventService.cancelRegistration(user.id(), event.id());
            screen.notice("Запись отменена.");
        }
        if (action.equals(REVIEW)) leaveReview(user, event);
        if (action.equals(moderation.title(user))) {
            moderation.perform(user, ListingKind.EVENT, event.id(), title);
        }
    }

    private void register(User user, EventListing event) {
        EventRegistrations registrations = eventService.register(user.id(), event.id());
        int place = registrations.waitingPlace(user.id());
        if (place == 0) {
            screen.notice("Вы записаны на событие.");
        } else {
            screen.notice("Мест нет. Вы в листе ожидания, место " + place + ".");
        }
    }

    private void leaveReview(User user, EventListing event) {
        screen.open(TITLE + " / Отзыв");
        screen.line("Как прошло событие «" + event.details().title() + "»? Оцените организатора от 1 до 5.");
        screen.line("");
        int stars = screen.menu("Назад", "Очень плохо", "Плохо", "Нормально", "Хорошо", "Отлично");
        if (stars == 0) return;
        screen.open(TITLE + " / Отзыв");
        screen.line("Напишите пару слов о том, как всё прошло.");
        String comment = screen.ask("без комментария", line -> line);
        if (comment == null) return;
        eventService.leaveReview(user.id(), event.id(), stars, comment);
        screen.notice("Спасибо, отзыв сохранён.");
    }

    private void showRegistrations(User user) {
        while (true) {
            List<EventListing> events = eventService.findMyRegistrations(user.id());
            screen.open(TITLE + " / Мои записи");
            if (events.isEmpty()) {
                screen.line("Вы пока никуда не записались.");
                screen.pause();
                return;
            }
            String[] titles = new String[events.size()];
            for (int i = 0; i < titles.length; i++) {
                EventListing event = events.get(i);
                titles[i] = event.details().title() + " — " + when(event.details()) + " — "
                        + myRegistrationTitle(user, event);
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            showEvent(user, events.get(choice - 1));
        }
    }

    private void showParticipants(EventListing event) {
        EventRegistrations registrations = eventService.findRegistrations(event.id());
        screen.open(TITLE + " / " + event.details().title() + " / Участники");
        screen.row("Места", placesTitle(registrations));
        screen.line("");
        if (registrations.users().isEmpty()) {
            screen.line("Пока никто не записался.");
        }
        printPeople("Участники:", registrations.participants());
        printPeople("Лист ожидания:", registrations.waitingList());
        screen.pause();
    }

    private void printPeople(String title, List<UUID> people) {
        if (people.isEmpty()) return;
        screen.line(title);
        for (int i = 0; i < people.size(); i++) {
            screen.line(String.format("%3d  %s", i + 1, personTitle(people.get(i))));
        }
        screen.line("");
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
                String status = event.hiddenReason() == null ? statusTitle(event) : "скрыто модератором";
                titles[i] = event.details().title() + " — " + status + " — " + when(event.details());
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            manage(user, events.get(choice - 1));
        }
    }

    private void manage(User user, EventListing event) {
        EventRegistrations registrations = eventService.findRegistrations(event.id());
        String participants = "Участники (" + registrations.participants().size() + ")";
        boolean upcoming = event.status() == ListingStatus.PUBLISHED && !eventService.isFinished(event);
        screen.open(TITLE + " / " + event.details().title());
        printCard(event, registrations);
        screen.row("Статус", statusTitle(event));
        if (event.hiddenReason() != null) screen.row("Скрыто модератором", event.hiddenReason());
        printReviews(event);
        screen.line("");
        List<String> actions = new ArrayList<>();
        if (event.status() != ListingStatus.ARCHIVED) {
            actions.add(EDIT);
            if (event.status() == ListingStatus.DRAFT) actions.add(PUBLISH);
            if (upcoming) {
                actions.add(MOVE);
                actions.add(CANCEL_EVENT);
            }
            actions.add(RENT);
            actions.add(ARCHIVE);
        }
        if (event.status() != ListingStatus.DRAFT) actions.add(participants);
        int choice = screen.menu("Назад", actions.toArray(new String[0]));
        if (choice == 0) return;
        String action = actions.get(choice - 1);
        if (action.equals(participants)) {
            showParticipants(event);
        }
        if (action.equals(EDIT)) {
            review(user, new EventDraft(event));
        }
        if (action.equals(PUBLISH)) {
            eventService.publishEvent(user.id(), event.id());
            screen.notice("Событие опубликовано.");
        }
        if (action.equals(MOVE)) reschedule(user, event);
        if (action.equals(CANCEL_EVENT)) cancelEvent(user, event);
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

    private void reschedule(User user, EventListing event) {
        EventDraft draft = new EventDraft(event);
        LocalDateTime oldStart = draft.start;
        String oldLocation = draft.location;
        while (true) {
            screen.open(FORM + "перенос");
            screen.line("Чтобы изменить строку, введите её номер. Все записавшиеся получат уведомление.");
            screen.line("");
            screen.row("1  Начало", Dates.show(draft.start));
            screen.row("2  Место", draft.location);
            screen.line("");
            screen.line("  3  Сохранить");
            screen.line("  0  Выйти без сохранения");
            int choice = screen.choose(3);
            if (choice == 0) {
                screen.notice("Событие не перенесено.");
                return;
            }
            if (choice == 1) askStart(draft, "перенос");
            if (choice == 2) askPlace(draft, "перенос");
            if (choice == 3) {
                if (draft.start.equals(oldStart) && draft.location.equals(oldLocation)) {
                    screen.notice("Время и место не изменились.");
                    return;
                }
                eventService.updateEvent(user.id(), draft.id, draft.details());
                screen.notice("Событие перенесено. Все записавшиеся получили уведомление.");
                return;
            }
        }
    }

    private void cancelEvent(User user, EventListing event) {
        screen.open(TITLE + " / " + event.details().title() + " / Отмена");
        screen.line("Событие пропадёт из каталога, запись закроется.");
        screen.line("Все записавшиеся получат уведомление с причиной.");
        screen.line("");
        screen.line("Почему событие отменяется?");
        String reason = screen.ask(null, line -> text(line, 500, "Укажите причину отмены."));
        if (reason == null) return;
        eventService.cancelEvent(user.id(), event.id(), reason);
        screen.notice("Событие отменено. Все записавшиеся получили уведомление.");
    }

    private void create(User user) {
        eventService.checkCanCreate(user.id());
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
            screen.row("8  Места", draft.capacity == null ? "без ограничений" : String.valueOf(draft.capacity));
            screen.line("");
            screen.line("  9  " + (published ? "Сохранить изменения" : "Опубликовать"));
            if (!published) screen.line(" 10  Сохранить как черновик");
            screen.line("  0  Выйти без сохранения");
            int choice = screen.choose(10);
            try {
                if (choice == 1) askTitle(draft, "изменение");
                if (choice == 2) askDescription(draft, "изменение");
                if (choice == 3) askCategory(draft, "изменение");
                if (choice == 4) askPlace(draft, "изменение");
                if (choice == 5) askStart(draft, "изменение");
                if (choice == 6) askDuration(draft, "изменение");
                if (choice == 7) askPrice(draft, "изменение");
                if (choice == 8) askCapacity(draft);
                if (choice == 10 && !published) {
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

    private void askCapacity(EventDraft draft) {
        screen.open(FORM + "изменение");
        screen.line("Сколько мест?");
        screen.line("Когда места закончатся, следующие люди встанут в лист ожидания.");
        Integer capacity = screen.ask("без ограничений", this::toCapacity);
        if (capacity == null) return;
        draft.capacity = capacity == 0 ? null : capacity;
    }

    private void printCard(EventListing event, EventRegistrations registrations) {
        EventListing.Details details = event.details();
        screen.row("Когда", when(details));
        screen.row("Где", details.location());
        screen.row("Категория", details.category());
        screen.row("Участие", priceTitle(details.price()));
        screen.row("Места", placesTitle(registrations));
        screen.row("Описание", details.description());
        screen.row("Организатор", organizerName(event.organizerId()) + ", "
                + ratingTitle(eventService.organizerRating(event.organizerId())));
    }

    private void printReviews(EventListing event) {
        if (event.cancelReason() != null || !eventService.isFinished(event)) return;
        List<Review> reviews = eventService.findEventReviews(event.id());
        screen.line("");
        if (reviews.isEmpty()) {
            screen.line("Отзывов пока нет.");
            return;
        }
        screen.line("Отзывы участников:");
        for (Review review : reviews) {
            String comment = review.comment().isEmpty() ? "без комментария" : review.comment();
            screen.line("  " + review.rating() + " из 5 — " + comment);
        }
    }

    private String ratingTitle(BigDecimal rating) {
        if (rating == null) return "нет оценок";
        return "рейтинг организатора " + rating;
    }

    private String placesTitle(EventRegistrations registrations) {
        int taken = registrations.participants().size();
        if (registrations.capacity() == null) return "без ограничений, записались: " + taken;
        String places = "занято " + taken + " из " + registrations.capacity();
        if (!registrations.full()) return places + ", свободно " + (registrations.capacity() - taken);
        return places + ", в листе ожидания " + registrations.waitingList().size();
    }

    private String myRegistrationTitle(User user, EventListing event) {
        if (event.cancelReason() != null) return "отменено";
        if (eventService.canReview(user.id(), event)) return "прошло, можно оставить отзыв";
        if (eventService.isFinished(event)) return "прошло";
        return registrationTitle(eventService.findRegistrations(event.id()), user.id());
    }

    private String registrationTitle(EventRegistrations registrations, UUID userId) {
        int place = registrations.waitingPlace(userId);
        if (place == 0) return "участник";
        return "в листе ожидания, место " + place;
    }

    private String organizerName(UUID organizerId) {
        Optional<StoredUser> organizer = users.findById(organizerId);
        if (organizer.isEmpty()) return "неизвестен";
        return organizer.get().user().name();
    }

    private String personTitle(UUID userId) {
        Optional<StoredUser> person = users.findById(userId);
        if (person.isEmpty()) return "неизвестен";
        return person.get().user().name() + ", " + person.get().user().phone();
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

    private String statusTitle(EventListing event) {
        if (event.cancelReason() != null) return "отменено: " + event.cancelReason();
        return switch (event.status()) {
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

    private Integer toCapacity(String line) {
        if (line.isEmpty()) return 0;
        int capacity = toInt(line);
        if (capacity < 1) throw new IllegalArgumentException("Нужно целое число больше нуля. Например: 20");
        return capacity;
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
        Integer capacity;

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
            capacity = details.capacity();
        }

        EventListing.Details details() {
            OffsetDateTime startsAt = start.atZone(ZoneId.systemDefault()).toOffsetDateTime();
            OffsetDateTime endsAt = hours == 0 ? null : startsAt.plusHours(hours);
            return new EventListing.Details(title, description, category, location, startsAt, endsAt, price,
                    capacity);
        }
    }
}
