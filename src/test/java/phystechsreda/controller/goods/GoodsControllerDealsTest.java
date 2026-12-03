package phystechsreda.controller.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.controller.common.Dates;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Request;
import phystechsreda.model.goods.Marketplace.Stage;
import phystechsreda.model.goods.Marketplace.Terms;
import phystechsreda.service.goods.GoodsCatalog;

class GoodsControllerDealsTest extends GoodsConsoleTest {

    private UUID rent(UUID item, LocalDate from, int days) {
        return market.transact(state -> catalog(state, renter)
                .request(item, Action.RENT, new Period(from, from.plusDays(days - 1)), null, null));
    }

    private UUID buy(UUID item) {
        return market.transact(state -> catalog(state, renter).request(item, Action.BUY, null, null, null));
    }

    private Request request(UUID id) {
        return market.transact(state -> catalog(state, owner).deal(id).request());
    }

    private UUID issuedRent(Terms terms) {
        UUID item = addItem(owner, "Палатка", Offer.RENT, terms);
        UUID request = rent(item, LocalDate.now(), 3);
        act(owner, catalog -> catalog.decide(request, true));
        if (terms == Terms.DEPOSIT) {
            act(owner, catalog -> catalog.deposit(request, false));
        }
        act(owner, catalog -> catalog.handover(request));
        act(renter, catalog -> catalog.handover(request));
        return request;
    }

