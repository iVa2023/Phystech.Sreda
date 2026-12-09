package phystechsreda.service.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.goods.Marketplace;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Card;
import phystechsreda.model.goods.Marketplace.Item;
import phystechsreda.model.goods.Marketplace.Member;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Rating;
import phystechsreda.model.goods.Marketplace.Request;
import phystechsreda.model.goods.Marketplace.Terms;
import phystechsreda.service.goods.GoodsCatalog.Dispute;
import phystechsreda.service.goods.GoodsCatalog.WantedRow;

class GoodsCatalogTest {
    private final Marketplace market = new Marketplace();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-19T09:00:00Z"), ZoneOffset.UTC);
    private final LocalDate today = LocalDate.now(clock);
    private final UUID owner = member("Иван", "+79000000001");
    private final UUID renter = member("Мария", "+79000000002");
    private final UUID moderator = member("Анна", "+79000000003");

    private UUID member(String name, String phone) {
        Member member = new Member();
        member.id = UUID.randomUUID();
        member.name = name;
        member.phone = phone;
        market.members.put(member.id, member);
        return member.id;
    }

    private List<String> messages(UUID user) {
        return market.members.get(user).messages;
    }

    private GoodsCatalog as(UUID user) {
        return new GoodsCatalog(market, user, user.equals(moderator), true, true, clock);
    }

    private Card card(String title, Offer offer, Terms terms) {
        return new Card(title, "Хорошая вещь", "Техника", "Новая", offer, terms, BigDecimal.valueOf(300),
                BigDecimal.valueOf(500), "photo.png", "общежитие 6", "2", "412", 0);
    }

    private UUID publish(String title, Offer offer) {
        return publish(card(title, offer, Terms.FREE));
    }

    private UUID publish(Card card) {
        UUID id = as(owner).saveCard(null, card);
        as(owner).publish(id);
        return id;
    }

    private UUID buy(UUID item) {
        return as(renter).request(item, Action.BUY, null, null, null);
    }

    private UUID rent(UUID item, int fromDay, int untilDay) {
        Period dates = new Period(today.plusDays(fromDay), today.plusDays(untilDay));
        return as(renter).request(item, Action.RENT, dates, null, null);
    }

    private UUID sold(UUID item) {
        UUID request = buy(item);
        as(owner).decide(request, true);
        as(owner).handover(request);
        as(renter).handover(request);
        return request;
    }

    private UUID issued(UUID item) {
        UUID request = rent(item, 0, 1);
        as(owner).decide(request, true);
        as(owner).handover(request);
        as(renter).handover(request);
        return request;
    }

    @Test
    void catalogShowsPublishedItemsOfOthers() {
        UUID kettle = publish("Чайник", Offer.SALE);
        as(owner).saveCard(null, card("Стул", Offer.SALE, Terms.FREE));

        List<Item> items = as(renter).catalog();

        assertEquals(1, items.size());
        assertEquals(kettle, items.getFirst().id);
    }

    @Test
    void catalogHidesOwnItems() {
        publish("Чайник", Offer.SALE);

        assertTrue(as(owner).catalog().isEmpty());
    }

    @Test
    void searchIgnoresLetterCase() {
        publish("Чайник", Offer.SALE);

        assertEquals(1, as(renter).search("ЧАЙ", null, null).size());
    }

    @Test
    void searchLooksInDescription() {
        publish("Чайник", Offer.SALE);

        assertEquals(1, as(renter).search("хорошая", null, null).size());
    }

    @Test
    void searchSkipsOtherWords() {
        publish("Чайник", Offer.SALE);

        assertTrue(as(renter).search("утюг", null, null).isEmpty());
    }

    @Test
    void searchSkipsOtherCategories() {
        publish("Чайник", Offer.SALE);

        assertTrue(as(renter).search(null, "Мебель", null).isEmpty());
        assertEquals(1, as(renter).search(null, "Техника", null).size());
    }

