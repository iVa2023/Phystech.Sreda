package phystechsreda.service;

import phystechsreda.model.ListingStatus;
import phystechsreda.model.Marketplace;
import phystechsreda.model.Marketplace.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static phystechsreda.model.Marketplace.Stage.*;

/** Operations on the marketplace snapshot inside one repository transaction. */
public class GoodsService {
    protected final Marketplace market;
    protected final UUID actor;
    protected final boolean moderator;
    private final boolean canPublish, canApply;
    protected final Instant now;
    protected final LocalDate today;

    public GoodsService(Marketplace market, UUID actor, boolean moderator, boolean canPublish,
                        boolean canApply, Clock clock) {
        this.market = market;
        this.actor = actor;
        this.moderator = moderator;
        this.canPublish = canPublish;
        this.canApply = canApply;
        now = clock.instant();
        today = LocalDate.now(clock);
    }

    protected static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
    protected Member member(UUID id) {
        Member m = market.members.get(id);
        require(m != null, "Пользователь не найден.");
        return m;
    }
    protected Item item(UUID id) {
        Item i = market.items.get(id);
        require(i != null, "Вещь не найдена.");
        return i;
    }
    protected Item own(UUID id) {
        Item i = item(id);
        require(i.owner.equals(actor), "Доступно только владельцу.");
        return i;
    }
    protected void eligible(boolean publishing) {
        Member m = member(actor);
        require(!m.blocked && !m.accountBlocked && (publishing ? canPublish : canApply),
                "Нет допуска. Проверьте подтверждение почты и ограничения аккаунта.");
    }
    protected void notify(UUID who, String text, boolean mandatory) {
        Member m = member(who);
        if (mandatory || !m.muted) m.messages.add(now + " " + text);
    }
    private void both(Item i, Request r, String message, boolean mandatory) {
        String text = i.card.title() + " [" + r.id + "] " + message;
        notify(i.owner, text, mandatory);
        notify(r.applicant, text, mandatory);
    }

    public UUID saveCard(UUID id, Card card) {
        eligible(true);
        Item i = id == null ? new Item() : own(id);
        require(!i.sold && !i.removed, "Карточка закрыта.");
        if (id != null && committed(i)) {
            require(i.moderatorHidden && i.card.withPresentation(card.description(),card.photo()).equals(card),
                    "При действующей сделке для повторной проверки можно изменить только описание и фото.");
        }
        for (String field : List.of(card.title(), card.description(), card.category(), card.condition(),
                card.photo(), card.building(), card.floor(), card.room())) require(!field.isBlank(), "Заполните поля карточки.");
        require(card.title().length() <= 200 && card.condition().length() <= 30, "Слишком длинное название или состояние.");
        require(card.minimumRating() >= 0 && card.minimumRating() <= 5, "Порог рейтинга от 0 до 5.");
        if (card.offer() != Offer.RENT) money(card.price(), "цену продажи");
        if (card.offer() != Offer.SALE && card.terms() != Terms.FREE) money(card.rentAmount(), "плату или залог");
        if (id == null) {
            i.id = UUID.randomUUID();
            i.owner = actor;
            i.status = ListingStatus.DRAFT;
            market.items.put(i.id, i);
        } else if (!i.card.equals(card)) {
            if (i.moderatorHidden && i.hiddenCard == null) i.hiddenCard = i.card;
            i.awaitingReview = false;
            declinePending(i, null);
        }
        i.setCard(card);
        return i.id;
    }
    private static void money(BigDecimal value, String field) {
        require(value != null && value.signum() >= 0 && value.stripTrailingZeros().scale() <= 2
                && value.compareTo(new BigDecimal("9999999999.99")) <= 0, "Проверьте " + field + ".");
    }
    public void correctPresentation(UUID id, String description, String photo) {
        Card current = own(id).card;
        saveCard(id,current.withPresentation(description.isBlank() ? current.description() : description,
                photo.isBlank() ? current.photo() : photo));
    }
    public void publish(UUID id) {
        eligible(true);
        Item i = own(id);
        require(!i.removed && !i.sold && !i.broken && !i.moderatorHidden && i.status != ListingStatus.PUBLISHED,
                "Публикация недоступна.");
        require(!i.photo.isBlank() && !i.room.isBlank(), "Заполните фото и адрес в карточке.");
        i.status = ListingStatus.PUBLISHED;
        announceAvailable(i, true);
    }
    public void hide(UUID id, boolean delete) {
        Item i = own(id);
        require(!delete || !committed(i), "Сначала завершите или отмените сделку.");
        i.status = ListingStatus.ARCHIVED;
        i.removed |= delete;
        declinePending(i, null);
    }
    protected boolean visible(Item i) {
        Member owner = member(i.owner);
        return i.status == ListingStatus.PUBLISHED && !i.sold && !i.removed && !i.moderatorHidden
                && !i.broken && !owner.blocked && !owner.accountBlocked;
    }
    private boolean involves(Item target, Item primary, Request r) {
        return primary.id.equals(target.id) || target.id.equals(r.offeredItem);
    }
    protected boolean committed(Item i) {
        return market.items.values().stream().anyMatch(p -> p.requests.values().stream()
                .anyMatch(r -> involves(i,p,r) && r.reserved()));
    }
    protected boolean available(Item i, Period dates, Request except) {
        if (dates != null && i.closed.stream().anyMatch(dates::overlaps)) return false;
        for (Item primary : market.items.values()) for (Request r : primary.requests.values()) {
            if (r == except || !r.reserved() || !involves(i, primary, r)) continue;
            if (dates == null || r.action != Action.RENT || dates.overlaps(r.dates)
                    || (r.held() && today.isAfter(r.dates.until()))) return false;
        }
        return true;
    }
    protected double rating(UUID who) {
        var scores = market.items.values().stream().flatMap(i -> i.requests.values().stream()
                .filter(r -> i.owner.equals(who) || r.applicant.equals(who))
                .map(r -> r.reviews.get(i.owner.equals(who) ? r.applicant : i.owner)))
                .filter(Objects::nonNull).mapToInt(Rating::stars);
        return scores.average().orElse(0);
    }

