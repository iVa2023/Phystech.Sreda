package phystechsreda.controller.goods;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

import phystechsreda.controller.common.Dates;
import phystechsreda.controller.common.Screen;
import phystechsreda.controller.common.Section;
import phystechsreda.controller.moderation.ModerationActions;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.UserRole;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Card;
import phystechsreda.model.goods.Marketplace.Complaint;
import phystechsreda.model.goods.Marketplace.Item;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Rating;
import phystechsreda.model.goods.Marketplace.Request;
import phystechsreda.model.goods.Marketplace.Stage;
import phystechsreda.model.goods.Marketplace.Terms;
import phystechsreda.model.goods.Marketplace.Wanted;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.repository.account.AccountRepository;
import phystechsreda.repository.goods.MarketplaceRepository;
import phystechsreda.service.goods.GoodsCatalog;
import phystechsreda.service.goods.GoodsCatalog.Deal;
import phystechsreda.service.goods.GoodsCatalog.Dispute;
import phystechsreda.service.goods.GoodsCatalog.WantedRow;
import phystechsreda.service.moderation.ModerationService;

public final class GoodsController implements Section {
    private static final String TITLE = "Барахолка";
    private static final String FORM = "Барахолка / Вещь — ";
    private static final String SEARCH = "Барахолка / Поиск — ";
    private static final String WANTED = "Барахолка / Ищу вещь — ";
    private static final String DISPUTES = "Модерация / Споры в барахолке";
    private static final String NONE = "—";
    private static final String[] CATEGORIES = {
            "Техника", "Мебель", "Книги и учёба", "Одежда", "Спорт", "Посуда и быт", "Другое"};
    private static final String[] CONDITIONS = {"Новая", "Хорошее состояние", "Есть следы использования"};
    private static final String[] STARS = {"Очень плохо", "Плохо", "Нормально", "Хорошо", "Отлично"};

    private static final String RENT = "Взять в аренду";
    private static final String BUY = "Купить";
    private static final String EDIT = "Изменить";
    private static final String HIDE = "Убрать из каталога";
    private static final String PUBLISH = "Вернуть в каталог";
    private static final String DELETE = "Удалить";
    private static final String ACCEPT = "Принять заявку";
    private static final String DECLINE = "Отклонить заявку";
    private static final String WITHDRAW = "Отозвать заявку";
    private static final String CANCEL = "Отменить сделку";
    private static final String HANDED = "Отметить: вещь передал";
    private static final String RECEIVED = "Отметить: вещь получил";
    private static final String DEPOSIT_TAKEN = "Отметить: залог получил";
    private static final String DEPOSIT_BACK = "Отметить: залог мне вернули";
    private static final String TAKEN_BACK = "Отметить: вещь принял обратно";
    private static final String RETURNED = "Отметить: вещь вернул";
    private static final String REVIEW = "Оставить отзыв";
    private static final String SWAP = "Предложить обмен";
    private static final String CLOSE_DATES = "Закрыть даты";
    private static final String OPEN_DATES = "Открыть закрытые даты";
    private static final String BROKEN = "Отметить: вещь сломана";
    private static final String REPAIRED = "Отметить: вещь починена";
    private static final String EXTEND = "Попросить продлить аренду";
    private static final String EXTEND_YES = "Согласиться на продление";
    private static final String EXTEND_NO = "Отказать в продлении";
    private static final String DISPUTE = "Открыть спор";
    private static final String RETURN_DEPOSIT = "Вернуть залог получателю и закрыть сделку";
    private static final String KEEP_DEPOSIT = "Оставить залог владельцу и закрыть сделку";
    private static final String CLOSE_DEAL = "Закрыть сделку";
    private static final String CLOSE_DISPUTE = "Закрыть спор, сделка продолжается";

    private final Screen screen;
    private final MarketplaceRepository repository;
    private final AccountRepository profiles;
    private final ModerationActions moderation;
    private final Clock clock = Clock.systemDefaultZone();

    public GoodsController(Screen screen, MarketplaceRepository repository, AccountRepository profiles,
                           ModerationService moderation) {
        if (screen == null) throw new NullPointerException("Принят null в качестве экрана!");
        if (repository == null) throw new NullPointerException("Принят null в качестве хранилища барахолки!");
        if (profiles == null) throw new NullPointerException("Принят null в качестве хранилища профилей!");
        this.screen = screen;
        this.repository = repository;
        this.profiles = profiles;
        this.moderation = new ModerationActions(moderation, screen);
    }

    @Override
    public void open(User user) {
        while (true) {
            screen.open(TITLE);
            int choice = screen.menu("Назад", "Все вещи", "Найти вещь", "Добавить вещь", "Мои вещи",
                    "Заявки и сделки", "Ищу вещь");
            if (choice == 0) return;
            try {
                if (choice == 1) showItems(user, "Все вещи", GoodsCatalog::catalog, "Ничего не найдено.");
                if (choice == 2) search(user);
                if (choice == 3) addItem(user);
                if (choice == 4) showMyItems(user);
                if (choice == 5) showDeals(user);
                if (choice == 6) showWanted(user);
            } catch (IllegalArgumentException | IllegalStateException e) {
                screen.notice(e.getMessage());
            }
        }
    }

    public String reputation(UUID viewer, UUID target) {
        return run(viewer, catalog -> catalog.reputation(target));
    }

    public void rentForEvent(User user, UUID eventId) {
        List<Item> items = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        change(user.id(), catalog -> {
            for (Item item : catalog.catalog()) {
                if (item.card.offer() == Offer.SALE) continue;
                items.add(item);
                titles.add(itemRow(catalog, item));
            }
        });
        screen.open(TITLE + " / Вещи для события");
        if (items.isEmpty()) {
            screen.line("Сейчас никто не сдаёт вещи в аренду.");
            screen.pause();
            return;
        }
        screen.line("Какую вещь хотите взять для события?");
        screen.line("");
        int choice = screen.menu("Назад", titles.toArray(new String[0]));
        if (choice == 0) return;
        rent(user, items.get(choice - 1).id, eventId);
    }