    @Test
    void searchForRentSkipsItemsOnlyForSale() {
        publish("Чайник", Offer.SALE);
        UUID tent = publish("Палатка", Offer.RENT);

        List<Item> items = as(renter).search(null, null, Offer.RENT);

        assertEquals(1, items.size());
        assertEquals(tent, items.getFirst().id);
    }

    @Test
    void searchForSaleSkipsItemsOnlyForRent() {
        UUID kettle = publish("Чайник", Offer.SALE);
        publish("Палатка", Offer.RENT);

        List<Item> items = as(renter).search(null, null, Offer.SALE);

        assertEquals(1, items.size());
        assertEquals(kettle, items.getFirst().id);
    }

    @Test
    void ownItemsSkipDeletedItems() {
        UUID kettle = publish("Чайник", Offer.SALE);
        UUID chair = publish("Стул", Offer.SALE);
        as(owner).hide(chair, true);

        List<Item> items = as(owner).ownItems();

        assertEquals(1, items.size());
        assertEquals(kettle, items.getFirst().id);
    }

    @Test
    void dealsShowRequestToBothSides() {
        UUID request = buy(publish("Чайник", Offer.SALE));

        assertEquals(request, as(owner).deals().getFirst().request().id);
        assertEquals(request, as(renter).deals().getFirst().request().id);
        assertTrue(as(moderator).deals().isEmpty());
    }

    @Test
    void declinedRequestLeavesDeals() {
        UUID request = buy(publish("Чайник", Offer.SALE));
        as(owner).decide(request, false);

        assertTrue(as(owner).deals().isEmpty());
    }

    @Test
    void finishedDealStaysUntilReview() {
        UUID request = sold(publish("Чайник", Offer.SALE));
        as(owner).review(request, 5, "Спасибо", null, "");

        assertTrue(as(owner).deals().isEmpty());
        assertEquals(1, as(renter).deals().size());
    }

    @Test
    void dealFindsItemOfRequest() {
        UUID item = publish("Чайник", Offer.SALE);
        UUID request = buy(item);

        assertEquals(item, as(owner).deal(request).item().id);
    }