    public UUID request(UUID id, Action action, Period dates, UUID offered, UUID event) {
        eligible(false);
        Item i = item(id);
        require(visible(i) && !actor.equals(i.owner), "Выберите чужую опубликованную вещь.");
        require(rating(actor) >= i.minimumRating, "Рейтинг ниже порога владельца.");
        Request r = new Request();
        r.action = action;
        r.applicant = actor;
        r.dates = dates;
        r.offeredItem = offered;
        r.event = event;
        r.submitted = now.toEpochMilli();
        if (action == Action.RENT) {
            require(i.offer != Offer.SALE && dates != null && !dates.from().isBefore(today), "Проверьте тип и даты аренды.");
            r.deposit = i.terms == Terms.DEPOSIT ? i.rentAmount : null;
        } else {
            require(i.offer != Offer.RENT && dates == null, "Вещь недоступна для покупки.");
        }
        if (action == Action.SWAP) {
            Item other = own(offered);
            require(visible(other) && available(other, null, null),
                    "Предложенная вещь занята или недоступна для обмена.");
        }
        if (event != null) {
            Event e = market.events.get(event);
            require(action == Action.RENT && e != null && e.owner().equals(actor) && !e.status().equals("ARCHIVED"),
                    "Выберите своё действующее событие.");
            r.eventVersion = e.version();
        }
        Request rented = buyout(i,r);
        if (rented != null) r.buyoutRental = rented.id;
        require(available(i, dates, rented), "Вещь занята или период закрыт.");
        require(i.requests.values().stream().noneMatch(p -> p.stage == PENDING && p.applicant.equals(actor)
                && p.action == action && Objects.equals(p.dates,dates) && Objects.equals(p.offeredItem,offered)),
                "Такой запрос уже отправлен.");
        i.requests.put(r.id, r);
        both(i,r,"Новый запрос " + action,false);
        return r.id;
    }
    private Request buyout(Item i, Request r) {
        if (r.action != Action.BUY) return null;
        Request rental = i.requests.values().stream().filter(p -> p.held() && p.applicant.equals(r.applicant)).findFirst().orElse(null);
        require(r.buyoutRental == null || rental != null && rental.id.equals(r.buyoutRental), "Аренда для выкупа уже завершена.");
        require(rental == null || !openDispute(i,rental), "По аренде открыт спор. Выкуп возможен после решения модератора.");
        return rental;
    }
    protected record Booking(Item item, Request request) {}
    protected Booking booking(UUID id) {
        for (Item i : market.items.values()) if (i.requests.containsKey(id)) return new Booking(i,i.requests.get(id));
        throw new IllegalArgumentException("Заявка не найдена.");
    }
    private void transition(Item i, Request r, Stage next) {
        r.stage = next;
        both(i,r,"Статус: " + next,false);
    }
    private void declinePending(Item target, Request accepted) {
        for (Item i : market.items.values()) for (Request r : i.requests.values()) {
            if (r.stage != PENDING || !involves(target,i,r)) continue;
            if (accepted == null || accepted.action != Action.RENT || r.action != Action.RENT
                    || accepted.dates.overlaps(r.dates)) transition(i,r,DECLINED);
        }
    }
    public void decide(UUID id, boolean yes) {
        Booking b = booking(id);
        Item i = own(b.item.id);
        Request r = b.request;
        if (r.stage == APPROVED && r.proposedDates != null) {
            if (yes) {
                eligible(true);
                Event event = market.events.get(r.event);
                require(event != null && !event.status().equals("ARCHIVED"), "Событие отменено.");
                require(!r.proposedDates.from().isBefore(today) && available(i,r.proposedDates,r),
                        "Предложенные даты больше недоступны.");
                r.dates = r.proposedDates;
                declinePending(i,r);
            }
            r.proposedDates = null;
            both(i,r,yes ? "Перенос подтверждён: " + r.dates : "Перенос отклонён. Сохранены даты: " + r.dates,false);
            return;
        }
        require(r.stage == PENDING, "Запрос уже обработан.");
        if (!yes) { transition(i,r,DECLINED); return; }
        eligible(true);
        require(visible(i) && !member(r.applicant).blocked && !member(r.applicant).accountBlocked
                && available(i,r.dates,buyout(i,r)), "Предмет или участник недоступен.");
        if (r.action == Action.RENT) require(!today.isAfter(r.dates.until()), "Срок аренды уже прошёл.");
        require(rating(r.applicant) >= i.minimumRating, "Рейтинг ниже порога владельца.");
        if (r.offeredItem != null) {
            Item other = item(r.offeredItem);
            require(visible(other) && available(other,null,null), "Вторая вещь недоступна.");
        }
        transition(i,r,APPROVED);
        declinePending(i,r);
        if (r.offeredItem != null) declinePending(item(r.offeredItem),r);
    }
    public void cancel(UUID id) {
        Booking b = booking(id);
        Request r = b.request;
        require((actor.equals(r.applicant) || actor.equals(b.item.owner)) && (r.stage == PENDING || r.stage == APPROVED),
                "Отмена недоступна.");
        require(!r.depositPaid || r.depositReturned, "Сначала верните переданный залог.");
        cancelReservation(b.item,r);
    }
    private void cancelReservation(Item i, Request r) {
        boolean reserved = r.stage == APPROVED;
        transition(i,r,CANCELLED);
        if (!reserved) return;
        if (r.dates != null) {
            LocalDate first = r.dates.from().isBefore(today) ? today : r.dates.from();
            if (!first.isAfter(r.dates.until()) && visible(i) && available(i,new Period(first,r.dates.until()),null))
                announce(i,false,"Освободились даты " + first + " — " + r.dates.until() + ": ");
        } else announceAvailable(i,false);
        if (r.offeredItem != null) announceAvailable(item(r.offeredItem),false);
    }
    private void announceAvailable(Item i, boolean fresh) {
        if (!visible(i) || (!fresh && !available(i,new Period(today,today),null))) return;
        announce(i,fresh,fresh ? "Опубликована вещь: " : "Вещь снова свободна: ");
    }
    private void announce(Item i, boolean fresh, String prefix) {
        for (Member m : market.members.values()) {
            if (m.id.equals(i.owner)) continue;
            if (m.favorites.contains(i.id) || (fresh && m.subscriptions.stream().anyMatch(q -> matches(i,q))))
                notify(m.id,prefix + i.card.title() + " " + i.id,false);
        }
    }
    protected boolean matches(Item i,String query) {
        return (i.card.title() + " " + i.card.category()).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }
    public void handover(UUID id) {
        Booking b = booking(id);
        Item i = b.item;
        Request r = b.request;
        require(r.stage == APPROVED && (actor.equals(i.owner) || actor.equals(r.applicant)), "Передача недоступна.");
        require(!member(i.owner).blocked && !member(i.owner).accountBlocked && !member(r.applicant).blocked
                && !member(r.applicant).accountBlocked, "Обратитесь к модератору.");
        if (r.action == Action.RENT) {
            require(!today.isBefore(r.dates.from()) && !today.isAfter(r.dates.until()), "Сегодня вне срока выдачи.");
            require(i.requests.values().stream().noneMatch(Request::held), "Предыдущая вещь ещё не возвращена.");
        }
        require(r.deposit == null || (r.depositPaid && !r.depositReturned),"Сначала подтвердите передачу залога.");
        Request rented = buyout(i,r);
        if (rented != null) require(rented.deposit == null || rented.depositReturned, "Сначала верните залог арендатора.");
        r.proposedDates = null;
        if (actor.equals(i.owner)) r.ownerHanded = true; else r.partnerReceived = true;
        if (!r.ownerHanded || !r.partnerReceived) return;
        if (r.action == Action.RENT) transition(i,r,ISSUED);
        else {
            if (rented != null) transition(i,rented,RETURNED);
            transition(i,r,SOLD);
            sold(i);
            if (r.offeredItem != null) sold(item(r.offeredItem));
        }
    }
    private void sold(Item i) {
        i.sold = true;
        i.status = ListingStatus.ARCHIVED;
        declinePending(i,null);
    }
    public void deposit(UUID id, boolean refund) {
        Booking b = booking(id);
        require(actor.equals(refund ? b.request.applicant : b.item.owner), "Отметку делает получатель залога.");
        require(b.request.deposit != null, "Залог не предусмотрен.");
        if (refund) {
            require(b.request.depositPaid && b.request.depositDecision != DepositDecision.RETAINED
                    && (b.request.held() || b.request.stage == APPROVED || b.request.stage == CANCELLED
                    || b.request.depositDecision == DepositDecision.REFUND_DUE)
                    && !openDispute(b.item,b.request), "Залог удерживается до разрешения спора.");
            b.request.depositReturned = true;
            if (b.request.depositDecision == DepositDecision.REFUND_DUE) b.request.depositDecision = DepositDecision.RETURNED;
        } else {
            require(b.request.stage == APPROVED, "Заявка не подтверждена.");
            b.request.depositPaid = true;
            b.request.depositReturned = false;
        }
    }
    private boolean openDispute(Item i, Request r) {
        return i.complaints.values().stream().anyMatch(c -> r.id.equals(c.subject) && c.resolution == null);
    }
    public void giveBack(UUID id) {
        Booking b = booking(id);
        Request r = b.request;
        require(r.held() && !openDispute(b.item,r), "Возврат недоступен до выдачи или разрешения спора.");
        if (actor.equals(r.applicant)) r.partnerReturned = true;
        else {
            require(actor.equals(b.item.owner),"Только участники сделки.");
            require(r.deposit == null || r.depositReturned,"Подтвердите возврат залога.");
            r.ownerAccepted = true;
        }
        if (r.partnerReturned && r.ownerAccepted) {
            transition(b.item,r,RETURNED);
            announceAvailable(b.item,false);
        }
    }
    public void extension(UUID id, LocalDate end, boolean approve) {
        Booking b = booking(id);
        Request r = b.request;
        require(r.action == Action.RENT && r.reserved() && !today.isAfter(r.dates.until()), "Срок продления истёк.");
        if (end != null) require(actor.equals(r.applicant),"Запрашивает арендатор.");
        else {
            require(actor.equals(b.item.owner) && r.extension != null, "Нет запроса на продление.");
            if (!approve) { r.extension = null; both(b.item,r,"Продление отклонено",false); return; }
            end = r.extension;
        }
        Period extended = new Period(r.dates.from(),end);
        require(end.isAfter(r.dates.until()) && available(b.item,extended,r),"Новый срок занят или закрыт.");
        if (actor.equals(r.applicant)) r.extension = end;
        else { r.dates = extended; r.extension = null; declinePending(b.item,r); }
        both(b.item,r,"Продление до " + end + (r.extension == null ? " подтверждено" : " запрошено"),false);
    }
    public void reschedule(UUID id, Period period) {
        Booking b = booking(id);
        Request r = b.request;
        eligible(false);
        require(actor.equals(r.applicant) && r.event != null && (r.stage == PENDING || r.stage == APPROVED)
                && !r.ownerHanded && !r.partnerReceived, "Перенос этой брони недоступен.");
        Event e = market.events.get(r.event);
        require(e != null && !e.status().equals("ARCHIVED") && !period.from().isBefore(today)
                && available(b.item,period,r), "Событие или новые даты недоступны.");
        if (r.stage == APPROVED) {
            r.proposedDates = period;
            r.rescheduleRequestedAt = now.toEpochMilli();
        } else {
            r.dates = period;
            r.submitted = now.toEpochMilli();
        }
        r.eventVersion = e.version();
        both(b.item,r,"Новые даты требуют подтверждения: " + period,false);
    }
    public void calendar(UUID id, Period period, boolean close) {
        Item i = own(id);
        if (close) {
            require(available(i,period,null),"Период занят или уже закрыт.");
            i.closed.add(period);
        } else require(i.closed.remove(period),"Укажите точный закрытый период.");
    }
    public void repair(UUID id, boolean broken) {
        Item i = own(id);
        require(!i.sold && !i.removed && i.broken != broken,"Статус уже установлен или вещь закрыта.");
        i.broken = broken;
        if (!broken) { announceAvailable(i,false); return; }
        declinePending(i,null);
        for (Item primary : market.items.values()) for (Request r : primary.requests.values()) {
            if (!involves(i,primary,r)) continue;
            if (r.stage == APPROVED) cancelReservation(primary,r);
            if (r.held() && !openDispute(primary,r)) complaint(primary.id,r.id,"Поломка во время аренды");
        }
    }

