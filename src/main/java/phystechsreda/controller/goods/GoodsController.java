package phystechsreda.controller.goods;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

import phystechsreda.controller.common.Dates;
import phystechsreda.controller.common.Screen;
import phystechsreda.controller.common.Section;
import phystechsreda.controller.moderation.ModerationActions;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.AccountStatus;
import phystechsreda.model.account.UserRole;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Card;
import phystechsreda.model.goods.Marketplace.Item;
import phystechsreda.model.goods.Marketplace.Member;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Request;
import phystechsreda.model.goods.Marketplace.Stage;
import phystechsreda.model.goods.Marketplace.Terms;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.repository.account.AccountRepository;
import phystechsreda.repository.goods.MarketplaceRepository;
import phystechsreda.service.goods.GoodsCatalog;
import phystechsreda.service.goods.GoodsCatalog.Deal;
import phystechsreda.service.moderation.ModerationService;

public final class GoodsController implements Section {
    private static final String TITLE = "Барахолка";
    private static final String FORM = "Барахолка / Вещь — ";
    private static final String SEARCH = "Барахолка / Поиск — ";
    private static final String NONE = "—";
    private static final String[] CATEGORIES = {
            "Техника", "Мебель", "Книги и учёба", "Одежда", "Спорт", "Посуда и быт", "Другое"};
    private static final String[] CONDITIONS = {"Новая", "Хорошее состояние", "Есть следы использования"};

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
            int choice = screen.menu("Назад", "Все вещи", "Найти вещь", "Добавить вещь", "Мои вещи", "Заявки и сделки");
            if (choice == 0) return;
            try {
                if (choice == 1) showCatalog(user, new Search(), "Все вещи");
                if (choice == 2) search(user);
                if (choice == 3) addItem(user);
                if (choice == 4) showMyItems(user);
                if (choice == 5) showDeals(user);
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
                titles.add(item.card.title() + " — " + offerTitle(item.card) + " — " + catalog.state(item));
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

    private void showCatalog(User user, Search search, String title) {
        while (true) {
            List<Item> items = new ArrayList<>();
            List<String> titles = new ArrayList<>();
            change(user.id(), catalog -> {
                for (Item item : catalog.search(search.word, search.category, search.need)) {
                    items.add(item);
                    titles.add(item.card.title() + " — " + offerTitle(item.card) + " — " + catalog.state(item));
                }
            });
            screen.open(TITLE + " / " + title);
            if (items.isEmpty()) {
                screen.line("Ничего не найдено.");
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
        if (card.offer() != Offer.RENT) actions.add(BUY);
        actions.add(moderation.title(user));
        int choice = screen.menu("Назад", actions.toArray(new String[0]));
        if (choice == 0) return;
        if (actions.get(choice - 1).equals(RENT)) {
            rent(user, itemId, null);
        } else if (choice == actions.size()) {
            moderation.perform(user, ListingKind.GOOD, itemId, TITLE + " / " + card.title());
        } else {
            change(user.id(), catalog -> catalog.request(itemId, Action.BUY, null, null, null));
            screen.notice("Заявка на покупку отправлена владельцу. Следите за ней в пункте «Заявки и сделки».");
        }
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
        if (step > 3) showCatalog(user, search, "Поиск");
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
        Period period = askPeriod();
        if (period == null) return;
        change(user.id(), catalog -> catalog.request(itemId, Action.RENT, period, null, eventId));
        screen.notice("Заявка на аренду отправлена владельцу. Следите за ней в барахолке, пункт «Заявки и сделки».");
    }

    private Period askPeriod() {
        screen.open(TITLE + " / Аренда");
        screen.line("С какого дня нужна вещь?");
        screen.line("");
        int choice = screen.menu("Назад", "С сегодняшнего дня", "С завтрашнего дня", "Указать дату");
        if (choice == 0) return null;
        LocalDate from = LocalDate.now().plusDays(choice - 1);
        if (choice == 3) {
            screen.open(TITLE + " / Аренда");
            screen.line("С какого дня нужна вещь?");
            screen.line("Например: 25.11");
            from = screen.ask(null, this::toStartDate);
            if (from == null) return null;
        }
        screen.open(TITLE + " / Аренда");
        screen.line("На сколько дней берёте вещь?");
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
                    titles.add(item.card.title() + " — " + offerTitle(item.card) + " — " + catalog.state(item));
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
            DealView view = run(user.id(), catalog -> {
                Deal deal = catalog.deal(requestId);
                return new DealView(deal.item(), deal.request(),
                        catalog.person(deal.item().owner), catalog.person(deal.request().applicant));
            });
            Request request = view.request();
            boolean owner = view.item().owner.equals(user.id());
            screen.open(TITLE + " / Сделка: " + view.item().card.title());
            screen.row("Что", actionTitle(request));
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
            screen.line("");
            screen.line(hint(request, owner));
            screen.line("");
            List<String> actions = dealActions(request, owner, user.id());
            int choice = screen.menu("Назад", actions.toArray(new String[0]));
            if (choice == 0) return;
            try {
                perform(user, requestId, actions.get(choice - 1));
            } catch (IllegalArgumentException | IllegalStateException e) {
                screen.notice(e.getMessage());
            }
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

    private void perform(User user, UUID requestId, String action) {
        UUID id = user.id();
        if (action.equals(ACCEPT)) change(id, catalog -> catalog.decide(requestId, true));
        if (action.equals(DECLINE)) change(id, catalog -> catalog.decide(requestId, false));
        if (action.equals(WITHDRAW) || action.equals(CANCEL)) change(id, catalog -> catalog.cancel(requestId));
        if (action.equals(HANDED) || action.equals(RECEIVED)) change(id, catalog -> catalog.handover(requestId));
        if (action.equals(DEPOSIT_TAKEN)) change(id, catalog -> catalog.deposit(requestId, false));
        if (action.equals(DEPOSIT_BACK)) change(id, catalog -> catalog.deposit(requestId, true));
        if (action.equals(TAKEN_BACK) || action.equals(RETURNED)) change(id, catalog -> catalog.giveBack(requestId));
        if (action.equals(REVIEW)) leaveReview(user, requestId);
    }

    private void leaveReview(User user, UUID requestId) {
        screen.open(TITLE + " / Отзыв");
        screen.line("Как прошла сделка? Поставьте оценку от 1 до 5.");
        screen.line("");
        int stars = screen.menu("Назад", "Очень плохо", "Плохо", "Нормально", "Хорошо", "Отлично");
        if (stars == 0) return;
        screen.open(TITLE + " / Отзыв");
        screen.line("Напишите пару слов о сделке.");
        String comment = screen.ask("без комментария", line -> line);
        if (comment == null) return;
        change(user.id(), catalog -> catalog.review(requestId, stars, comment, null, ""));
        screen.notice("Спасибо, отзыв сохранён.");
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
        screen.line("");
    }

    private ItemView load(User user, UUID itemId) {
        return run(user.id(), catalog -> {
            Item item = catalog.find(itemId);
            return new ItemView(item, catalog.state(item), catalog.person(item.owner), catalog.busyDates(item));
        });
    }

    private <T> T run(UUID user, Function<GoodsCatalog, T> action) {
        return repository.transact(market -> {
            AccountProfile profile = profiles.findByUserId(user).orElseThrow();
            for (Member member : market.members.values()) {
                profiles.findByUserId(member.id).ifPresent(other ->
                        member.accountBlocked |= other.standing().status() == AccountStatus.BLOCKED);
            }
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

    private record ItemView(Item item, String state, String owner, List<Period> busy) {
    }

    private record DealView(Item item, Request request, String owner, String applicant) {
    }

    private static class Search {
        String word;
        String category;
        Offer need;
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