    @Test
    void unknownDealIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> as(owner).deal(UUID.randomUUID()));

        assertEquals("Заявка не найдена.", error.getMessage());
    }

    @Test
    void unknownItemIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> as(owner).find(UUID.randomUUID()));

        assertEquals("Вещь не найдена.", error.getMessage());
    }

    @Test
    void publishedItemIsFree() {
        UUID item = publish("Чайник", Offer.SALE);

        assertEquals("свободна", as(owner).state(as(owner).find(item)));
    }

    @Test
    void savedItemIsDraft() {
        UUID item = as(owner).saveCard(null, card("Чайник", Offer.SALE, Terms.FREE));

        assertEquals("черновик", as(owner).state(as(owner).find(item)));
    }

    @Test
    void hiddenItemIsOutOfCatalog() {
        UUID item = publish("Чайник", Offer.SALE);
        as(owner).hide(item, false);

        assertEquals("убрана из каталога", as(owner).state(as(owner).find(item)));
    }

    @Test
    void approvedItemIsBooked() {
        UUID item = publish("Палатка", Offer.RENT);
        as(owner).decide(rent(item, 1, 2), true);

        assertEquals("забронирована", as(owner).state(as(owner).find(item)));
    }

    @Test
    void issuedItemIsWithRenter() {
        UUID item = publish("Палатка", Offer.RENT);
        issued(item);

        assertEquals("на руках", as(owner).state(as(owner).find(item)));
    }

    @Test
    void soldItemIsSold() {
        UUID item = publish("Чайник", Offer.SALE);
        sold(item);

        assertEquals("продана", as(owner).state(as(owner).find(item)));
    }

    @Test
    void brokenItemIsBroken() {
        UUID item = publish("Чайник", Offer.SALE);
        as(owner).repair(item, true);

        assertEquals("сломана", as(owner).state(as(owner).find(item)));
    }

    @Test
    void moderatedItemIsHiddenByModerator() {
        UUID item = publish("Чайник", Offer.SALE);
        as(moderator).moderate(item, true, "Запрещённая вещь");

        assertEquals("скрыта модератором", as(owner).state(as(owner).find(item)));
    }

    @Test
    void busyDatesShowOnlyReservedPeriods() {
        UUID item = publish("Палатка", Offer.RENT);
        as(owner).decide(rent(item, 1, 2), true);
        rent(item, 4, 5);

        List<Period> busy = as(owner).busyDates(as(owner).find(item));

        assertEquals(List.of(new Period(today.plusDays(1), today.plusDays(2))), busy);
    }

    @Test
    void personWithoutReviewsHasNoRating() {
        assertEquals("Иван, +79000000001, рейтинг: нет оценок", as(renter).person(owner));
    }

    @Test
    void personShowsAverageRating() {
        UUID request = sold(publish("Чайник", Offer.SALE));
        as(renter).review(request, 4, "Хорошо", null, "");

        assertEquals("Иван, +79000000001, рейтинг: 4.00 из 5", as(renter).person(owner));
    }

    @Test
    void cardShowsItemDetails() {
        UUID item = publish("Чайник", Offer.SALE);

        List<String> rows = as(renter).card(item);

        assertEquals(item + " | Чайник | SALE | Свободна", rows.get(0));
        assertEquals("Хорошая вещь | Техника | Новая", rows.get(1));
        assertEquals("Фото: photo.png | адрес: общежитие 6, этаж 2, комната 412", rows.get(2));
        assertEquals("Аренда: FREE, сумма 300 | Цена продажи: 500", rows.get(3));
        assertEquals("Владелец: Иван +79000000001 | рейтинг 0.0 | порог 0", rows.get(4));
        assertEquals("Выдач: 0 | оценка вещи: нет оценок", rows.get(5));
    }

    @Test
    void cardShowsClosedAndBusyDates() {
        UUID item = publish("Палатка", Offer.RENT);
        as(owner).calendar(item, new Period(today.plusDays(5), today.plusDays(6)), true);
        as(owner).decide(rent(item, 1, 2), true);

        List<String> rows = as(renter).card(item);

        assertTrue(rows.stream().anyMatch(row -> row.startsWith("Закрыто владельцем: ")));
        assertTrue(rows.stream().anyMatch(row -> row.startsWith("Занято: ")));
    }

    @Test
    void cardShowsItemReviews() {
        UUID item = publish("Палатка", Offer.RENT);
        UUID request = issued(item);
        as(renter).giveBack(request);
        as(owner).giveBack(request);
        as(renter).review(request, 5, "Спасибо", 5, "Работает");

        List<String> rows = as(moderator).card(item);

        assertTrue(rows.contains("Выдач: 1 | оценка вещи: 5.00"));
        assertTrue(rows.contains("5/5 Работает"));
    }

    @Test
    void draftCardIsClosedForOthers() {
        UUID item = as(owner).saveCard(null, card("Чайник", Offer.SALE, Terms.FREE));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> as(renter).card(item));

        assertEquals("Карточка недоступна.", error.getMessage());
        assertFalse(as(owner).card(item).isEmpty());
    }

    @Test
    void dashboardListsOwnItems() {
        UUID item = publish("Чайник", Offer.SALE);
        UUID draft = as(owner).saveCard(null, card("Стул", Offer.SALE, Terms.FREE));

        List<String> rows = as(owner).dashboard("вещи");

        assertEquals(List.of(item + " | Чайник | SALE | Свободна", draft + " | Стул | SALE | DRAFT"), rows);
    }


    @Test
    void dashboardListsIncomingRequests() {
        UUID request = buy(publish("Чайник", Offer.SALE));

        List<String> rows = as(owner).dashboard("входящие");

        assertEquals(1, rows.size());
        assertTrue(rows.getFirst().contains("заявка " + request + " BUY PENDING"));
        assertTrue(rows.getFirst().contains("участник Мария"));
    }

    @Test
    void dashboardListsRentalsWithDeposit() {
        UUID item = publish(card("Палатка", Offer.RENT, Terms.DEPOSIT));
        rent(item, 1, 2);

        List<String> rows = as(renter).dashboard("аренда");

        assertEquals(1, rows.size());
        assertTrue(rows.getFirst().contains(": ожидается передача"));
        assertTrue(as(renter).dashboard("покупки").isEmpty());
    }

    @Test
    void dashboardShowsPaidDeposit() {
        UUID item = publish(card("Палатка", Offer.RENT, Terms.DEPOSIT));
        UUID request = rent(item, 0, 1);
        as(owner).decide(request, true);
        as(owner).deposit(request, false);

        assertTrue(as(renter).dashboard("аренда").getFirst().contains(": передан"));
    }

    @Test
    void dashboardShowsReturnedDeposit() {
        UUID item = publish(card("Палатка", Offer.RENT, Terms.DEPOSIT));
        UUID request = rent(item, 0, 1);
        as(owner).decide(request, true);
        as(owner).deposit(request, false);
        as(renter).deposit(request, true);

        assertTrue(as(renter).dashboard("аренда").getFirst().contains(": возвращён"));
    }

    @Test
    void dashboardListsPurchases() {
        UUID request = buy(publish("Чайник", Offer.SALE));

        List<String> rows = as(renter).dashboard("покупки");

        assertEquals(1, rows.size());
        assertTrue(rows.getFirst().contains("заявка " + request + " BUY PENDING"));
    }

    @Test
    void dashboardHistoryKeepsDeclinedRequests() {
        UUID request = buy(publish("Чайник", Offer.SALE));
        as(owner).decide(request, false);

        List<String> rows = as(owner).dashboard("история");

        assertEquals(1, rows.size());
        assertTrue(rows.getFirst().contains("DECLINED"));
        assertTrue(as(owner).dashboard("входящие").isEmpty());
    }

    @Test
    void newRequestIsSentToOwner() {
        buy(publish("Чайник", Offer.SALE));

        assertEquals(List.of("Вещь «Чайник», покупка: новая заявка, ждёт ответа владельца"), messages(owner));
    }

    @Test
    void unknownDashboardSectionIsEmpty() {
        buy(publish("Чайник", Offer.SALE));

        assertTrue(as(owner).dashboard("архив").isEmpty());
    }







    @Test
    void bothSidesGetEveryNotification() {
        buy(publish("Чайник", Offer.SALE));

        assertEquals(1, messages(renter).size());
        assertEquals(1, messages(owner).size());
    }

    @Test
    void wantedRequestIsShownToOthers() {
        as(renter).wanted("Ищу палатку", null, "На выходные");

        List<String> rows = as(owner).wantedList();

        assertEquals(1, rows.size());
        assertTrue(rows.getFirst().contains("Ищу палатку | На выходные"));
        assertFalse(rows.getFirst().contains("предложенные вещи"));
    }

    @Test
    void authorSeesOfferedItems() {
        UUID wanted = as(renter).wanted("Ищу палатку", new Period(today, today.plusDays(1)), "На выходные");
        UUID tent = publish("Палатка", Offer.RENT);
        as(owner).reply(wanted, tent);

        String row = as(renter).wantedList().getFirst();

        assertTrue(row.contains("предложенные вещи: [" + tent + "]"));
        assertTrue(messages(renter).getLast().contains("Ищу палатку"));
    }

    @Test
    void foundRequestLeavesList() {
        UUID wanted = as(renter).wanted("Ищу палатку", null, "На выходные");
        as(renter).found(wanted);

        assertTrue(as(owner).wantedList().isEmpty());
    }

    @Test
    void expiredRequestLeavesList() {
        as(renter).wanted("Ищу палатку", null, "На выходные");
        Clock later = Clock.offset(clock, Duration.ofDays(15));

        assertTrue(new GoodsCatalog(market, owner, false, true, true, later).wantedList().isEmpty());
    }

    @Test
    void wantedRequestNeedsDescription() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> as(renter).wanted(" ", null, "На выходные"));

        assertEquals("Заполните описание и условия.", error.getMessage());
    }

    @Test
    void foundUnknownRequestIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> as(renter).found(UUID.randomUUID()));

        assertEquals("Запрос не найден.", error.getMessage());
    }

    @Test
    void replyToOwnRequestIsRejected() {
        UUID wanted = as(owner).wanted("Ищу палатку", null, "На выходные");
        UUID tent = publish("Палатка", Offer.RENT);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> as(owner).reply(wanted, tent));

        assertEquals("Отклик недоступен или уже отправлен.", error.getMessage());
    }

    @Test
    void replyToUnknownRequestIsRejected() {
        UUID tent = publish("Палатка", Offer.RENT);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> as(owner).reply(UUID.randomUUID(), tent));

        assertEquals("Запрос не найден.", error.getMessage());
    }

    @Test
    void replyWithHiddenItemIsRejected() {
        UUID wanted = as(renter).wanted("Ищу палатку", null, "На выходные");
        UUID tent = publish("Палатка", Offer.RENT);
        as(owner).hide(tent, false);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> as(owner).reply(wanted, tent));

        assertEquals("Выберите свою опубликованную вещь.", error.getMessage());
    }

    @Test
    void moderationListNeedsModerator() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> as(owner).moderation());

        assertEquals("Требуются права модератора.", error.getMessage());
    }

    @Test
    void moderationListShowsItemComplaints() {
        UUID item = publish("Чайник", Offer.SALE);
        UUID complaint = as(renter).complaint(item, item, "Обман");

        List<String> rows = as(moderator).moderation();

        assertEquals(1, rows.size());
        assertTrue(rows.getFirst().startsWith("Вещь " + item + " | жалоба " + complaint));
        assertTrue(rows.getFirst().contains("| Обман |"));
    }

    @Test
    void moderationListShowsTaskComplaints() {
        UUID task = UUID.randomUUID();
        market.tasks.add(task);
        as(renter).complaint(null, task, "Спам");

        List<String> rows = as(moderator).moderation();

        assertEquals(1, rows.size());
        assertTrue(rows.getFirst().startsWith("Задание " + task));
    }

    @Test
    void moderationListShowsItemsWaitingForCheck() {
        UUID item = publish("Чайник", Offer.SALE);
        as(moderator).moderate(item, true, "Плохое фото");
        as(owner).correctPresentation(item, "", "new.png");
        as(owner).resubmit(item);

        List<String> rows = as(moderator).moderation();

        assertEquals(List.of("Повторная проверка: " + item + " | Чайник | SALE | Скрыта модератором"), rows);
    }

    @Test
    void resolvedComplaintLeavesModerationList() {
        UUID item = publish("Чайник", Offer.SALE);
        UUID complaint = as(renter).complaint(item, item, "Обман");
        as(moderator).resolve(item, complaint, "Проверено");

        assertTrue(as(moderator).moderation().isEmpty());
    }


    @Test
    void messagesKeepOrderOfEvents() {
        UUID request = buy(publish("Чайник", Offer.SALE));
        as(owner).decide(request, true);

        assertTrue(messages(renter).getFirst().contains("новая заявка"));
        assertTrue(messages(renter).getLast().contains("заявка одобрена"));
    }

    @Test
    void messageHasNoTimeOrId() {
        UUID request = buy(publish("Чайник", Offer.SALE));

        String text = messages(owner).getFirst();
        assertTrue(text.startsWith("Вещь «Чайник», покупка: "));
        assertFalse(text.contains(request.toString()));
        assertFalse(text.contains(today.format(DateTimeFormatter.ofPattern("dd.MM"))));
    }

    @Test
    void moderateDoesNotNotifyOwnerItself() {
        UUID item = publish("Чайник", Offer.SALE);

        as(moderator).moderate(item, true, "Запрещённая вещь");

        assertTrue(messages(owner).isEmpty());
    }

    @Test
    void ownVisibleSkipsDrafts() {
        UUID kettle = publish("Чайник", Offer.SALE);
        as(owner).saveCard(null, card("Стул", Offer.SALE, Terms.FREE));

        List<Item> rows = as(owner).ownVisible();

        assertEquals(1, rows.size());
        assertEquals(kettle, rows.getFirst().id);
    }

    @Test
    void wantedRowsSplitOwnAndOthers() {
        UUID wanted = as(renter).wanted("Ищу палатку", null, "Недорого");
        as(owner).wanted("Ищу стул", null, "Бесплатно");

        List<WantedRow> mine = as(renter).wantedRows(true);
        List<WantedRow> others = as(renter).wantedRows(false);

        assertEquals(1, mine.size());
        assertEquals(wanted, mine.getFirst().wanted().id);
        assertEquals(renter, mine.getFirst().author());
        assertEquals(1, others.size());
        assertEquals("Ищу стул", others.getFirst().wanted().description);
    }

    @Test
    void offersShowOnlyVisibleItems() {
        UUID wanted = as(renter).wanted("Ищу палатку", null, "Недорого");
        UUID tent = publish("Палатка", Offer.RENT);
        UUID stove = publish("Плитка", Offer.RENT);
        as(owner).reply(wanted, tent);
        as(owner).reply(wanted, stove);
        as(owner).hide(stove, false);

        List<Item> rows = as(renter).offers(wanted);

        assertEquals(1, rows.size());
        assertEquals(tent, rows.getFirst().id);
    }

    @Test
    void offersOfUnknownRequestAreRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> as(renter).offers(UUID.randomUUID()));

        assertEquals("Запрос не найден.", error.getMessage());
    }

    @Test
    void itemHistoryCountsRentalsAndReviews() {
        UUID item = publish("Палатка", Offer.RENT);
        UUID request = issued(item);
        as(renter).giveBack(request);
        as(owner).giveBack(request);
        as(renter).review(request, 5, "Спасибо", 4, "Тесная");
        Item tent = as(owner).find(item);

        assertEquals(1, as(owner).timesRented(tent));
        assertEquals(List.of(new Rating(4, "Тесная")), as(owner).itemReviews(tent));
    }

    @Test
    void disputeIsFoundUntilResolved() {
        UUID item = publish("Палатка", Offer.RENT);
        UUID request = issued(item);
        UUID complaint = as(renter).complaint(item, request, "Сломана");
        Item tent = as(owner).find(item);
        Request deal = tent.requests.get(request);

        assertEquals(complaint, as(owner).dispute(tent, deal).id);
        as(moderator).resolve(item, complaint, "Решено");
        assertNull(as(owner).dispute(tent, deal));
    }

    @Test
    void disputesListOnlyOpenDealDisputes() {
        UUID item = publish("Палатка", Offer.RENT);
        UUID request = issued(item);
        as(renter).complaint(item, item, "Обман");
        UUID dispute = as(renter).complaint(item, request, "Сломана");

        List<Dispute> rows = as(moderator).disputes();

        assertEquals(1, rows.size());
        assertEquals(dispute, rows.getFirst().complaint().id);
        assertEquals(request, rows.getFirst().request().id);
    }

    @Test
    void disputesNeedModerator() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> as(owner).disputes());

        assertEquals("Требуются права модератора.", error.getMessage());
    }

    @Test
    void reputationWithoutReviews() {
        assertEquals("Барахолка: пока нет оценок", as(renter).reputation(owner));
    }

    @Test
    void reputationShowsAverageRating() {
        UUID request = sold(publish("Чайник", Offer.SALE));
        as(owner).review(request, 5, "Быстро забрал", null, "");

        assertEquals("Рейтинг барахолки: 5.00 / 5", as(owner).reputation(renter));
    }
}