    private void showItems(User user, String title, Function<GoodsCatalog, List<Item>> source, String empty) {
        while (true) {
            List<Item> items = new ArrayList<>();
            List<String> titles = new ArrayList<>();
            change(user.id(), catalog -> {
                for (Item item : source.apply(catalog)) {
                    items.add(item);
                    titles.add(itemRow(catalog, item));
                }
            });
            screen.open(TITLE + " / " + title);
            if (items.isEmpty()) {
                screen.line(empty);
                screen.pause();
                return;
            }
            int choice = screen.menu("Назад", titles.toArray(new String[0]));
            if (choice == 0) return;
            showItem(user, items.get(choice - 1).id);
        }
    }

    private void showItem(User user, UUID itemId) {
        ItemView view = load(user, itemId);
        Card card = view.item().card;
        screen.open(TITLE + " / " + card.title());
        printCard(view);
        List<String> actions = new ArrayList<>();
        if (card.offer() != Offer.SALE) actions.add(RENT);
        if (card.offer() != Offer.RENT) {
            actions.add(BUY);
            actions.add(SWAP);
        }
        actions.add(moderation.title(user));
        int choice = screen.menu("Назад", actions.toArray(new String[0]));
        if (choice == 0) return;
        String action = actions.get(choice - 1);
        if (action.equals(RENT)) rent(user, itemId, null);
        if (action.equals(BUY)) {
            change(user.id(), catalog -> catalog.request(itemId, Action.BUY, null, null, null));
            screen.notice("Заявка на покупку отправлена владельцу. Следите за ней в пункте «Заявки и сделки».");
        }
        if (action.equals(SWAP)) offerSwap(user, itemId);
        if (choice == actions.size()) moderation.perform(user, ListingKind.GOOD, itemId, TITLE + " / " + card.title());
    }

    private void offerSwap(User user, UUID itemId) {
        Item mine = chooseOwnItem(user, "Какую свою вещь предлагаете взамен?");
        if (mine == null) return;
        change(user.id(), catalog -> catalog.request(itemId, Action.SWAP, null, mine.id, null));
        screen.notice("Предложение обмена отправлено владельцу. Следите за ним в пункте «Заявки и сделки».");
    }

    private Item chooseOwnItem(User user, String question) {
        List<Item> items = run(user.id(), GoodsCatalog::ownVisible);
        screen.open(TITLE + " / Выбор своей вещи");
        if (items.isEmpty()) {
            screen.line("У вас нет вещей в каталоге. Сначала добавьте вещь.");
            screen.pause();
            return null;
        }
        screen.line(question);
        screen.line("");
        String[] titles = new String[items.size()];
        for (int i = 0; i < titles.length; i++) {
            titles[i] = items.get(i).card.title() + " — " + offerTitle(items.get(i).card);
        }
        int choice = screen.menu("Назад", titles);
        if (choice == 0) return null;
        return items.get(choice - 1);
    }

    private void search(User user) {
        Search search = new Search();
        int step = 1;
        while (step >= 1 && step <= 3) {
            boolean answered = switch (step) {
                case 1 -> askWord(search);
                case 2 -> askSearchCategory(search);
                default -> askNeed(search);
            };
            step = answered ? step + 1 : step - 1;
        }
        if (step > 3) showItems(user, "Поиск", catalog -> catalog.search(search.word, search.category, search.need),
                "Ничего не найдено. Можно оставить запрос в пункте «Ищу вещь».");
    }

