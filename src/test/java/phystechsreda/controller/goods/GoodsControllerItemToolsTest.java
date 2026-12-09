package phystechsreda.controller.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.controller.common.Dates;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Complaint;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Stage;
import phystechsreda.model.goods.Marketplace.Terms;

class GoodsControllerItemToolsTest extends GoodsConsoleTest {
    private final LocalDate today = LocalDate.now();
    private final LocalDate tomorrow = today.plusDays(1);

    private UUID approvedRent(UUID item, LocalDate day) {
        UUID request = market.transact(state -> catalog(state, renter)
                .request(item, Action.RENT, new Period(day, day), null, null));
        act(owner, catalog -> catalog.decide(request, true));
        return request;
    }

    private void closeTomorrow(UUID item) {
        act(owner, catalog -> catalog.calendar(item, new Period(tomorrow, tomorrow), true));
    }

    @Test
    void ownerClosesDates() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("4", "1", "3", "2", "2").open(owner);

        assertTrue(output().contains("С какого дня вещь нельзя будет взять?"));
        assertTrue(output().contains("Вещь закрыта для аренды с " + Dates.show(tomorrow)
                + " по " + Dates.show(tomorrow.plusDays(1)) + "."));
        assertEquals(List.of(new Period(tomorrow, tomorrow.plusDays(1))), item(item).closed);
    }

    @Test
    void backFromClosingChangesNothing() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("4", "1", "3", "0").open(owner);

        assertTrue(item(item).closed.isEmpty());
    }

    @Test
    void busyDatesCannotBeClosed() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        approvedRent(item, today);

        controller("4", "1", "3", "1", "1").open(owner);

        assertTrue(output().contains("Период занят или уже закрыт."));
        assertTrue(item(item).closed.isEmpty());
    }

    @Test
    void closedDatesAreShownInCard() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        closeTomorrow(item);

        controller("1", "1").open(renter);

        assertTrue(output().contains("Закрыта владельцем" + " ".repeat(7) + "на " + Dates.show(tomorrow)));
    }

    @Test
    void ownerOpensClosedDates() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        closeTomorrow(item);

        controller("4", "1", "4", "1").open(owner);

        assertTrue(output().contains("Какие даты открыть для аренды?"));
        assertTrue(output().contains("Вещь снова можно взять на " + Dates.show(tomorrow) + "."));
        assertTrue(item(item).closed.isEmpty());
    }

    @Test
    void backFromOpeningKeepsDates() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        closeTomorrow(item);

        controller("4", "1", "4", "0").open(owner);

        assertEquals(1, item(item).closed.size());
    }

    @Test
    void ownerMarksItemBroken() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        UUID request = approvedRent(item, tomorrow);

        controller("4", "1", "4", "1").open(owner);

        assertTrue(output().contains("Вещь пропадёт из каталога, подтверждённые брони отменятся."));
        assertTrue(output().contains("Вещь отмечена сломанной и убрана из каталога."));
        assertTrue(output().contains("Палатка — аренда бесплатно — сломана"));
        assertTrue(item(item).broken);
        assertEquals(Stage.CANCELLED, item(item).requests.get(request).stage);
    }

    @Test
    void brokenMarkCanBeCancelled() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("4", "1", "4", "0").open(owner);

        assertFalse(item(item).broken);
    }

    @Test
    void itemBrokenDuringRentOpensDispute() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        UUID request = approvedRent(item, today);
        act(owner, catalog -> catalog.handover(request));
        act(renter, catalog -> catalog.handover(request));

        controller("4", "1", "4", "1").open(owner);

        Complaint complaint = item(item).complaints.values().iterator().next();
        assertEquals(request, complaint.subject);
        assertEquals("Поломка во время аренды", complaint.reason);
    }

    @Test
    void ownerMarksItemRepaired() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        act(owner, catalog -> catalog.repair(item, true));

        controller("4", "1", "4").open(owner);

        assertTrue(output().contains("Отметить: вещь починена"));
        assertTrue(output().contains("Вещь снова исправна."));
        assertFalse(item(item).broken);
    }

    @Test
    void saleItemHasNoCalendar() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("4", "1").open(owner);

        assertFalse(output().contains("Закрыть даты"));
        assertFalse(output().contains("Отметить: вещь сломана"));
    }
}