    public void review(UUID id, int stars, String comment, Integer itemStars, String itemComment) {
        Booking b = booking(id);
        Request r = b.request;
        require(r.finished() && (actor.equals(b.item.owner) || actor.equals(r.applicant)), "Нужна завершённая сделка.");
        require(!r.reviews.containsKey(actor) && stars >= 1 && stars <= 5,"Допустим один отзыв с оценкой 1–5.");
        if (itemStars != null) {
            require(r.action == Action.RENT && actor.equals(r.applicant) && itemStars >= 1 && itemStars <= 5,
                    "Оценку вещи 1–5 оставляет арендатор.");
            r.itemReview = new Rating(itemStars,itemComment);
        }
        r.reviews.put(actor,new Rating(stars,comment));
        notify(actor.equals(b.item.owner) ? r.applicant : b.item.owner,"Новый отзыв по сделке " + id,false);
    }

    public UUID complaint(UUID itemId, UUID subject, String reason) {
        require(!reason.isBlank(),"Укажите причину.");
        if (itemId == null) {
            require(market.tasks.contains(subject),"Задание не найдено.");
            Complaint c = new Complaint();
            c.reporter = actor; c.subject = subject; c.reason = reason;
            member(actor).taskComplaints.put(c.id,c);
            notify(actor,"Жалоба на задание принята: " + c.id,true);
            return c.id;
        }
        Item i = item(itemId);
        Request r = i.requests.get(subject);
        require((r != null && (actor.equals(i.owner) || actor.equals(r.applicant))) ||
                (visible(i) && subject.equals(i.id)),"Объект жалобы недоступен.");
        Complaint c = new Complaint();
        c.reporter = actor; c.subject = subject; c.reason = reason;
        i.complaints.put(c.id,c);
        if (r != null) both(i,r,"Открыт спор: " + reason,true);
        else notify(i.owner,"Жалоба: " + reason,true);
        return c.id;
    }
    public void resolve(UUID itemId, UUID complaintId, String reason) {
        require(moderator && !reason.isBlank(),"Нужны права модератора и решение.");
        if (itemId == null) {
            for (Member m : market.members.values()) {
                Complaint c = m.taskComplaints.get(complaintId);
                if (c == null || c.resolution != null) continue;
                c.resolution = reason;
                notify(m.id,"Решение по жалобе " + complaintId + ": " + reason,true);
                return;
            }
            throw new IllegalArgumentException("Открытая жалоба не найдена.");
        }
        Item i = item(itemId);
        Complaint c = i.complaints.get(complaintId);
        require(c != null && c.resolution == null,"Спор не найден или закрыт.");
        c.resolution = reason;
        Request r = i.requests.get(c.subject);
        if (r != null) both(i,r,"Решение: " + reason,true);
        else { notify(c.reporter,reason,true); notify(i.owner,reason,true); }
    }
    public void settle(UUID itemId, UUID complaintId, String decision, boolean refund) {
        settle(itemId,complaintId,decision,refund ? DepositDecision.RETURNED : DepositDecision.RETAINED);
    }
    public void settle(UUID itemId, UUID complaintId, String decision, DepositDecision depositDecision) {
        require(moderator, "Требуются права модератора.");
        Item i = item(itemId);
        Complaint c = i.complaints.get(complaintId);
        require(c != null && c.resolution == null, "Нет открытого спора.");
        Request r = i.requests.get(c.subject);
        require(r != null && (r.held() || r.depositPaid && (r.stage == APPROVED || r.stage == CANCELLED)),
                "Нужна выдача вещи или переданный залог.");
        require(!r.depositReturned || depositDecision == DepositDecision.RETURNED, "Залог уже возвращён.");
        String outcome = r.deposit == null ? "" : switch (depositDecision) {
            case RETURNED -> " Залог возвращён.";
            case REFUND_DUE -> " Ожидается возврат залога.";
            case RETAINED -> " Залог удержан.";
        };
        require(!decision.isBlank(),"Опишите основание решения.");
        resolve(itemId,complaintId,decision + outcome);
        if (r.deposit != null) {
            r.depositDecision = depositDecision;
            r.depositReturned = depositDecision == DepositDecision.RETURNED;
        }
        if (!r.held()) {
            if (r.stage == APPROVED) cancelReservation(i,r);
            return;
        }
        r.partnerReturned = true;
        r.ownerAccepted = true;
        transition(i,r,RETURNED);
        announceAvailable(i,false);
    }
    public void moderate(UUID id, boolean hide, String reason) {
        require(moderator && !reason.isBlank(),"Нужны полномочия и причина.");
        Item i = item(id);
        require(hide || i.awaitingReview,"Нет запроса на повторную проверку.");
        i.moderatorHidden = hide;
        i.hiddenCard = hide ? i.card : null;
        i.awaitingReview = false;
        if (hide) declinePending(i,null); else announceAvailable(i,true);
        notify(i.owner,"Решение по объявлению " + id + ": " + reason,true);
    }
    public void resubmit(UUID id) {
        Item i = own(id);
        require(i.moderatorHidden, "Объявление не скрыто модератором.");
        require(i.hiddenCard != null && !i.hiddenCard.equals(i.card), "Сначала исправьте карточку.");
        i.awaitingReview = true;
    }
    public void block(UUID user, String reason) {
        require(moderator && !actor.equals(user) && !reason.isBlank(),"Нужны полномочия и причина.");
        member(user).blocked = true;
        notify(user,"Блокировка барахолки: " + reason,true);
        for (Item i : market.items.values()) for (Request r : i.requests.values()) {
            if ((i.owner.equals(user) || r.applicant.equals(user)) && (r.reserved() || r.stage == PENDING))
                both(i,r,"Участник заблокирован. По передаче и залогу обратитесь к модератору.",true);
        }
    }
    public void tick() {
        for (Item i : market.items.values()) for (Request r : i.requests.values()) {
            if (r.stage == APPROVED && r.proposedDates != null
                    && now.toEpochMilli() - r.rescheduleRequestedAt >= Duration.ofHours(24).toMillis()) {
                r.proposedDates = null;
                both(i,r,"Время подтверждения переноса истекло. Сохранены даты: " + r.dates,false);
            }
            if (r.stage == PENDING && now.toEpochMilli() - r.submitted >= Duration.ofHours(24).toMillis())
                transition(i,r,DECLINED);
            if (r.action != Action.RENT || !(r.reserved() || r.stage == PENDING)) continue;
            if (r.stage == APPROVED && today.equals(r.dates.from())) reminder(i,r,"Сегодня выдача",false);
            if (r.held() && today.plusDays(1).equals(r.dates.until())) reminder(i,r,"Завтра возврат",false);
            if (today.isAfter(r.dates.until())) {
                r.extension = null;
                if (r.held()) {
                    r.stage = OVERDUE;
                    reminder(i,r,"Просрочка " + today,true);
                }
            }
            if (r.event != null) {
                Event e = market.events.get(r.event);
                String version = e == null || e.status().equals("ARCHIVED") ? "отменено" : e.version();
                // Older bookings stored only the start and location; establish the expanded baseline.
                if (e != null && !e.status().equals("ARCHIVED") && (e.starts() + " " + e.location()).equals(r.eventVersion))
                    r.eventVersion = version;
                if (!version.equals(r.eventVersion)) {
                    notify(r.applicant,"Событие изменилось. Можно оставить бронь, отменить её или запросить новые даты: " + r.id,false);
                    r.eventVersion = version;
                }
            }
        }
    }
    private void reminder(Item i, Request r, String message, boolean mandatory) {
        if (r.reminders.add(message + " " + r.dates)) both(i,r,message,mandatory);
    }
}
