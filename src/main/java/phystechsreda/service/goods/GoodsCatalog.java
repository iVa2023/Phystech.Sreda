package phystechsreda.service.goods;

import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.goods.Marketplace;
import phystechsreda.model.goods.Marketplace.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.*;

public final class GoodsCatalog extends GoodsService {
    public GoodsCatalog(Marketplace market, UUID actor, boolean moderator, boolean publish, boolean apply, Clock clock) {
        super(market,actor,moderator,publish,apply,clock);
    }
    public record Deal(Item item, Request request) {}
    public record WantedRow(UUID author, Wanted wanted) {}
    public record Dispute(Item item, Request request, Complaint complaint) {}

    public List<Item> catalog() {
        List<Item> rows = new ArrayList<>();
        for (Item i : market.items.values()) {
            if (visible(i) && !i.owner.equals(actor)) rows.add(i);
        }
        return rows;
    }
    public List<Item> search(String word, String category, Offer need) {
        List<Item> rows = new ArrayList<>();
        for (Item i : catalog()) {
            String text = (i.card.title() + " " + i.card.description()).toLowerCase(Locale.ROOT);
            if (word != null && !text.contains(word.toLowerCase(Locale.ROOT))) continue;
            if (category != null && !category.equals(i.card.category())) continue;
            if (need == Offer.RENT && i.card.offer() == Offer.SALE) continue;
            if (need == Offer.SALE && i.card.offer() == Offer.RENT) continue;
            rows.add(i);
        }
        return rows;
    }
    public List<Item> ownItems() {
        List<Item> rows = new ArrayList<>();
        for (Item i : market.items.values()) {
            if (i.owner.equals(actor) && !i.removed) rows.add(i);
        }
        return rows;
    }
    public List<Deal> deals() {
        List<Deal> rows = new ArrayList<>();
        for (Item i : market.items.values()) for (Request r : i.requests.values()) {
            boolean mine = i.owner.equals(actor) || r.applicant.equals(actor);
            boolean active = r.stage == Stage.PENDING || r.reserved();
            boolean waitsForReview = r.finished() && !r.reviews.containsKey(actor);
            if (mine && (active || waitsForReview)) rows.add(new Deal(i, r));
        }
        return rows;
    }
    public Deal deal(UUID requestId) {
        Booking b = booking(requestId);
        return new Deal(b.item(), b.request());
    }
    public Item find(UUID itemId) {
        return item(itemId);
    }
    public String state(Item i) {
        if (i.sold) return "продана";
        if (i.broken) return "сломана";
        if (i.moderatorHidden) return "скрыта модератором";
        if (i.status == ListingStatus.DRAFT) return "черновик";
        if (i.status == ListingStatus.ARCHIVED) return "убрана из каталога";
        if (i.requests.values().stream().anyMatch(Request::held)) return "на руках";
        return committed(i) ? "забронирована" : "свободна";
    }
    public List<Period> busyDates(Item i) {
        List<Period> rows = new ArrayList<>();
        for (Request r : i.requests.values()) {
            if (r.reserved() && r.dates != null) rows.add(r.dates);
        }
        return rows;
    }
    public String person(UUID userId) {
        Member m = member(userId);
        double score = rating(userId);
        String ratingTitle = score == 0 ? "нет оценок" : String.format(Locale.ROOT, "%.2f из 5", score);
        return m.name + ", " + m.phone + ", рейтинг: " + ratingTitle;
    }

    private String summary(Item i) {
        String state = i.sold ? "Продана" : i.broken ? "Сломана" : i.moderatorHidden ? "Скрыта модератором"
                : i.status != ListingStatus.PUBLISHED ? i.status.toString()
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
        List<String> rows = new ArrayList<>();
        for (Item i : market.items.values()) {
            if (section.equals("вещи") && i.owner.equals(actor) && !i.removed) rows.add(summary(i));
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
        return rows;
    }
    private String depositStatus(Request r) {
        if (r.depositReturned) return "возвращён";
        if (r.depositDecision == DepositDecision.REFUND_DUE) return "ожидается возврат залога";
        if (r.depositDecision == DepositDecision.RETAINED) return "удержан по решению модератора";
        return r.depositPaid ? "передан" : "ожидается передача";
    }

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
            notify(m.id,"На ваш запрос «" + w.description + "» предложили вещь «" + i.card.title()
                    + "». Она в барахолке, пункт «Ищу вещь», «Мои запросы».");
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
    public List<Item> ownVisible() {
        List<Item> rows = new ArrayList<>();
        for (Item i : ownItems()) {
            if (visible(i)) rows.add(i);
        }
        return rows;
    }
    public List<WantedRow> wantedRows(boolean mine) {
        List<WantedRow> rows = new ArrayList<>();
        for (Member m : market.members.values()) for (Wanted w : m.wanted.values()) {
            if (w.found || w.expires <= now.toEpochMilli() || m.id.equals(actor) != mine) continue;
            rows.add(new WantedRow(m.id, w));
        }
        return rows;
    }
    public List<Item> offers(UUID wantedId) {
        Wanted w = member(actor).wanted.get(wantedId);
        require(w != null,"Запрос не найден.");
        List<Item> rows = new ArrayList<>();
        for (UUID itemId : w.replies) {
            Item i = item(itemId);
            if (visible(i)) rows.add(i);
        }
        return rows;
    }
    public int timesRented(Item i) {
        int count = 0;
        for (Request r : i.requests.values()) {
            if (r.held() || r.stage == Stage.RETURNED) count++;
        }
        return count;
    }
    public List<Rating> itemReviews(Item i) {
        List<Rating> rows = new ArrayList<>();
        for (Request r : i.requests.values()) {
            if (r.itemReview != null) rows.add(r.itemReview);
        }
        return rows;
    }
    public Complaint dispute(Item i, Request r) {
        for (Complaint c : i.complaints.values()) {
            if (r.id.equals(c.subject) && c.resolution == null) return c;
        }
        return null;
    }
    public List<Dispute> disputes() {
        require(moderator,"Требуются права модератора.");
        List<Dispute> rows = new ArrayList<>();
        for (Item i : market.items.values()) for (Complaint c : i.complaints.values()) {
            Request r = i.requests.get(c.subject);
            if (r != null && c.resolution == null) rows.add(new Dispute(i, r, c));
        }
        return rows;
    }
    public String reputation(UUID userId) {
        double score = rating(userId);
        return score == 0 ? "Барахолка: пока нет оценок" : String.format(Locale.ROOT,"Рейтинг барахолки: %.2f / 5",score);
    }
}
