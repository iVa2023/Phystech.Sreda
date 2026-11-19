package phystechsreda.controller;

import phystechsreda.model.*;
import phystechsreda.model.Marketplace.*;
import phystechsreda.repository.AccountRepository;
import phystechsreda.repository.MarketplaceRepository;
import phystechsreda.service.GoodsCatalog;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.*;
import java.util.function.*;

public final class GoodsController {
    private final Scanner input;
    private final MarketplaceRepository repository;
    private final AccountRepository profiles;
    private final Clock clock = Clock.systemDefaultZone();

    public GoodsController(Scanner input, MarketplaceRepository repository, AccountRepository profiles) {
        this.input = input;
        this.repository = repository;
        this.profiles = profiles;
    }

    private <T> T run(UUID user, Function<GoodsCatalog,T> action) {
        return repository.transact(m -> {
            AccountProfile p = profiles.findByUserId(user).orElseThrow();
            for (Member member : m.members.values()) {
                profiles.findByUserId(member.id).ifPresent(profile ->
                        member.accountBlocked |= profile.standing().status() == AccountStatus.BLOCKED);
            }
            var s = new GoodsCatalog(m,user,p.roles().contains(UserRole.MODERATOR),
                    p.emailVerified() && p.standing().canPublish(),p.emailVerified() && p.standing().canApply(),clock);
            s.tick();
            return action.apply(s);
        });
    }

