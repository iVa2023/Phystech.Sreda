package phystechsreda.service.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.goods.Marketplace;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Card;
import phystechsreda.model.goods.Marketplace.Event;
import phystechsreda.model.goods.Marketplace.Member;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Request;
import phystechsreda.model.goods.Marketplace.Stage;
import phystechsreda.model.goods.Marketplace.Terms;

class GoodsServiceRulesTest {
    private final Marketplace market = new Marketplace();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-19T09:00:00Z"), ZoneOffset.UTC);
    private final LocalDate today = LocalDate.now(clock);
    private final UUID owner = member("Иван");
    private final UUID renter = member("Мария");
    private final UUID moderator = member("Анна");

    private UUID member(String name) {
        Member member = new Member();
        member.id = UUID.randomUUID();
        member.name = name;
        member.phone = "+79000000001";
        market.members.put(member.id, member);
        return member.id;
    }

    private GoodsService as(UUID user) {
        return new GoodsService(market, user, user.equals(moderator), true, true, clock);
    }

    private UUID tent() {
        Card card = new Card("Палатка", "На четверых", "Спорт", "Новая", Offer.RENT, Terms.FREE, null, null,
                "photo.png", "общежитие 6", "2", "412", 0);
        UUID id = as(owner).saveCard(null, card);
        as(owner).publish(id);
        return id;
    }

    private UUID event() {
        UUID id = UUID.randomUUID();
        market.events.put(id, new Event(renter, "PUBLISHED", "2026-11-25 12:00", null, "Лес"));
        return id;
    }

    private Period days(int from, int until) {
        return new Period(today.plusDays(from), today.plusDays(until));
    }

    private Request request(UUID item, UUID request) {
        return market.items.get(item).requests.get(request);
    }

    @Test
    void hidingItemDeclinesPendingRequests() {
        UUID item = tent();
        UUID request = as(renter).request(item, Action.RENT, days(1, 2), null, null);

        as(owner).hide(item, false);

        assertEquals(ListingStatus.ARCHIVED, market.items.get(item).status);
        assertEquals(Stage.DECLINED, request(item, request).stage);
    }

    @Test
    void complaintAboutTaskIsSaved() {
        UUID task = UUID.randomUUID();
        market.tasks.add(task);

        UUID complaint = as(renter).complaint(null, task, "Спам");

        assertTrue(market.members.get(renter).taskComplaints.containsKey(complaint));
        assertTrue(market.members.get(renter).messages.getFirst().contains("Жалоба на задание принята"));
    }

    @Test
    void complaintAboutUnknownTaskIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> as(renter).complaint(null, UUID.randomUUID(), "Спам"));

        assertEquals("Задание не найдено.", error.getMessage());
    }

    @Test
    void moderatorResolvesTaskComplaint() {
        UUID task = UUID.randomUUID();
        market.tasks.add(task);
        UUID complaint = as(renter).complaint(null, task, "Спам");

        as(moderator).resolve(null, complaint, "Задание скрыто");

        assertEquals("Задание скрыто", market.members.get(renter).taskComplaints.get(complaint).resolution);
        assertTrue(market.members.get(renter).messages.getLast().contains("Задание скрыто"));
    }

    @Test
    void unknownTaskComplaintCannotBeResolved() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> as(moderator).resolve(null, UUID.randomUUID(), "Решено"));

        assertEquals("Открытая жалоба не найдена.", error.getMessage());
    }

    @Test
    void pendingEventRentGetsNewDatesAtOnce() {
        UUID item = tent();
        UUID request = as(renter).request(item, Action.RENT, days(1, 2), null, event());

        as(renter).reschedule(request, days(3, 4));

        assertEquals(days(3, 4), request(item, request).dates);
        assertNull(request(item, request).proposedDates);
    }

    @Test
    void proposedDatesExpireAfterOneDay() {
        UUID item = tent();
        UUID request = as(renter).request(item, Action.RENT, days(1, 2), null, event());
        as(owner).decide(request, true);
        as(renter).reschedule(request, days(3, 4));
        Clock nextDay = Clock.offset(clock, Duration.ofHours(25));

        new GoodsService(market, owner, false, true, true, nextDay).tick();

        assertNull(request(item, request).proposedDates);
        assertEquals(days(1, 2), request(item, request).dates);
    }

    @Test
    void oldEventVersionIsUpdatedWithoutMessage() {
        UUID item = tent();
        UUID event = event();
        UUID request = as(renter).request(item, Action.RENT, days(1, 2), null, event);
        request(item, request).eventVersion = "2026-11-25 12:00 Лес";
        int messages = market.members.get(renter).messages.size();

        as(renter).tick();

        assertEquals(market.events.get(event).version(), request(item, request).eventVersion);
        assertEquals(messages, market.members.get(renter).messages.size());
    }

    @Test
    void priceWithTooManyDecimalsIsRejected() {
        Card card = new Card("Чайник", "Электрический", "Техника", "Новая", Offer.SALE, Terms.FREE, null,
                new BigDecimal("10.555"), "photo.png", "общежитие 6", "2", "412", 0);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> as(owner).saveCard(null, card));

        assertEquals("Проверьте цену продажи.", error.getMessage());
    }
}
