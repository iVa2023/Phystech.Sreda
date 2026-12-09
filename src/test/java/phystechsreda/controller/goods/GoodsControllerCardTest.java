package phystechsreda.controller.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Request;
import phystechsreda.model.goods.Marketplace.Terms;

class GoodsControllerCardTest extends GoodsConsoleTest {

    private UUID returnedRent(UUID item) {
        LocalDate today = LocalDate.now();
        UUID request = market.transact(state -> catalog(state, renter)
                .request(item, Action.RENT, new Period(today, today), null, null));
        act(owner, catalog -> catalog.decide(request, true));
        act(owner, catalog -> catalog.handover(request));
        act(renter, catalog -> catalog.handover(request));
        act(renter, catalog -> catalog.giveBack(request));
        act(owner, catalog -> catalog.giveBack(request));
        return request;
    }

    @Test
    void swapOfferSendsRequest() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        UUID mine = addItem(renter, "Утюг", Offer.SALE, Terms.FREE);

        controller("1", "1", "2", "1").open(renter);

        assertTrue(output().contains("Какую свою вещь предлагаете взамен?"));
        assertTrue(output().contains("Утюг — продажа за 500 руб."));
        assertTrue(output().contains("Предложение обмена отправлено владельцу."));
        Request request = item(item).requests.values().iterator().next();
        assertEquals(Action.SWAP, request.action);
        assertEquals(mine, request.offeredItem);
    }

    @Test
    void swapNeedsOwnItem() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("1", "1", "2").open(renter);

        assertTrue(output().contains("У вас нет вещей в каталоге. Сначала добавьте вещь."));
    }

    @Test
    void backFromOwnItemsSendsNoSwap() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        addItem(renter, "Утюг", Offer.SALE, Terms.FREE);

        controller("1", "1", "2", "0").open(renter);

        assertTrue(item(item).requests.isEmpty());
    }

    @Test
    void busyItemCannotBeOffered() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        UUID mine = addItem(renter, "Утюг", Offer.BOTH, Terms.FREE);
        LocalDate today = LocalDate.now();
        UUID rent = market.transact(state -> catalog(state, owner)
                .request(mine, Action.RENT, new Period(today, today), null, null));
        act(renter, catalog -> catalog.decide(rent, true));

        controller("1", "1", "2", "1").open(renter);

        assertTrue(output().contains("Предложенная вещь занята или недоступна для обмена."));
    }

    @Test
    void rentOnlyItemHasNoSwap() {
        addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("1", "1").open(renter);

        assertFalse(output().contains("Предложить обмен"));
    }

    @Test
    void dealShowsOfferedItem() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        UUID mine = addItem(renter, "Утюг", Offer.SALE, Terms.FREE);
        market.transact(state -> catalog(state, renter).request(item, Action.SWAP, null, mine, null));

        controller("5", "1").open(owner);

        assertTrue(output().contains("Взамен"));
        assertTrue(output().contains("«Утюг»"));
    }

    @Test
    void newItemHasNoHistory() {
        addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("1", "1").open(renter);

        assertTrue(output().contains("Сколько раз брали" + " ".repeat(8) + "0"));
        assertTrue(output().contains("Оценка вещи" + " ".repeat(14) + "нет оценок"));
    }

    @Test
    void cardShowsHistoryAndReviews() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        UUID request = returnedRent(item);
        act(renter, catalog -> catalog.review(request, 5, "Спасибо", 4, "Немного тесная"));

        controller("1", "1").open(moderator);

        assertTrue(output().contains("Сколько раз брали" + " ".repeat(8) + "1"));
        assertTrue(output().contains("4.00 из 5"));
        assertTrue(output().contains("4 из 5 — Немного тесная"));
    }

    @Test
    void reviewWithoutCommentShowsStars() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        UUID request = returnedRent(item);
        act(renter, catalog -> catalog.review(request, 5, "", 5, ""));

        controller("1", "1").open(moderator);

        assertTrue(output().contains("Отзыв о вещи" + " ".repeat(13) + "5 из 5\n"));
    }

    @Test
    void saleItemHasNoRentHistory() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("1", "1").open(renter);

        assertFalse(output().contains("Сколько раз брали"));
    }
}
