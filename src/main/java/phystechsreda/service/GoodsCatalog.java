package phystechsreda.service;

import phystechsreda.model.Marketplace;
import phystechsreda.model.Marketplace.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.*;

/** Catalogue, personal views and discovery actions for the signed-in user. */
public final class GoodsCatalog extends GoodsService {
    public GoodsCatalog(Marketplace market, UUID actor, boolean moderator, boolean publish, boolean apply, Clock clock) {
        super(market,actor,moderator,publish,apply,clock);
    }
    public record Filter(String title, Offer offer, String category, Terms terms, BigDecimal maxPrice,
                         String building, String floor, Period dates) {}
    public List<String> search(Filter f) {
        List<String> rows = new ArrayList<>();
        for (Item i : market.items.values()) {
            if (!visible(i) || !i.card.title().toLowerCase(Locale.ROOT).contains(f.title().toLowerCase(Locale.ROOT))) continue;
            if (!f.category().isBlank() && !i.card.category().equalsIgnoreCase(f.category())) continue;
            if (!f.building().isBlank() && !i.building.equalsIgnoreCase(f.building())) continue;
            if (!f.floor().isBlank() && !i.floor.equals(f.floor())) continue;
            boolean rent = i.offer != Offer.SALE && f.offer() != Offer.SALE;
            boolean sale = i.offer != Offer.RENT && f.offer() != Offer.RENT;
            if (f.offer() == Offer.BOTH && i.offer != Offer.BOTH) continue;
            if (f.terms() != null || f.dates() != null) sale = false;
            if (f.terms() != null && f.terms() != i.terms) rent = false;
            if (f.maxPrice() != null) {
                sale &= i.card.price() != null && i.card.price().compareTo(f.maxPrice()) <= 0;
                rent &= i.rentAmount == null || i.rentAmount.compareTo(f.maxPrice()) <= 0;
            }
            if (f.dates() != null && !available(i,f.dates(),null)) rent = false;
            if (rent || sale) rows.add(summary(i));
        }
        return rows;
    }
    private String summary(Item i) {
        String state = i.sold ? "Продана" : i.broken ? "Сломана" : i.moderatorHidden ? "Скрыта модератором"
                : i.status != phystechsreda.model.ListingStatus.PUBLISHED ? i.status.toString()
                : i.requests.values().stream().anyMatch(Request::held) ? "На руках" : committed(i) ? "Забронирована" : "Свободна";
        return i.id + " | " + i.card.title() + " | " + i.offer + " | " + state;
    }
    public List<String> card(UUID id) {
        Item i = item(id);
        require(visible(i) || i.owner.equals(actor) || moderator
                || i.requests.values().stream().anyMatch(r -> r.applicant.equals(actor)), "Карточка недоступна.");
        var c = i.card;
        List<String> rows = new ArrayList<>();
        rows.add(summary(i));
        rows.add(c.description() + " | " + c.category() + " | " + c.condition());
        rows.add("Фото: " + c.photo() + " | адрес: " + c.building() + ", этаж " + c.floor() + ", комната " + c.room());
        rows.add("Аренда: " + c.terms() + ", сумма " + amount(c.rentAmount()) + " | Цена продажи: " + amount(c.price()));
        Member owner = member(i.owner);
        rows.add("Владелец: " + owner.name + " " + owner.phone + " | рейтинг " + rating(i.owner) + " | порог " + i.minimumRating);
        i.closed.forEach(p -> rows.add("Закрыто владельцем: " + p));
        for (Item source : market.items.values()) for (Request r : source.requests.values()) {
            if (r.reserved() && (source.id.equals(id) || id.equals(r.offeredItem)))
                rows.add(r.dates == null ? "Зарезервирована для передачи" : "Занято: " + r.dates);
        }
        var reviews = i.requests.values().stream().map(r -> r.itemReview).filter(Objects::nonNull).toList();
        rows.add("Выдач: " + i.requests.values().stream().filter(r -> r.held() || r.stage == Stage.RETURNED).count()
                + " | оценка вещи: " + reviews.stream().mapToInt(Rating::stars).average().stream()
                .mapToObj(v -> String.format(Locale.ROOT,"%.2f",v)).findFirst().orElse("нет оценок"));
        reviews.forEach(r -> rows.add(r.stars() + "/5 " + r.comment()));
        return rows;
    }
    private String amount(BigDecimal value) { return value == null ? "—" : value.toPlainString(); }