    private boolean askWord(Search search) {
        screen.open(SEARCH + "шаг 1 из 3");
        screen.line("Какое слово искать в названии и описании?");
        screen.line("Например: чайник");
        String word = screen.ask("искать любые вещи", line -> line);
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

    private boolean askNeed(Search search) {
        screen.open(SEARCH + "шаг 3 из 3");
        screen.line("Что хотите сделать с вещью?");
        screen.line("");
        int choice = screen.menu("Назад", "Не важно", "Взять в аренду", "Купить");
        if (choice == 0) return false;
        search.need = null;
        if (choice == 2) search.need = Offer.RENT;
        if (choice == 3) search.need = Offer.SALE;
        return true;
    }

    private void rent(User user, UUID itemId, UUID eventId) {
        Period period = askPeriod(TITLE + " / Аренда", "С какого дня нужна вещь?", "На сколько дней берёте вещь?");
        if (period == null) return;
        change(user.id(), catalog -> catalog.request(itemId, Action.RENT, period, null, eventId));
        screen.notice("Заявка на аренду отправлена владельцу. Следите за ней в барахолке, пункт «Заявки и сделки».");
    }

    private Period askPeriod(String title, String fromQuestion, String daysQuestion) {
        screen.open(title);
        screen.line(fromQuestion);
        screen.line("");
        int choice = screen.menu("Назад", "С сегодняшнего дня", "С завтрашнего дня", "Указать дату");
        if (choice == 0) return null;
        LocalDate from = LocalDate.now().plusDays(choice - 1);
        if (choice == 3) {
            screen.open(title);
            screen.line(fromQuestion);
            screen.line("Например: 25.11");
            from = screen.ask(null, this::toStartDate);
            if (from == null) return null;
        }
        screen.open(title);
        screen.line(daysQuestion);
        screen.line("Например: 3");
        Integer days = screen.ask(null, this::toDays);
        if (days == null) return null;
        return new Period(from, from.plusDays(days - 1));
    }

    private void addItem(User user) {
        ItemDraft draft = new ItemDraft();
        int step = 1;
        while (step >= 1 && step <= 6) {
            boolean answered = switch (step) {
                case 1 -> askTitle(draft, "шаг 1 из 6");
                case 2 -> askDescription(draft, "шаг 2 из 6");
                case 3 -> askCategory(draft, "шаг 3 из 6");
                case 4 -> askCondition(draft, "шаг 4 из 6");
                case 5 -> askOffer(draft, "шаг 5 из 6");
                default -> askPlace(draft, "шаг 6 из 6");
            };
            step = answered ? step + 1 : step - 1;
        }
        if (step < 1) {
            screen.notice("Вещь не добавлена.");
            return;
        }
        review(user, draft);
    }

    private void review(User user, ItemDraft draft) {
        while (true) {
            screen.open(FORM + "проверка");
            screen.line("Проверьте вещь. Чтобы изменить строку, введите её номер.");
            screen.line("");
            screen.row("1  Название", draft.title);
            screen.row("2  Описание", draft.description);
            screen.row("3  Категория", draft.category);
            screen.row("4  Состояние", draft.condition);
            screen.row("5  Условия", offerTitle(draft.card()));
            screen.row("6  Где забрать", draft.building + ", комната " + draft.room);
            screen.row("7  Рейтинг получателя", draft.minimumRating == 0 ? "подойдёт любой" : "не ниже " + draft.minimumRating);
            screen.line("");
            screen.line("  8  " + (draft.id == null ? "Опубликовать вещь" : "Сохранить изменения"));
            screen.line("  0  Выйти без сохранения");
            switch (screen.choose(8)) {
                case 1 -> askTitle(draft, "изменение");
                case 2 -> askDescription(draft, "изменение");
                case 3 -> askCategory(draft, "изменение");
                case 4 -> askCondition(draft, "изменение");
                case 5 -> askOffer(draft, "изменение");
                case 6 -> askPlace(draft, "изменение");
                case 7 -> askMinimumRating(draft);
                case 8 -> {
                    try {
                        change(user.id(), catalog -> {
                            UUID id = catalog.saveCard(draft.id, draft.card());
                            if (draft.id == null) catalog.publish(id);
                        });
                        screen.notice("Готово: вещь «" + draft.title + "» сохранена.");
                        return;
                    } catch (IllegalArgumentException | IllegalStateException e) {
                        screen.notice(e.getMessage());
                    }
                }
                default -> {
                    screen.notice("Вещь не сохранена.");
                    return;
                }
            }
        }
    }

    private boolean askTitle(ItemDraft draft, String step) {
        screen.open(FORM + step);
        screen.line("Как называется вещь?");
        screen.line("Например: Электрический чайник");
        String title = screen.ask(null, line -> text(line, 200, "Название не может быть пустым."));
        if (title == null) return false;
        draft.title = title;
        return true;
    }

    private boolean askDescription(ItemDraft draft, String step) {
        screen.open(FORM + step);
        screen.line("Опишите вещь.");
        screen.line("Что это, в каком виде, что входит в комплект.");
        String description = screen.ask(null, line -> text(line, 2000, "Опишите вещь хотя бы парой слов."));
        if (description == null) return false;
        draft.description = description;
        return true;
    }

    private boolean askCategory(ItemDraft draft, String step) {
        screen.open(FORM + step);
        screen.line("К какой категории относится вещь?");
        screen.line("");
        int choice = screen.menu("Назад", CATEGORIES);
        if (choice == 0) return false;
        draft.category = CATEGORIES[choice - 1];
        return true;
    }

    private boolean askCondition(ItemDraft draft, String step) {
        screen.open(FORM + step);
        screen.line("В каком состоянии вещь?");
        screen.line("");
        int choice = screen.menu("Назад", CONDITIONS);
        if (choice == 0) return false;
        draft.condition = CONDITIONS[choice - 1];
        return true;
    }

    private boolean askOffer(ItemDraft draft, String step) {
        while (true) {
            screen.open(FORM + step);
            screen.line("Что хотите сделать с вещью?");
            screen.line("");
            int choice = screen.menu("Назад", "Сдавать в аренду", "Продать", "Сдавать в аренду и продать");
            if (choice == 0) return false;
            Offer offer = Offer.BOTH;
            if (choice == 1) offer = Offer.RENT;
            if (choice == 2) offer = Offer.SALE;
            Terms terms = Terms.FREE;
            BigDecimal rentAmount = null;
            BigDecimal price = null;
            if (offer != Offer.SALE) {
                screen.open(FORM + step);
                screen.line("На каких условиях сдаёте в аренду?");
                screen.line("");
                int termsChoice = screen.menu("Назад", "Бесплатно", "За плату", "Под залог");
                if (termsChoice == 0) continue;
                if (termsChoice == 2) terms = Terms.FEE;
                if (termsChoice == 3) terms = Terms.DEPOSIT;
                if (terms != Terms.FREE) {
                    screen.open(FORM + step);
                    screen.line(terms == Terms.FEE ? "Сколько берёте за аренду, в рублях?" : "Какой залог, в рублях?");
                    screen.line("Например: 300");
                    rentAmount = screen.ask(null, this::toAmount);
                    if (rentAmount == null) continue;
                }
            }
            if (offer != Offer.RENT) {
                screen.open(FORM + step);
                screen.line("За сколько продаёте, в рублях?");
                screen.line("Например: 500");
                price = screen.ask(null, this::toAmount);
                if (price == null) continue;
            }
            draft.offer = offer;
            draft.terms = terms;
            draft.rentAmount = rentAmount;
            draft.price = price;
            return true;
        }
    }

    private boolean askPlace(ItemDraft draft, String step) {
        screen.open(FORM + step);
        screen.line("В каком общежитии или корпусе находится вещь?");
        screen.line("Например: общежитие 6");
        String building = screen.ask(null, line -> text(line, 100, "Укажите общежитие или корпус."));
        if (building == null) return false;
        screen.open(FORM + step);
        screen.line("В какой комнате её можно забрать?");
        screen.line("Например: 412");
        String room = screen.ask(null, line -> text(line, 100, "Укажите комнату."));
        if (room == null) return false;
        draft.building = building;
        draft.room = room;
        return true;
    }

    private void askMinimumRating(ItemDraft draft) {
        screen.open(FORM + "изменение");
        screen.line("Нужен ли получатель с высоким рейтингом?");
        screen.line("Рейтинг — средняя оценка из отзывов барахолки, от 1 до 5.");
        screen.line("Если выбрать порог, пользователи без отзывов не смогут подать заявку.");
        screen.line("");
        int choice = screen.menu("Назад", "Подойдёт любой", "Не ниже 3", "Не ниже 4", "Не ниже 5");
        if (choice == 1) draft.minimumRating = 0;
        if (choice > 1) draft.minimumRating = choice + 1;
    }

    private void showMyItems(User user) {
        while (true) {
            List<Item> items = new ArrayList<>();
            List<String> titles = new ArrayList<>();
            change(user.id(), catalog -> {
                for (Item item : catalog.ownItems()) {
                    items.add(item);
                    titles.add(itemRow(catalog, item));
                }
            });
            screen.open(TITLE + " / Мои вещи");
            if (items.isEmpty()) {
                screen.line("У вас пока нет вещей.");
                screen.pause();
                return;
            }
            int choice = screen.menu("Назад", titles.toArray(new String[0]));
            if (choice == 0) return;
            manageItem(user, items.get(choice - 1).id);
        }
    }

    private void manageItem(User user, UUID itemId) {
        ItemView view = load(user, itemId);
        Item item = view.item();
        screen.open(TITLE + " / " + item.card.title());
        printCard(view);
        List<String> actions = new ArrayList<>();
        if (!item.sold) {
            actions.add(EDIT);
            actions.add(item.status == ListingStatus.PUBLISHED ? HIDE : PUBLISH);
            if (item.card.offer() != Offer.SALE) {
                actions.add(CLOSE_DATES);
                if (!item.closed.isEmpty()) actions.add(OPEN_DATES);
                actions.add(item.broken ? REPAIRED : BROKEN);
            }
            actions.add(DELETE);
        }
        int choice = screen.menu("Назад", actions.toArray(new String[0]));
        if (choice == 0) return;
        String action = actions.get(choice - 1);
        if (action.equals(EDIT)) {
            review(user, new ItemDraft(item));
        }
        if (action.equals(HIDE)) {
            change(user.id(), catalog -> catalog.hide(itemId, false));
            screen.notice("Вещь убрана из каталога.");
        }
        if (action.equals(PUBLISH)) {
            change(user.id(), catalog -> catalog.publish(itemId));
            screen.notice("Вещь снова в каталоге.");
        }
        if (action.equals(DELETE)) {
            screen.open(TITLE + " / " + item.card.title());
            screen.line("Удалить вещь? Вернуть её будет нельзя.");
            screen.line("");
            if (screen.menu("Не удалять", "Удалить") == 0) return;
            change(user.id(), catalog -> catalog.hide(itemId, true));
            screen.notice("Вещь удалена.");
        }
        if (action.equals(CLOSE_DATES)) closeDates(user, item);
        if (action.equals(OPEN_DATES)) openDates(user, item);
        if (action.equals(BROKEN)) markBroken(user, item);
        if (action.equals(REPAIRED)) {
            change(user.id(), catalog -> catalog.repair(itemId, false));
            screen.notice("Вещь снова исправна.");
        }
    }

    private void closeDates(User user, Item item) {
        Period period = askPeriod(TITLE + " / " + item.card.title(),
                "С какого дня вещь нельзя будет взять?", "На сколько дней закрыть вещь?");
        if (period == null) return;
        change(user.id(), catalog -> catalog.calendar(item.id, period, true));
        screen.notice("Вещь закрыта для аренды " + periodTitle(period) + ".");
    }

    private void openDates(User user, Item item) {
        screen.open(TITLE + " / " + item.card.title());
        screen.line("Какие даты открыть для аренды?");
        screen.line("");
        String[] titles = new String[item.closed.size()];
        for (int i = 0; i < titles.length; i++) {
            titles[i] = periodTitle(item.closed.get(i));
        }
        int choice = screen.menu("Назад", titles);
        if (choice == 0) return;
        Period period = item.closed.get(choice - 1);
        change(user.id(), catalog -> catalog.calendar(item.id, period, false));
        screen.notice("Вещь снова можно взять " + periodTitle(period) + ".");
    }

    private void markBroken(User user, Item item) {
        screen.open(TITLE + " / " + item.card.title());
        screen.line("Вещь пропадёт из каталога, подтверждённые брони отменятся.");
        screen.line("Если вещь сейчас на руках, откроется спор, его рассмотрит модератор.");
        screen.line("");
        if (screen.menu("Не отмечать", "Вещь сломана") == 0) return;
        change(user.id(), catalog -> catalog.repair(item.id, true));
        screen.notice("Вещь отмечена сломанной и убрана из каталога.");
    }

    private void showDeals(User user) {
        while (true) {
            List<Deal> deals = run(user.id(), GoodsCatalog::deals);
            screen.open(TITLE + " / Заявки и сделки");
            if (deals.isEmpty()) {
                screen.line("Заявок и сделок пока нет.");
                screen.pause();
                return;
            }
            String[] titles = new String[deals.size()];
            for (int i = 0; i < titles.length; i++) {
                Deal deal = deals.get(i);
                String role = deal.item().owner.equals(user.id()) ? "ваша вещь" : "ваша заявка";
                titles[i] = deal.item().card.title() + " — " + actionTitle(deal.request())
                        + " — " + stageTitle(deal.request().stage) + " (" + role + ")";
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            showDeal(user, deals.get(choice - 1).request().id);
        }
    }

    private void showDeal(User user, UUID requestId) {
        while (true) {
            DealView view = run(user.id(), catalog -> dealView(catalog, requestId));
            Request request = view.request();
            boolean owner = view.item().owner.equals(user.id());
            screen.open(TITLE + " / Сделка: " + view.item().card.title());
            printDeal(view);
            screen.line("");
            List<String> actions = new ArrayList<>();
            if (view.dispute() == null) {
                screen.line(hint(request, owner));
                actions = dealActions(request, owner, user.id());
            } else {
                screen.line("Открыт спор. Пока модератор его не решит, действия по сделке недоступны.");
            }
            screen.line("");
            int choice = screen.menu("Назад", actions.toArray(new String[0]));
            if (choice == 0) return;
            try {
                perform(user, view, actions.get(choice - 1));
            } catch (IllegalArgumentException | IllegalStateException e) {
                screen.notice(e.getMessage());
            }
        }
    }

    private DealView dealView(GoodsCatalog catalog, UUID requestId) {
        Deal deal = catalog.deal(requestId);
        Request request = deal.request();
        String offered = request.offeredItem == null ? null : catalog.find(request.offeredItem).card.title();
        return new DealView(deal.item(), request, catalog.person(deal.item().owner),
                catalog.person(request.applicant), offered, catalog.dispute(deal.item(), request));
    }

    private void printDeal(DealView view) {
        Request request = view.request();
        screen.row("Что", actionTitle(request));
        if (view.offered() != null) {
            screen.row("Взамен", "«" + view.offered() + "»");
        }
        screen.row("Статус", stageTitle(request.stage));
        screen.row("Владелец", view.owner());
        screen.row("Получатель", view.applicant());
        if (request.deposit != null) {
            screen.row("Залог", money(request.deposit) + ", " + depositTitle(request));
        }
        if (request.stage == Stage.APPROVED) {
            screen.row("Передача", marks(request.ownerHanded, request.partnerReceived));
        }
        if (request.held()) {
            screen.row("Возврат", marks(request.ownerAccepted, request.partnerReturned));
        }
        if (request.extension != null && request.reserved()) {
            screen.row("Продление", "запрошено до " + Dates.show(request.extension) + ", владелец ещё не ответил");
        }
        if (view.dispute() != null) {
            screen.row("Спор", view.dispute().reason);
        }
    }

    private List<String> dealActions(Request request, boolean owner, UUID userId) {
        List<String> actions = new ArrayList<>();
        boolean depositAtOwner = request.depositPaid && !request.depositReturned;
        boolean depositNeeded = request.deposit != null && !depositAtOwner;
        if (owner) {
            if (request.stage == Stage.PENDING) {
                actions.add(ACCEPT);
                actions.add(DECLINE);
            }
            if (request.stage == Stage.APPROVED) {
                if (depositNeeded) actions.add(DEPOSIT_TAKEN);
                if (!depositNeeded && !request.ownerHanded) actions.add(HANDED);
                actions.add(CANCEL);
            }
            if (request.held() && !depositAtOwner && !request.ownerAccepted) actions.add(TAKEN_BACK);
        } else {
            if (request.stage == Stage.PENDING) actions.add(WITHDRAW);
            if (request.stage == Stage.APPROVED && !depositNeeded && !request.partnerReceived) actions.add(RECEIVED);
            if (request.held() && !request.partnerReturned) actions.add(RETURNED);
            if (request.reserved() && depositAtOwner) actions.add(DEPOSIT_BACK);
            if (request.stage == Stage.APPROVED) actions.add(CANCEL);
        }
        boolean rentGoesOn = request.action == Action.RENT
                && (request.stage == Stage.APPROVED || request.stage == Stage.ISSUED);
        if (owner && rentGoesOn && request.extension != null) {
            actions.add(EXTEND_YES);
            actions.add(EXTEND_NO);
        }
        if (!owner && rentGoesOn && request.extension == null) actions.add(EXTEND);
        if (request.reserved()) actions.add(DISPUTE);
        if (request.finished() && !request.reviews.containsKey(userId)) actions.add(REVIEW);
        return actions;
    }

    private String hint(Request request, boolean owner) {
        boolean depositAtOwner = request.depositPaid && !request.depositReturned;
        if (request.stage == Stage.PENDING) {
            return owner ? "Примите заявку или отклоните её." : "Владелец ещё не ответил на заявку.";
        }
        if (request.stage == Stage.APPROVED && request.deposit != null && !depositAtOwner) {
            return owner ? "Получите залог и отметьте это." : "Передайте залог владельцу. Он отметит, что получил его.";
        }
        if (request.stage == Stage.APPROVED) {
            return "При встрече передачу вещи отмечают оба участника.";
        }
        if (request.held() && depositAtOwner) {
            return owner ? "Верните залог. Когда получатель это отметит, примите вещь обратно."
                    : "Верните вещь, заберите залог и отметьте оба действия.";
        }
        if (request.held()) {
            return "Возврат вещи отмечают оба участника.";
        }
        return "Сделка закрыта.";
    }

    private void perform(User user, DealView view, String action) {
        UUID id = user.id();
        UUID requestId = view.request().id;
        if (action.equals(ACCEPT)) change(id, catalog -> catalog.decide(requestId, true));
        if (action.equals(DECLINE)) change(id, catalog -> catalog.decide(requestId, false));
        if (action.equals(WITHDRAW) || action.equals(CANCEL)) change(id, catalog -> catalog.cancel(requestId));
        if (action.equals(HANDED) || action.equals(RECEIVED)) change(id, catalog -> catalog.handover(requestId));
        if (action.equals(DEPOSIT_TAKEN)) change(id, catalog -> catalog.deposit(requestId, false));
        if (action.equals(DEPOSIT_BACK)) change(id, catalog -> catalog.deposit(requestId, true));
        if (action.equals(TAKEN_BACK) || action.equals(RETURNED)) change(id, catalog -> catalog.giveBack(requestId));
        if (action.equals(REVIEW)) leaveReview(user, view.request());
        if (action.equals(EXTEND)) askExtension(user, view.request());
        if (action.equals(EXTEND_YES)) {
            change(id, catalog -> catalog.extension(requestId, null, true));
            screen.notice("Аренда продлена до " + Dates.show(view.request().extension) + ".");
        }
        if (action.equals(EXTEND_NO)) {
            change(id, catalog -> catalog.extension(requestId, null, false));
            screen.notice("Продление отклонено.");
        }
        if (action.equals(DISPUTE)) openDispute(user, view);
    }

    private void askExtension(User user, Request request) {
        LocalDate until = request.dates.until();
        screen.open(TITLE + " / Продление аренды");
        screen.line("Сейчас аренда до " + Dates.show(until) + ". До какого дня продлить?");
        screen.line("Например: 25.11");
        LocalDate end = screen.ask(null, line -> toLaterDate(line, until));
        if (end == null) return;
        change(user.id(), catalog -> catalog.extension(request.id, end, false));
        screen.notice("Запрос на продление до " + Dates.show(end) + " отправлен владельцу.");
    }

    private void openDispute(User user, DealView view) {
        screen.open(TITLE + " / Спор");
        screen.line("Что случилось? Спор рассмотрит модератор. До его решения сделка стоит на паузе.");
        screen.line("Например: вещь вернули сломанной");
        String reason = screen.ask(null, line -> text(line, 500, "Опишите, что случилось."));
        if (reason == null) return;
        change(user.id(), catalog -> catalog.complaint(view.item().id, view.request().id, reason));
        screen.notice("Спор открыт. Решение модератора придёт в уведомления.");
    }

    private void leaveReview(User user, Request request) {
        screen.open(TITLE + " / Отзыв");
        screen.line("Как прошла сделка? Поставьте оценку от 1 до 5.");
        screen.line("");
        int stars = screen.menu("Назад", STARS);
        if (stars == 0) return;
        screen.open(TITLE + " / Отзыв");
        screen.line("Напишите пару слов о сделке.");
        String comment = screen.ask("без комментария", line -> line);
        if (comment == null) return;
        boolean aboutItem = request.action == Action.RENT && request.applicant.equals(user.id());
        Rating itemReview = aboutItem ? askItemReview() : null;
        if (aboutItem && itemReview == null) return;
        change(user.id(), catalog -> catalog.review(request.id, stars, comment,
                itemReview == null ? null : itemReview.stars(), itemReview == null ? "" : itemReview.comment()));
        screen.notice("Спасибо, отзыв сохранён.");
    }

    private Rating askItemReview() {
        screen.open(TITLE + " / Отзыв о вещи");
        screen.line("Оцените саму вещь от 1 до 5. Оценку увидят другие в карточке вещи.");
        screen.line("");
        int stars = screen.menu("Назад", STARS);
        if (stars == 0) return null;
        screen.open(TITLE + " / Отзыв о вещи");
        screen.line("Напишите пару слов о вещи.");
        String comment = screen.ask("без комментария", line -> line);
        if (comment == null) return null;
        return new Rating(stars, comment);
    }

    private void showWanted(User user) {
        while (true) {
            screen.open(TITLE + " / Ищу вещь");
            screen.line("Не нашли нужную вещь? Оставьте запрос, и владельцы предложат свои вещи.");
            screen.line("");
            int choice = screen.menu("Назад", "Что ищут другие", "Мои запросы", "Создать запрос");
            if (choice == 0) return;
            if (choice == 1) showOthersWanted(user);
            if (choice == 2) showMyWanted(user);
            if (choice == 3) createWanted(user);
        }
    }

    private void showOthersWanted(User user) {
        while (true) {
            List<Wanted> wanted = new ArrayList<>();
            List<String> authors = new ArrayList<>();
            change(user.id(), catalog -> {
                for (WantedRow row : catalog.wantedRows(false)) {
                    wanted.add(row.wanted());
                    authors.add(catalog.person(row.author()));
                }
            });
            screen.open(TITLE + " / Что ищут другие");
            if (wanted.isEmpty()) {
                screen.line("Сейчас никто ничего не ищет.");
                screen.pause();
                return;
            }
            String[] titles = new String[wanted.size()];
            for (int i = 0; i < titles.length; i++) {
                titles[i] = wanted.get(i).description + " — " + wantedDates(wanted.get(i));
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            showOtherWanted(user, wanted.get(choice - 1), authors.get(choice - 1));
        }
    }

    private void showOtherWanted(User user, Wanted wanted, String author) {
        screen.open(TITLE + " / Ищут: " + wanted.description);
        printWanted(wanted);
        screen.row("Кто ищет", author);
        screen.line("");
        if (screen.menu("Назад", "Предложить свою вещь") == 0) return;
        Item mine = chooseOwnItem(user, "Какую свою вещь предлагаете?");
        if (mine == null) return;
        change(user.id(), catalog -> catalog.reply(wanted.id, mine.id));
        screen.notice("Вещь «" + mine.card.title() + "» предложена. Автор запроса получит уведомление.");
    }

    private void showMyWanted(User user) {
        while (true) {
            List<Wanted> wanted = new ArrayList<>();
            for (WantedRow row : run(user.id(), catalog -> catalog.wantedRows(true))) {
                wanted.add(row.wanted());
            }
            screen.open(TITLE + " / Мои запросы");
            if (wanted.isEmpty()) {
                screen.line("Открытых запросов нет.");
                screen.pause();
                return;
            }
            String[] titles = new String[wanted.size()];
            for (int i = 0; i < titles.length; i++) {
                titles[i] = wanted.get(i).description + " — предложили вещей: " + wanted.get(i).replies.size();
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            showMyWantedCard(user, wanted.get(choice - 1));
        }
    }

    private void showMyWantedCard(User user, Wanted wanted) {
        List<Item> items = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        change(user.id(), catalog -> {
            for (Item item : catalog.offers(wanted.id)) {
                items.add(item);
                titles.add(itemRow(catalog, item));
            }
        });
        screen.open(TITLE + " / Мой запрос: " + wanted.description);
        printWanted(wanted);
        screen.line("");
        screen.line(items.isEmpty() ? "Пока никто не предложил вещь." : "Вам предложили вещи. Выберите вещь, чтобы открыть карточку.");
        screen.line("");
        titles.add("Отметить: нашёл, закрыть запрос");
        int choice = screen.menu("Назад", titles.toArray(new String[0]));
        if (choice == 0) return;
        if (choice == titles.size()) {
            change(user.id(), catalog -> catalog.found(wanted.id));
            screen.notice("Запрос закрыт.");
            return;
        }
        showItem(user, items.get(choice - 1).id);
    }

    private void printWanted(Wanted wanted) {
        screen.row("Что ищут", wanted.description);
        screen.row("Когда нужна", wantedDates(wanted));
        screen.row("Условия", wanted.conditions);
        LocalDate expires = LocalDate.ofInstant(Instant.ofEpochMilli(wanted.expires), ZoneId.systemDefault());
        screen.row("Запрос виден до", Dates.show(expires));
    }

    private String wantedDates(Wanted wanted) {
        if (wanted.dates == null) return "даты не важны";
        return periodTitle(wanted.dates);
    }

    private void createWanted(User user) {
        WantedDraft draft = new WantedDraft();
        int step = 1;
        while (step >= 1 && step <= 3) {
            boolean answered = switch (step) {
                case 1 -> askWantedDescription(draft, "шаг 1 из 3");
                case 2 -> askWantedDates(draft, "шаг 2 из 3");
                default -> askWantedConditions(draft, "шаг 3 из 3");
            };
            step = answered ? step + 1 : step - 1;
        }
        if (step < 1) {
            screen.notice("Запрос не создан.");
            return;
        }
        reviewWanted(user, draft);
    }

    private void reviewWanted(User user, WantedDraft draft) {
        while (true) {
            screen.open(WANTED + "проверка");
            screen.line("Проверьте запрос. Чтобы изменить строку, введите её номер.");
            screen.line("");
            screen.row("1  Что ищете", draft.description);
            screen.row("2  Когда нужна", draft.dates == null ? "даты не важны" : periodTitle(draft.dates));
            screen.row("3  Условия", draft.conditions);
            screen.line("");
            screen.line("  4  Опубликовать запрос");
            screen.line("  0  Выйти без сохранения");
            switch (screen.choose(4)) {
                case 1 -> askWantedDescription(draft, "изменение");
                case 2 -> askWantedDates(draft, "изменение");
                case 3 -> askWantedConditions(draft, "изменение");
                case 4 -> {
                    try {
                        change(user.id(), catalog -> catalog.wanted(draft.description, draft.dates, draft.conditions));
                        screen.notice("Готово: запрос опубликован. Его увидят 14 дней или пока вы не отметите «нашёл».");
                        return;
                    } catch (IllegalArgumentException | IllegalStateException e) {
                        screen.notice(e.getMessage());
                    }
                }
                default -> {
                    screen.notice("Запрос не создан.");
                    return;
                }
            }
        }
    }

    private boolean askWantedDescription(WantedDraft draft, String step) {
        screen.open(WANTED + step);
        screen.line("Какую вещь ищете?");
        screen.line("Например: палатка на четверых");
        String description = screen.ask(null, line -> text(line, 200, "Напишите, что ищете."));
        if (description == null) return false;
        draft.description = description;
        return true;
    }

    private boolean askWantedDates(WantedDraft draft, String step) {
        while (true) {
            screen.open(WANTED + step);
            screen.line("Когда нужна вещь?");
            screen.line("");
            int choice = screen.menu("Назад", "Даты не важны", "Указать даты");
            if (choice == 0) return false;
            if (choice == 1) {
                draft.dates = null;
                return true;
            }
            Period period = askPeriod(WANTED + step, "С какого дня нужна вещь?", "На сколько дней нужна вещь?");
            if (period != null) {
                draft.dates = period;
                return true;
            }
        }
    }

    private boolean askWantedConditions(WantedDraft draft, String step) {
        screen.open(WANTED + step);
        screen.line("На каких условиях готовы взять вещь?");
        screen.line("Например: аренда до 300 рублей или куплю");
        String conditions = screen.ask(null, line -> text(line, 200, "Напишите условия."));
        if (conditions == null) return false;
        draft.conditions = conditions;
        return true;
    }

    public void disputes(User moderator) {
        while (true) {
            List<Dispute> disputes = run(moderator.id(), GoodsCatalog::disputes);
            screen.open(DISPUTES);
            if (disputes.isEmpty()) {
                screen.line("Открытых споров нет.");
                screen.pause();
                return;
            }
            String[] titles = new String[disputes.size()];
            for (int i = 0; i < titles.length; i++) {
                Dispute dispute = disputes.get(i);
                titles[i] = dispute.item().card.title() + " — " + actionTitle(dispute.request())
                        + " — " + dispute.complaint().reason;
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            settle(moderator, disputes.get(choice - 1));
        }
    }

    private void settle(User moderator, Dispute dispute) {
        DealView view = run(moderator.id(), catalog -> dealView(catalog, dispute.request().id));
        Request request = view.request();
        Complaint complaint = dispute.complaint();
        String title = DISPUTES + " / " + view.item().card.title();
        screen.open(title);
        printDeal(view);
        screen.row("Спор открыл", complaint.reporter.equals(view.item().owner) ? "владелец" : "получатель");
        screen.line("");
        List<String> actions = new ArrayList<>();
        boolean closable = request.held() || request.depositPaid;
        boolean depositAtOwner = request.depositPaid && !request.depositReturned;
        if (closable && depositAtOwner) {
            actions.add(RETURN_DEPOSIT);
            actions.add(KEEP_DEPOSIT);
        }
        if (closable && !depositAtOwner) actions.add(CLOSE_DEAL);
        actions.add(CLOSE_DISPUTE);
        int choice = screen.menu("Назад", actions.toArray(new String[0]));
        if (choice == 0) return;
        String action = actions.get(choice - 1);
        screen.open(title);
        screen.line("Опишите решение. Его увидят оба участника.");
        screen.line("Например: вещь вернули целой, залог возвращён");
        String decision = screen.ask(null, line -> text(line, 500, "Решение не может быть пустым."));
        if (decision == null) return;
        UUID itemId = view.item().id;
        if (action.equals(CLOSE_DISPUTE)) {
            change(moderator.id(), catalog -> catalog.resolve(itemId, complaint.id, decision));
            screen.notice("Спор закрыт, сделка продолжается.");
            return;
        }
        change(moderator.id(), catalog -> catalog.settle(itemId, complaint.id, decision, !action.equals(KEEP_DEPOSIT)));
        screen.notice("Спор закрыт, сделка завершена.");
    }

    private void printCard(ItemView view) {
        Card card = view.item().card;
        screen.row("Состояние", card.condition());
        screen.row("Категория", card.category());
        screen.row("Описание", card.description());
        screen.row("Условия", offerTitle(card));
        screen.row("Где забрать", card.building() + ", комната " + card.room());
        if (card.minimumRating() > 0) screen.row("Кому отдаёт", "получателям с рейтингом не ниже " + card.minimumRating());
        screen.row("Владелец", view.owner());
        screen.row("Сейчас", view.state());
        if (view.item().moderatorHidden && view.item().hiddenReason != null) {
            screen.row("Причина скрытия", view.item().hiddenReason);
        }
        for (Period period : view.busy()) {
            screen.row("Занята", periodTitle(period));
        }
        for (Period period : view.item().closed) {
            screen.row("Закрыта владельцем", periodTitle(period));
        }
        if (card.offer() != Offer.SALE) {
            screen.row("Сколько раз брали", String.valueOf(view.rented()));
            screen.row("Оценка вещи", itemRating(view.reviews()));
            for (Rating review : view.reviews()) {
                String comment = review.comment().isEmpty() ? "" : " — " + review.comment();
                screen.row("Отзыв о вещи", review.stars() + " из 5" + comment);
            }
        }
        screen.line("");
    }

    private String itemRating(List<Rating> reviews) {
        if (reviews.isEmpty()) return "нет оценок";
        int sum = 0;
        for (Rating review : reviews) {
            sum += review.stars();
        }
        return String.format(Locale.ROOT, "%.2f из 5", (double) sum / reviews.size());
    }

    private ItemView load(User user, UUID itemId) {
        return run(user.id(), catalog -> {
            Item item = catalog.find(itemId);
            return new ItemView(item, catalog.state(item), catalog.person(item.owner), catalog.busyDates(item),
                    catalog.timesRented(item), catalog.itemReviews(item));
        });
    }

    private String itemRow(GoodsCatalog catalog, Item item) {
        return item.card.title() + " — " + offerTitle(item.card) + " — " + catalog.state(item);
    }

    private <T> T run(UUID user, Function<GoodsCatalog, T> action) {
        return repository.transact(market -> {
            AccountProfile profile = profiles.findByUserId(user).orElseThrow();
            GoodsCatalog catalog = new GoodsCatalog(market, user,
                    profile.roles().contains(UserRole.MODERATOR),
                    profile.emailVerified() && profile.standing().canPublish(),
                    profile.emailVerified() && profile.standing().canApply(), clock);
            catalog.tick();
            return action.apply(catalog);
        });
    }

    private void change(UUID user, Consumer<GoodsCatalog> action) {
        run(user, catalog -> {
            action.accept(catalog);
            return null;
        });
    }

    private String offerTitle(Card card) {
        String rent = "аренда " + termsTitle(card);
        String sale = "продажа за " + money(card.price());
        if (card.offer() == Offer.RENT) return rent;
        if (card.offer() == Offer.SALE) return sale;
        return rent + ", " + sale;
    }

    private String termsTitle(Card card) {
        if (card.terms() == Terms.FEE) return "за " + money(card.rentAmount());
        if (card.terms() == Terms.DEPOSIT) return "под залог " + money(card.rentAmount());
        return "бесплатно";
    }

    private String money(BigDecimal amount) {
        if (amount == null) return "0 руб.";
        return amount.toPlainString() + " руб.";
    }

    private String actionTitle(Request request) {
        if (request.action == Action.BUY) return "покупка";
        if (request.action == Action.SWAP) return "обмен";
        return "аренда " + periodTitle(request.dates);
    }

    private String periodTitle(Period period) {
        if (period.from().equals(period.until())) return "на " + Dates.show(period.from());
        return "с " + Dates.show(period.from()) + " по " + Dates.show(period.until());
    }

    private String stageTitle(Stage stage) {
        return switch (stage) {
            case PENDING -> "ждёт ответа владельца";
            case APPROVED -> "одобрена, вещь ещё не передана";
            case ISSUED -> "вещь на руках";
            case OVERDUE -> "срок аренды вышел, вещь не возвращена";
            case RETURNED -> "завершена, вещь возвращена";
            case SOLD -> "завершена";
            case DECLINED -> "отклонена";
            case CANCELLED -> "отменена";
        };
    }

    private String depositTitle(Request request) {
        if (request.depositReturned) return "возвращён получателю";
        if (request.depositPaid) return "у владельца";
        return "пока у получателя";
    }

    private String marks(boolean owner, boolean applicant) {
        return "владелец " + (owner ? "отметил" : "не отметил") + ", получатель " + (applicant ? "отметил" : "не отметил");
    }

    private String text(String line, int maxLength, String emptyMessage) {
        if (line.isEmpty()) throw new IllegalArgumentException(emptyMessage);
        if (line.length() > maxLength) throw new IllegalArgumentException("Слишком длинно: до " + maxLength + " символов.");
        return line;
    }

    private BigDecimal toAmount(String line) {
        int rubles = toInt(line);
        if (rubles < 1) throw new IllegalArgumentException("Введите целое число рублей больше нуля.");
        return BigDecimal.valueOf(rubles);
    }

    private LocalDate toLaterDate(String line, LocalDate after) {
        LocalDate date = Dates.toDate(line);
        if (!date.isAfter(after)) throw new IllegalArgumentException("Нужна дата позже " + Dates.show(after) + ".");
        return date;
    }

    private LocalDate toStartDate(String line) {
        LocalDate date = Dates.toDate(line);
        if (date.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Эта дата уже прошла. Для следующего года допишите год: день.месяц.год");
        }
        return date;
    }

    private Integer toDays(String line) {
        int days = toInt(line);
        if (days < 1 || days > 365) throw new IllegalArgumentException("Введите число дней от 1 до 365.");
        return days;
    }

    private int toInt(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private record ItemView(Item item, String state, String owner, List<Period> busy,
                            int rented, List<Rating> reviews) {
    }

    private record DealView(Item item, Request request, String owner, String applicant,
                            String offered, Complaint dispute) {
    }

    private static class Search {
        String word;
        String category;
        Offer need;
    }

    private static class WantedDraft {
        String description;
        Period dates;
        String conditions;
    }

    private static class ItemDraft {
        UUID id;
        String title;
        String description;
        String category;
        String condition;
        Offer offer;
        Terms terms = Terms.FREE;
        BigDecimal rentAmount;
        BigDecimal price;
        String photo = NONE;
        String building;
        String floor = NONE;
        String room;
        int minimumRating;

        ItemDraft() {
        }

        ItemDraft(Item item) {
            Card card = item.card;
            id = item.id;
            title = card.title();
            description = card.description();
            category = card.category();
            condition = card.condition();
            offer = card.offer();
            terms = card.terms();
            rentAmount = card.rentAmount();
            price = card.price();
            photo = card.photo();
            building = card.building();
            floor = card.floor();
            room = card.room();
            minimumRating = card.minimumRating();
        }

        Card card() {
            return new Card(title, description, category, condition, offer, terms, rentAmount, price,
                    photo, building, floor, room, minimumRating);
        }
    }
}