    private UUID finishedPurchase() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        UUID request = buy(item);
        act(owner, catalog -> catalog.decide(request, true));
        act(owner, catalog -> catalog.handover(request));
        act(renter, catalog -> catalog.handover(request));
        return request;
    }

    @Test
    void userWithoutDealsSeesMessage() {
        controller("5").open(owner);

        assertTrue(output().contains("Барахолка / Заявки и сделки"));
        assertTrue(output().contains("Заявок и сделок пока нет."));
    }

    @Test
    void ownerSeesIncomingRequest() {
        buy(addItem(owner, "Чайник", Offer.SALE, Terms.FREE));

        controller("5").open(owner);

        assertTrue(output().contains("Чайник — покупка — ждёт ответа владельца (ваша вещь)"));
    }

    @Test
    void applicantSeesOwnRequest() {
        buy(addItem(owner, "Чайник", Offer.SALE, Terms.FREE));

        controller("5").open(renter);

        assertTrue(output().contains("Чайник — покупка — ждёт ответа владельца (ваша заявка)"));
    }

    @Test
    void dealScreenShowsParticipants() {
        buy(addItem(owner, "Чайник", Offer.SALE, Terms.FREE));

        controller("5", "1").open(owner);

        assertTrue(output().contains("Барахолка / Сделка: Чайник"));
        assertTrue(output().contains("Пользователь Номер1, +79000000001"));
        assertTrue(output().contains("Пользователь Номер2, +79000000002"));
        assertTrue(output().contains("Примите заявку или отклоните её."));
    }

    @Test
    void ownerAcceptsRequest() {
        UUID request = buy(addItem(owner, "Чайник", Offer.SALE, Terms.FREE));

        controller("5", "1", "1").open(owner);

        assertEquals(Stage.APPROVED, request(request).stage);
        assertTrue(output().contains("одобрена, вещь ещё не передана"));
        assertTrue(output().contains("владелец не отметил, получатель не отметил"));
        assertTrue(output().contains("При встрече передачу вещи отмечают оба участника."));
    }

    @Test
    void ownerDeclinesRequest() {
        UUID request = buy(addItem(owner, "Чайник", Offer.SALE, Terms.FREE));

        controller("5", "1", "2").open(owner);

        assertEquals(Stage.DECLINED, request(request).stage);
        assertTrue(output().contains("отклонена"));
        assertTrue(output().contains("Сделка закрыта."));
    }

    @Test
    void applicantWithdrawsRequest() {
        UUID request = buy(addItem(owner, "Чайник", Offer.SALE, Terms.FREE));

        controller("5", "1", "1").open(renter);

        assertTrue(output().contains("Владелец ещё не ответил на заявку."));
        assertEquals(Stage.CANCELLED, request(request).stage);
        assertTrue(output().contains("отменена"));
    }

    @Test
    void oneDayRentShowsSingleDate() {
        rent(addItem(owner, "Палатка", Offer.RENT, Terms.FREE), LocalDate.now(), 1);

        controller("5").open(owner);

        assertTrue(output().contains("Палатка — аренда на " + Dates.show(LocalDate.now())));
    }

    @Test
    void swapIsShownAsExchange() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        UUID offered = addItem(renter, "Утюг", Offer.SALE, Terms.FREE);
        market.transact(state -> catalog(state, renter).request(item, Action.SWAP, null, offered, null));

        controller("5").open(owner);

        assertTrue(output().contains("Чайник — обмен — ждёт ответа владельца (ваша вещь)"));
    }

    @Test
    void ownerMarksDepositAsReceived() {
        UUID request = rent(addItem(owner, "Палатка", Offer.RENT, Terms.DEPOSIT), LocalDate.now(), 2);
        act(owner, catalog -> catalog.decide(request, true));

        controller("5", "1", "1").open(owner);

        assertTrue(output().contains("300 руб., пока у получателя"));
        assertTrue(output().contains("Получите залог и отметьте это."));
        assertTrue(output().contains("300 руб., у владельца"));
        assertTrue(request(request).depositPaid);
    }

    @Test
    void applicantIsAskedToPassDeposit() {
        UUID request = rent(addItem(owner, "Палатка", Offer.RENT, Terms.DEPOSIT), LocalDate.now(), 2);
        act(owner, catalog -> catalog.decide(request, true));

        controller("5", "1").open(renter);

        assertTrue(output().contains("Передайте залог владельцу. Он отметит, что получил его."));
        assertFalse(output().contains("Отметить: вещь получил"));
    }

    @Test
    void applicantMarksDepositReturnedBeforeHandover() {
        UUID request = rent(addItem(owner, "Палатка", Offer.RENT, Terms.DEPOSIT), LocalDate.now(), 2);
        act(owner, catalog -> catalog.decide(request, true));
        act(owner, catalog -> catalog.deposit(request, false));

        controller("5", "1", "2").open(renter);

        assertTrue(output().contains("Отметить: залог мне вернули"));
        assertTrue(output().contains("300 руб., возвращён получателю"));
        assertTrue(request(request).depositReturned);
    }

    @Test
    void ownerMarksHandover() {
        UUID request = rent(addItem(owner, "Палатка", Offer.RENT, Terms.FREE), LocalDate.now(), 2);
        act(owner, catalog -> catalog.decide(request, true));

        controller("5", "1", "1").open(owner);

        assertTrue(output().contains("владелец отметил, получатель не отметил"));
        assertTrue(request(request).ownerHanded);
    }

    @Test
    void handoverByBothGivesItemToRenter() {
        UUID request = rent(addItem(owner, "Палатка", Offer.RENT, Terms.FREE), LocalDate.now(), 2);
        act(owner, catalog -> catalog.decide(request, true));
        act(owner, catalog -> catalog.handover(request));

        controller("5", "1", "1").open(renter);

        assertEquals(Stage.ISSUED, request(request).stage);
        assertTrue(output().contains("вещь на руках"));
        assertTrue(output().contains("Возврат вещи отмечают оба участника."));
    }

    @Test
    void handoverBeforeRentStartShowsError() {
        UUID request = rent(addItem(owner, "Палатка", Offer.RENT, Terms.FREE), LocalDate.now().plusDays(1), 2);
        act(owner, catalog -> catalog.decide(request, true));

        controller("5", "1", "1").open(owner);

        assertTrue(output().contains("Сегодня вне срока выдачи."));
        assertFalse(request(request).ownerHanded);
    }

    @Test
    void ownerCancelsApprovedDeal() {
        UUID request = rent(addItem(owner, "Палатка", Offer.RENT, Terms.FREE), LocalDate.now(), 2);
        act(owner, catalog -> catalog.decide(request, true));

        controller("5", "1", "2").open(owner);

        assertEquals(Stage.CANCELLED, request(request).stage);
    }

    @Test
    void dealWithPaidDepositCannotBeCancelled() {
        UUID request = rent(addItem(owner, "Палатка", Offer.RENT, Terms.DEPOSIT), LocalDate.now(), 2);
        act(owner, catalog -> catalog.decide(request, true));
        act(owner, catalog -> catalog.deposit(request, false));

        controller("5", "1", "2").open(owner);

        assertTrue(output().contains("Сначала верните переданный залог."));
        assertEquals(Stage.APPROVED, request(request).stage);
    }

    @Test
    void purchaseIsFinishedAfterBothMarks() {
        UUID request = buy(addItem(owner, "Чайник", Offer.SALE, Terms.FREE));
        act(owner, catalog -> catalog.decide(request, true));
        act(owner, catalog -> catalog.handover(request));

        controller("5", "1", "1").open(renter);

        assertEquals(Stage.SOLD, request(request).stage);
        assertTrue(output().contains("завершена"));
        assertTrue(output().contains("Оставить отзыв"));
    }

    @Test
    void renterMarksReturn() {
        UUID request = issuedRent(Terms.FREE);

        controller("5", "1", "1").open(renter);

        assertTrue(output().contains("владелец не отметил, получатель отметил"));
        assertTrue(request(request).partnerReturned);
    }

    @Test
    void ownerTakesItemBack() {
        UUID request = issuedRent(Terms.FREE);
        act(renter, catalog -> catalog.giveBack(request));

        controller("5", "1", "1").open(owner);

        assertEquals(Stage.RETURNED, request(request).stage);
        assertTrue(output().contains("завершена, вещь возвращена"));
    }

    @Test
    void ownerIsAskedToReturnDeposit() {
        issuedRent(Terms.DEPOSIT);

        controller("5", "1").open(owner);

        assertTrue(output().contains("Верните залог. Когда получатель это отметит, примите вещь обратно."));
        assertFalse(output().contains("Отметить: вещь принял обратно"));
    }

    @Test
    void renterIsAskedToReturnItemAndTakeDeposit() {
        issuedRent(Terms.DEPOSIT);

        controller("5", "1").open(renter);

        assertTrue(output().contains("Верните вещь, заберите залог и отметьте оба действия."));
        assertTrue(output().contains("Отметить: вещь вернул"));
        assertTrue(output().contains("Отметить: залог мне вернули"));
    }

    @Test
    void overdueRentIsShown() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        Clock past = Clock.offset(Clock.systemDefaultZone(), Duration.ofDays(-5));
        LocalDate start = LocalDate.now(past);
        market.transact(state -> {
            GoodsCatalog renterCatalog = new GoodsCatalog(state, renter.id(), false, true, true, past);
            GoodsCatalog ownerCatalog = new GoodsCatalog(state, owner.id(), false, true, true, past);
            UUID request = renterCatalog.request(item, Action.RENT, new Period(start, start), null, null);
            ownerCatalog.decide(request, true);
            ownerCatalog.handover(request);
            renterCatalog.handover(request);
            return null;
        });

        controller("5").open(renter);

        assertTrue(output().contains("срок аренды вышел, вещь не возвращена"));
    }

    @Test
    void reviewIsSaved() {
        UUID request = finishedPurchase();

        controller("5", "1", "1", "4", "Всё отлично").open(owner);

        assertTrue(output().contains("Как прошла сделка? Поставьте оценку от 1 до 5."));
        assertTrue(output().contains("Спасибо, отзыв сохранён."));
        assertEquals(4, request(request).reviews.get(owner.id()).stars());
        assertEquals("Рейтинг барахолки: 4.00 / 5", controller().reputation(owner.id(), renter.id()));
    }

    @Test
    void reviewCanBeLeftWithoutComment() {
        UUID request = finishedPurchase();

        controller("5", "1", "1", "5", "").open(renter);

        assertTrue(output().contains("Enter — без комментария, 0 — назад"));
        assertEquals("", request(request).reviews.get(renter.id()).comment());
    }

    @Test
    void backFromStarsSavesNoReview() {
        UUID request = finishedPurchase();

        controller("5", "1", "1", "0").open(owner);

        assertTrue(request(request).reviews.isEmpty());
    }

    @Test
    void backFromCommentSavesNoReview() {
        UUID request = finishedPurchase();

        controller("5", "1", "1", "4", "0").open(owner);

        assertTrue(output().contains("Напишите пару слов о сделке."));
        assertTrue(request(request).reviews.isEmpty());
    }
}