    public List<String> dashboard(String section) {
        Member me = member(actor);
        List<String> rows = new ArrayList<>();
        for (Item i : market.items.values()) {
            if (section.equals("вещи") && i.owner.equals(actor) && !i.removed) rows.add(summary(i));
            if (section.equals("избранное") && me.favorites.contains(i.id) && visible(i)) rows.add(summary(i));
            for (Request r : i.requests.values()) {
                boolean owner = i.owner.equals(actor), applicant = r.applicant.equals(actor);
                boolean show = switch (section) {
                    case "входящие" -> owner && (r.stage == Stage.PENDING || r.reserved());
                    case "аренда" -> applicant && r.action == Action.RENT;
                    case "покупки" -> applicant && r.action != Action.RENT;
                    case "история" -> owner || applicant;
                    default -> false;
                };
                if (show) rows.add(summary(i) + " | заявка " + r.id + " " + r.action + " " + r.stage
                        + " | участник " + member(r.applicant).name + " " + r.applicant + " рейтинг " + rating(r.applicant)
                        + (r.dates == null ? "" : " " + r.dates) + (r.extension == null ? "" : " продление до " + r.extension)
                        + (r.stage == Stage.APPROVED && r.proposedDates != null ? " | запрос переноса: " + r.proposedDates : "")
                        + (r.offeredItem == null ? "" : " предложена вещь " + r.offeredItem)
                        + (r.event == null ? "" : " событие " + r.event)
                        + " | передача " + r.ownerHanded + "/" + r.partnerReceived
                        + " | возврат " + r.partnerReturned + "/" + r.ownerAccepted
                        + (r.deposit == null ? "" : " | залог " + r.deposit + ": " + depositStatus(r)));
            }
        }
        if (section.equals("уведомления")) rows.addAll(me.messages);
        if (section.equals("подписки")) rows.addAll(me.subscriptions);
        return rows;
    }
    public void favorite(UUID id) {
        Member m = member(actor);
        if (!m.favorites.remove(id)) { require(visible(item(id)),"Вещь недоступна."); m.favorites.add(id); }
    }
    private String depositStatus(Request r) {
        if (r.depositReturned) return "возвращён";
        if (r.depositDecision == DepositDecision.REFUND_DUE) return "ожидается возврат залога";
        if (r.depositDecision == DepositDecision.RETAINED) return "удержан по решению модератора";
        return r.depositPaid ? "передан" : "ожидается передача";
    }
    public void subscribe(String text) {
        String q = text.strip().toLowerCase(Locale.ROOT);
        require(!q.isEmpty(),"Введите категорию или поисковый запрос.");
        var subs = member(actor).subscriptions;
        if (!subs.remove(q)) subs.add(q);
    }
    public void mute(boolean value) { member(actor).muted = value; }

    public UUID wanted(String description, Period dates, String conditions) {
        eligible(false);
        require(!description.isBlank() && !conditions.isBlank(),"Заполните описание и условия.");
        Wanted w = new Wanted();
        w.description = description; w.dates = dates; w.conditions = conditions;
        w.expires = now.plus(Duration.ofDays(14)).toEpochMilli();
        member(actor).wanted.put(w.id,w);
        return w.id;
    }
    public void found(UUID id) {
        Wanted w = member(actor).wanted.get(id);
        require(w != null,"Запрос не найден.");
        w.found = true;
    }
    public List<String> wantedList() {
        List<String> rows = new ArrayList<>();
        for (Member m : market.members.values()) for (Wanted w : m.wanted.values()) {
            if (w.found || w.expires <= now.toEpochMilli()) continue;
            rows.add(w.id + " | " + w.description + " | " + w.conditions + (w.dates == null ? "" : " " + w.dates)
                    + (m.id.equals(actor) ? " | предложенные вещи: " + w.replies : ""));
        }
        return rows;
    }
    public void reply(UUID wanted, UUID itemId) {
        eligible(true);
        Item i = own(itemId);
        require(visible(i),"Выберите свою опубликованную вещь.");
        for (Member m : market.members.values()) {
            Wanted w = m.wanted.get(wanted);
            if (w == null) continue;
            require(!m.id.equals(actor) && !w.found && w.expires > now.toEpochMilli() && w.replies.add(itemId),
                    "Отклик недоступен или уже отправлен.");
            notify(m.id,"На запрос «" + w.description + "» предложена вещь " + i.id + ". Откройте карточку.",false);
            return;
        }
        throw new IllegalArgumentException("Запрос не найден.");
    }
    public List<String> moderation() {
        require(moderator,"Требуются права модератора.");
        List<String> rows = new ArrayList<>();
        for (Member m : market.members.values()) for (Complaint c : m.taskComplaints.values()) {
            if (c.resolution == null) rows.add("Задание " + c.subject + " | жалоба " + c.id + " | " + c.reason + " | автор " + c.reporter);
        }
        for (Item i : market.items.values()) {
            if (i.awaitingReview) rows.add("Повторная проверка: " + summary(i));
            for (Complaint c : i.complaints.values()) if (c.resolution == null)
                rows.add("Вещь " + i.id + " | жалоба " + c.id + " | объект " + c.subject + " | " + c.reason
                        + " | автор " + c.reporter + " | владелец " + i.owner);
        }
        return rows;
    }
    public List<String> events() {
        List<String> rows = new ArrayList<>();
        market.events.forEach((id,e) -> {
            if (actor.equals(e.owner()) && !e.status().equals("ARCHIVED")) rows.add(id + " " + e.starts()
                    + (e.ends() == null ? "" : " — " + e.ends()) + " " + e.location());
        });
        return rows;
    }
    public String reputation(UUID userId) {
        double score = rating(userId);
        return score == 0 ? "Барахолка: пока нет оценок" : String.format(Locale.ROOT,"Рейтинг барахолки: %.2f / 5",score);
    }
}