    public void open(UUID user) {
        System.out.println("""
                Барахолка. Введите команду из списка. esc — назад.
                1 Поиск   2 Карточка   3 Новая вещь   4 Изменить   5 Опубликовать
                6 Скрыть   7 Удалить   8 Бронь   9 Покупка   10 Обмен
                11 Принять заявку   12 Отклонить   13 Отменить   14 Выдал/получил
                15 Вернул/принял   16 Получил залог   17 Получил залог обратно
                18 Запросить продление   19 Одобрить продление   20 Отказать в продлении
                21 Закрыть даты   22 Открыть даты   23 Сломана   24 Отремонтирована
                25 Оставить отзыв   26 Подать жалобу   27 Добавить/убрать избранное
                28 Подписаться/отписаться   29 Настроить уведомления
                30 Ищу вещь   31 Ищут   32 Предложить вещь   33 Нашёл
                34 Повторная проверка объявления   35 Перенести бронь события
                36 Исправить описание или фото
                Разделы: вещи, аренда, покупки, входящие, история, избранное, подписки, уведомления
                Модерация: 40 Очередь   41 Закрыть спор   42 Скрыть   43 Одобрить   44 Заблокировать
                45 Урегулировать спор о возврате вещи и залоге
                """);
        while (true) {
            String cmd;
            try { cmd = read("Барахолка > "); } catch (Back e) { return; }
            try {
                Object result = run(user, command(cmd));
                display(result);
            } catch (Back e) {
                System.out.println("Действие отменено.");
            } catch (IllegalArgumentException | IllegalStateException | DateTimeException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    public String reputation(UUID viewer, UUID target) {
        return run(viewer, s -> s.reputation(target));
    }
    public void fromEvent(UUID user) {
        try {
            var events = run(user, GoodsCatalog::events);
            if (events.isEmpty()) { System.out.println("Нет своих действующих событий."); return; }
            display(events);
            UUID event = id("ID события");
            display(run(user,s -> s.search(new GoodsCatalog.Filter("",Offer.RENT,"",null,null,"","",null))));
            UUID item = item();
            Period dates = period();
            display(run(user,s -> s.request(item,Action.RENT,dates,null,event)));
        } catch (Back e) { System.out.println("Действие отменено."); }
        catch (DateTimeException e) { System.out.println("Введите даты в формате ГГГГ-ММ-ДД."); }
        catch (IllegalArgumentException | IllegalStateException e) { System.out.println(e.getMessage()); }
    }
    private void display(Object value) {
        if (value instanceof Collection<?> rows) {
            if (rows.isEmpty()) System.out.println("Пока пусто.");
            rows.forEach(System.out::println);
        } else System.out.println(value);
    }
    private static Function<GoodsCatalog,Object> change(Consumer<GoodsCatalog> mutate) {
        return s -> { mutate.accept(s); return "Сохранено."; };
    }
    private Function<GoodsCatalog,Object> command(String cmd) {
        return switch (cmd.toLowerCase(Locale.ROOT)) {
            case "1" -> {
                String q = read("Название (пусто — любое): ");
                Offer offer = option("Тип",Offer.class,true);
                String category = read("Категория (любая — пусто): ");
                Terms terms = option("Условия",Terms.class,true);
                BigDecimal max = amount("Максимальная сумма (пусто — любая): ");
                String building = read("Корпус (можно пусто): "), floor = read("Этаж (можно пусто): ");
                var f = new GoodsCatalog.Filter(q,offer,category,terms,max,building,floor,optionalPeriod());
                yield s -> s.search(f);
            }
            case "2" -> { UUID id = item(); yield s -> s.card(id); }
            case "3", "4" -> {
                UUID id = cmd.equals("4") ? item() : null;
                Card c = card();
                yield s -> s.saveCard(id,c);
            }
            case "5" -> { UUID id = item(); yield change(s -> s.publish(id)); }
            case "6","7" -> { UUID id = item(); yield change(s -> s.hide(id,cmd.equals("7"))); }
            case "8","9","10" -> {
                UUID id = item();
                Action a = switch (cmd) { case "8" -> Action.RENT; case "9" -> Action.BUY; default -> Action.SWAP; };
                Period p = a == Action.RENT ? period() : null;
                UUID other = a == Action.SWAP ? id("ID своей вещи") : null;
                yield s -> s.request(id,a,p,other,null);
            }
            case "11","12" -> { UUID id = request(); yield change(s -> s.decide(id,cmd.equals("11"))); }
            case "13" -> { UUID id = request(); yield change(s -> s.cancel(id)); }
            case "14" -> { UUID id = request(); yield change(s -> s.handover(id)); }
            case "15" -> { UUID id = request(); yield change(s -> s.giveBack(id)); }
            case "16","17" -> { UUID id = request(); yield change(s -> s.deposit(id,cmd.equals("17"))); }
            case "18","19","20" -> {
                UUID id = request(); LocalDate date = cmd.equals("18") ? date("Новая дата возврата") : null;
                yield change(s -> s.extension(id,date,cmd.equals("19")));
            }
            case "21","22" -> { UUID id = item(); Period p = period(); yield change(s -> s.calendar(id,p,cmd.equals("21"))); }
            case "23","24" -> { UUID id = item(); yield change(s -> s.repair(id,cmd.equals("23"))); }
            case "25" -> {
                UUID id = request(); int stars = number("Оценка участника 1–5: ");
                String comment = read("Комментарий: "), n = read("Оценка самой вещи 1–5 (арендатор, иначе пусто): ");
                Integer itemStars = n.isEmpty() ? null : toInt(n);
                String note = itemStars == null ? "" : read("Отзыв о вещи: ");
                yield change(s -> s.review(id,stars,comment,itemStars,note));
            }
            case "26" -> {
                UUID item = optionalId("ID вещи (жалоба на задание — пусто): ");
                String target = read("ID сделки/задания (для жалобы на вещь — пусто): ");
                UUID subject = target.isEmpty() ? item : toId(target);
                String reason = read("Причина: ");
                yield s -> s.complaint(item,subject,reason);
            }
            case "27" -> { UUID id = item(); yield change(s -> s.favorite(id)); }
            case "28" -> { String q = read("Категория или поисковая фраза: "); yield change(s -> s.subscribe(q)); }
            case "29" -> { boolean mute = yes("Отключить необязательные уведомления?"); yield change(s -> s.mute(mute)); }
            case "30" -> {
                String desc = read("Что ищете? "); Period dates = optionalPeriod(); String terms = read("Желаемые условия: ");
                yield s -> s.wanted(desc,dates,terms);
            }
            case "31" -> GoodsCatalog::wantedList;
            case "32" -> { UUID w = id("ID запроса «Ищу»"), i = item(); yield change(s -> s.reply(w,i)); }
            case "33" -> { UUID id = id("ID запроса «Ищу»"); yield change(s -> s.found(id)); }
            case "34" -> { UUID id = item(); yield change(s -> s.resubmit(id)); }
            case "35" -> { UUID id = request(); Period p = period(); yield change(s -> s.reschedule(id,p)); }
            case "36" -> {
                UUID id = item();
                String description = read("Новое описание (пусто — сохранить текущее): ");
                String photo = read("Новое фото (пусто — сохранить текущее): ");
                yield change(s -> s.correctPresentation(id,description,photo));
            }
            case "40" -> GoodsCatalog::moderation;
            case "41" -> { UUID i = optionalId("ID вещи (для задания — пусто): "), c = id("ID жалобы"); String why = read("Решение: "); yield change(s -> s.resolve(i,c,why)); }
            case "42","43" -> { UUID i = item(); String why = read("Причина: "); yield change(s -> s.moderate(i,cmd.equals("42"),why)); }
            case "44" -> { UUID id = id("ID пользователя"); String why = read("Причина: "); yield change(s -> s.block(id,why)); }
            case "45" -> {
                UUID i = item(), c = id("ID жалобы"); String why = read("Решение по возврату: ");
                DepositDecision outcome = option("Залог: возвращён (RETURNED), предстоит вернуть (REFUND_DUE), удержан (RETAINED)",
                        DepositDecision.class,false);
                yield change(s -> s.settle(i,c,why,outcome));
            }
            case "вещи","аренда","покупки","входящие","история","избранное","подписки","уведомления" ->
                    s -> s.dashboard(cmd.toLowerCase(Locale.ROOT));
            default -> throw new IllegalArgumentException("Неизвестная команда барахолки.");
        };
    }
    private Card card() {
        String title = read("Название: "), desc = read("Описание: "), category = read("Категория: ");
        String condition = read("Состояние: "), photo = read("Ссылка или путь к фото: ");
        Offer offer = option("RENT — аренда, SALE — продажа, BOTH — оба",Offer.class,false);
        Terms terms = offer == Offer.SALE ? Terms.FREE : option("FREE — бесплатно, FEE — плата, DEPOSIT — залог",Terms.class,false);
        BigDecimal rental = terms == Terms.FREE ? null : amount("Плата или залог в рублях: ");
        BigDecimal price = offer == Offer.RENT ? null : amount("Цена продажи в рублях: ");
        return new Card(title,desc,category,condition,offer,terms,rental,price,photo,
                read("Корпус: "),read("Этаж: "),read("Комната: "),number("Минимальный рейтинг (0–5): "));
    }
    private <E extends Enum<E>> E option(String name, Class<E> type, boolean optional) {
        String v = read(name + " " + Arrays.toString(type.getEnumConstants()) + (optional ? " (можно пусто)" : "") + ": ");
        if (optional && v.isEmpty()) return null;
        try {
            return Enum.valueOf(type,v.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Выберите одно из значений в квадратных скобках.");
        }
    }
    private boolean yes(String label) {
        return switch (read(label + " (да/нет): ").toLowerCase(Locale.ROOT)) {
            case "да" -> true; case "нет" -> false; default -> throw new IllegalArgumentException("Введите да или нет.");
        };
    }
    private BigDecimal amount(String label) {
        String v = read(label);
        if (v.isEmpty()) return null;
        try {
            return new BigDecimal(v.replace(',','.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Введите число, например: 300");
        }
    }
    private Period optionalPeriod() { return yes("Указать даты?") ? period() : null; }
    private Period period() { return new Period(date("С даты"),date("По дату включительно")); }
    private LocalDate date(String label) {
        try {
            return LocalDate.parse(read(label + " (ГГГГ-ММ-ДД): "));
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Введите дату в виде ГГГГ-ММ-ДД, например: 2026-12-01");
        }
    }
    private int number(String label) { return toInt(read(label)); }
    private int toInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Введите целое число.");
        }
    }
    private UUID toId(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Некорректный ID. Скопируйте его из списка.");
        }
    }
    private UUID request() { return id("ID заявки"); }
    private UUID item() { return id("ID вещи"); }
    private UUID id(String label) { return toId(read(label + ": ")); }
    private UUID optionalId(String prompt) {
        String value = read(prompt);
        return value.isEmpty() ? null : toId(value);
    }
    private String read(String prompt) {
        System.out.print(prompt);
        if (!input.hasNextLine()) throw new Back();
        String value = input.nextLine().strip();
        if (value.equalsIgnoreCase("esc")) throw new Back();
        return value;
    }
    private static final class Back extends RuntimeException {}
}
