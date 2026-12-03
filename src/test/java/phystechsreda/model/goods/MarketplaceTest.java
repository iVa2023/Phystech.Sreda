package phystechsreda.model.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.goods.Marketplace.Card;
import phystechsreda.model.goods.Marketplace.Event;
import phystechsreda.model.goods.Marketplace.Item;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Request;
import phystechsreda.model.goods.Marketplace.Stage;
import phystechsreda.model.goods.Marketplace.Terms;

class MarketplaceTest {
    private final LocalDate day = LocalDate.of(2026, 12, 1);

    private Card card() {
        return new Card("Палатка", "На четверых", "Спорт", "Новая", Offer.BOTH, Terms.DEPOSIT,
                new BigDecimal("300.00"), new BigDecimal("500.50"), "photo.png", "общежитие 6", "2", "412", 3);
    }

    @Test
    void periodEndingBeforeStartIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new Period(day, day.minusDays(1)));

        assertEquals("Проверьте начало и конец периода.", error.getMessage());
    }

    @Test
    void periodWithoutStartIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Period(null, day));
    }

    @Test
    void crossingPeriodsOverlap() {
        Period first = new Period(day, day.plusDays(3));
        Period second = new Period(day.plusDays(2), day.plusDays(5));

        assertTrue(first.overlaps(second));
        assertTrue(second.overlaps(first));
    }

    @Test
    void periodsSharingOneDayOverlap() {
        assertTrue(new Period(day, day.plusDays(1)).overlaps(new Period(day.plusDays(1), day.plusDays(2))));
    }

    @Test
    void separatePeriodsDoNotOverlap() {
        assertFalse(new Period(day, day.plusDays(1)).overlaps(new Period(day.plusDays(2), day.plusDays(3))));
    }

    @Test
    void cardRemovesTrailingZeros() {
        Card card = card();

        assertEquals("300", card.rentAmount().toPlainString());
        assertEquals("500.5", card.price().toPlainString());
    }

    @Test
    void cardAllowsMissingAmounts() {
        Card card = new Card("Чайник", "Электрический", "Техника", "Новая", Offer.RENT, Terms.FREE,
                null, null, "photo.png", "общежитие 6", "2", "412", 0);

        assertNull(card.rentAmount());
        assertNull(card.price());
    }

    @Test
    void presentationChangesOnlyDescriptionAndPhoto() {
        Card changed = card().withPresentation("Новое описание", "new.png");

        assertEquals("Новое описание", changed.description());
        assertEquals("new.png", changed.photo());
        assertEquals(card().title(), changed.title());
        assertEquals(card().price(), changed.price());
        assertEquals(card().room(), changed.room());
    }

    @Test
    void itemCopiesTermsFromCard() {
        Item item = new Item();

        item.setCard(card());

        assertEquals(Offer.BOTH, item.offer);
        assertEquals(Terms.DEPOSIT, item.terms);
        assertEquals("300", item.rentAmount.toPlainString());
        assertEquals("photo.png", item.photo);
        assertEquals("общежитие 6", item.building);
        assertEquals("2", item.floor);
        assertEquals("412", item.room);
        assertEquals(3, item.minimumRating);
    }

    @Test
    void newRequestIsPending() {
        Request request = new Request();

        assertEquals(Stage.PENDING, request.stage);
        assertFalse(request.reserved());
        assertFalse(request.held());
        assertFalse(request.finished());
    }

    @Test
    void approvedRequestIsReservedButNotHeld() {
        Request request = new Request();
        request.stage = Stage.APPROVED;

        assertTrue(request.reserved());
        assertFalse(request.held());
    }

    @Test
    void overdueRequestIsStillHeld() {
        Request request = new Request();
        request.stage = Stage.OVERDUE;

        assertTrue(request.held());
        assertTrue(request.reserved());
    }

    @Test
    void soldRequestIsFinished() {
        Request request = new Request();
        request.stage = Stage.SOLD;

        assertTrue(request.finished());
        assertFalse(request.reserved());
    }

    @Test
    void eventVersionJoinsAllFields() {
        Event event = new Event(UUID.randomUUID(), "PUBLISHED", "01.12 19:00", "01.12 21:00", "Актовый зал");

        assertEquals("PUBLISHED\n01.12 19:00\n01.12 21:00\nАктовый зал", event.version());
    }

    @Test
    void shortEventHasNoEndAndPlace() {
        Event event = new Event(UUID.randomUUID(), "DRAFT", "01.12 19:00");

        assertNull(event.ends());
        assertEquals("", event.location());
        assertEquals("DRAFT\n01.12 19:00\n\n", event.version());
    }

    @Test
    void newMarketplaceIsEmpty() {
        Marketplace market = new Marketplace();

        assertTrue(market.items.isEmpty());
        assertTrue(market.members.isEmpty());
        assertTrue(market.events.isEmpty());
        assertTrue(market.tasks.isEmpty());
    }
}
