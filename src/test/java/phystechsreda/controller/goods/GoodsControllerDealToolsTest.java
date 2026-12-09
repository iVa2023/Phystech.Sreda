package phystechsreda.controller.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.controller.common.Dates;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Complaint;
import phystechsreda.model.goods.Marketplace.Item;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Request;
import phystechsreda.model.goods.Marketplace.Terms;

class GoodsControllerDealToolsTest extends GoodsConsoleTest {
    private final LocalDate today = LocalDate.now();
    private UUID tent;

    private UUID issuedRent(Terms terms) {
        tent = addItem(owner, "Палатка", Offer.RENT, terms);
        UUID request = market.transact(state -> catalog(state, renter)
                .request(tent, Action.RENT, new Period(today, today.plusDays(2)), null, null));
        act(owner, catalog -> catalog.decide(request, true));
        if (terms == Terms.DEPOSIT) {
            act(owner, catalog -> catalog.deposit(request, false));
        }
        act(owner, catalog -> catalog.handover(request));
        act(renter, catalog -> catalog.handover(request));
        return request;
    }

    private UUID returnedRent() {
        UUID request = issuedRent(Terms.FREE);
        act(renter, catalog -> catalog.giveBack(request));
        act(owner, catalog -> catalog.giveBack(request));
        return request;
    }

    private Request request(UUID id) {
        return item(tent).requests.get(id);
    }

    @Test
    void renterAsksForExtension() {
        UUID request = issuedRent(Terms.FREE);
        LocalDate end = today.plusDays(4);

        controller("5", "1", "2", Dates.show(end)).open(renter);

        assertTrue(output().contains("Сейчас аренда до " + Dates.show(today.plusDays(2)) + ". До какого дня продлить?"));
        assertTrue(output().contains("Запрос на продление до " + Dates.show(end) + " отправлен владельцу."));
        assertTrue(output().contains("запрошено до " + Dates.show(end) + ", владелец ещё не ответил"));
        assertEquals(end, request(request).extension);
    }

    @Test
    void extensionDateMustBeLater() {
        UUID request = issuedRent(Terms.FREE);

        controller("5", "1", "2", Dates.show(today), "0").open(renter);

        assertTrue(output().contains("Нужна дата позже " + Dates.show(today.plusDays(2)) + "."));
        assertNull(request(request).extension);
    }

    @Test
    void closedDatesBlockExtension() {
        UUID request = issuedRent(Terms.FREE);
        act(owner, catalog -> catalog.calendar(tent, new Period(today.plusDays(3), today.plusDays(4)), true));

        controller("5", "1", "2", Dates.show(today.plusDays(4))).open(renter);

        assertTrue(output().contains("Новый срок занят или закрыт."));
        assertNull(request(request).extension);
    }

    @Test
    void ownerApprovesExtension() {
        UUID request = issuedRent(Terms.FREE);
        LocalDate end = today.plusDays(4);
        act(renter, catalog -> catalog.extension(request, end, false));

        controller("5", "1", "2").open(owner);

        assertTrue(output().contains("Аренда продлена до " + Dates.show(end) + "."));
        assertEquals(end, request(request).dates.until());
        assertNull(request(request).extension);
    }

    @Test
    void ownerDeclinesExtension() {
        UUID request = issuedRent(Terms.FREE);
        act(renter, catalog -> catalog.extension(request, today.plusDays(4), false));

        controller("5", "1", "3").open(owner);

        assertTrue(output().contains("Продление отклонено."));
        assertEquals(today.plusDays(2), request(request).dates.until());
        assertNull(request(request).extension);
    }

    @Test
    void finishedDealHidesOldExtensionRequest() {
        UUID request = issuedRent(Terms.FREE);
        act(renter, catalog -> catalog.extension(request, today.plusDays(4), false));
        act(renter, catalog -> catalog.giveBack(request));
        act(owner, catalog -> catalog.giveBack(request));

        controller("5", "1").open(owner);

        assertFalse(output().contains("запрошено до"));
        assertFalse(output().contains("Согласиться на продление"));
    }

    @Test
    void ownerOpensDispute() {
        UUID request = issuedRent(Terms.DEPOSIT);

        controller("5", "1", "1", "Вещь не вернули").open(owner);

        assertTrue(output().contains("Спор открыт. Решение модератора придёт в уведомления."));
        assertTrue(output().contains("Открыт спор. Пока модератор его не решит, действия по сделке недоступны."));
        Complaint complaint = item(tent).complaints.values().iterator().next();
        assertEquals(request, complaint.subject);
        assertEquals("Вещь не вернули", complaint.reason);
    }

    @Test
    void emptyDisputeReasonIsAskedAgain() {
        issuedRent(Terms.DEPOSIT);

        controller("5", "1", "1", "", "0").open(owner);

        assertTrue(output().contains("Опишите, что случилось."));
        assertTrue(item(tent).complaints.isEmpty());
    }

    @Test
    void renterRatesItemInReview() {
        UUID request = returnedRent();

        controller("5", "1", "1", "5", "Спасибо", "4", "Тесная").open(renter);

        assertTrue(output().contains("Оцените саму вещь от 1 до 5."));
        assertEquals(5, request(request).reviews.get(renter.id()).stars());
        assertEquals(4, request(request).itemReview.stars());
        assertEquals("Тесная", request(request).itemReview.comment());
    }

    @Test
    void backFromItemStarsSavesNoReview() {
        UUID request = returnedRent();

        controller("5", "1", "1", "5", "Спасибо", "0").open(renter);

        assertTrue(request(request).reviews.isEmpty());
    }

    @Test
    void backFromItemCommentSavesNoReview() {
        UUID request = returnedRent();

        controller("5", "1", "1", "5", "Спасибо", "4", "0").open(renter);

        assertTrue(output().contains("Напишите пару слов о вещи."));
        assertTrue(request(request).reviews.isEmpty());
    }

    @Test
    void ownerIsNotAskedAboutItem() {
        UUID request = returnedRent();

        controller("5", "1", "1", "5", "").open(owner);

        assertFalse(output().contains("Оцените саму вещь"));
        Item item = item(tent);
        assertNull(item.requests.get(request).itemReview);
        assertEquals(5, item.requests.get(request).reviews.get(owner.id()).stars());
    }
}
