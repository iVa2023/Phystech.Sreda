package phystechsreda.service;

import org.junit.jupiter.api.Test;
import phystechsreda.model.Marketplace;
import phystechsreda.model.Marketplace.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GoodsServiceTest {
    final Marketplace m = new Marketplace();
    Clock clock = Clock.fixed(Instant.parse("2026-11-19T09:00:00Z"), ZoneOffset.UTC);
    final LocalDate day = LocalDate.now(clock);
    final UUID owner = user(), renter = user(), other = user(), mod = user();

    UUID user() {
        Member u = new Member();
        u.id = UUID.randomUUID(); u.name = "Студент"; u.phone = "телефон";
        m.members.put(u.id,u);
        return u.id;
    }
    GoodsCatalog as(UUID id) { return new GoodsCatalog(m,id,id.equals(mod),true,true,clock); }
    UUID listing(UUID who) {
        var card = new Card("Проектор","HD","Техника","Новый",Offer.BOTH,Terms.DEPOSIT,BigDecimal.TEN,
                BigDecimal.TEN,"photo.png","1","2","201",0);
        UUID id = as(who).saveCard(null,card);
        as(who).publish(id);
        return id;
    }
    Period period(int start, int end) { return new Period(day.plusDays(start),day.plusDays(end)); }
    UUID rent(UUID i, UUID who, int start, int end) { return as(who).request(i,Action.RENT,period(start,end),null,null); }
    Request get(UUID i, UUID r) { return m.items.get(i).requests.get(r); }
    void issued(UUID i, UUID r) {
        as(owner).decide(r,true);
        as(owner).deposit(r,false);
        as(owner).handover(r);
        assertEquals(Stage.APPROVED,get(i,r).stage);
        as(renter).handover(r);
        assertEquals(Stage.ISSUED,get(i,r).stage);
    }
    @Test void rentalCalendarDepositReturnAndRatings() {
        UUID i = listing(owner), r = rent(i,renter,0,3), conflict = rent(i,other,2,4);
        UUID next = rent(i,other,4,6);
        issued(i,r);
        assertEquals(Stage.DECLINED,get(i,conflict).stage);
        as(owner).decide(next,true);
        assertThrows(IllegalArgumentException.class, () -> as(owner).hide(i,true));
        assertThrows(IllegalArgumentException.class, () -> as(renter).extension(r,day.plusDays(4),false));
        assertThrows(IllegalArgumentException.class, () -> as(other).giveBack(r));
        as(renter).giveBack(r);
        assertThrows(IllegalArgumentException.class, () -> as(owner).giveBack(r));
        as(renter).deposit(r,true);
        as(owner).giveBack(r);
        as(renter).review(r,4,"Хорошо",5,"Работает");
        as(owner).review(r,5,"В срок",null,"");
        assertEquals(5,as(owner).rating(renter));
        assertThrows(IllegalArgumentException.class, () -> as(renter).review(r,1,"",null,""));
        assertTrue(as(other).card(i).stream().anyMatch(v -> v.contains("Работает")));
    }
    @Test void swapReservesBothItemsAndCanBeCancelled() {
        UUID i = listing(owner), offered = listing(renter);
        UUID swap = as(renter).request(i,Action.SWAP,null,offered,null);
        as(owner).decide(swap,true);
        assertThrows(IllegalArgumentException.class, () -> rent(offered,other,0,1));
        as(renter).cancel(swap);
        swap = as(renter).request(i,Action.SWAP,null,offered,null);
        as(owner).decide(swap,true);
        as(owner).handover(swap);
        as(renter).handover(swap);
        assertTrue(m.items.get(i).sold && m.items.get(offered).sold);
    }
    @Test void buyoutOnlyByCurrentRenter() {
        UUID i = listing(owner), r = rent(i,renter,0,2);
        issued(i,r);
        assertThrows(IllegalArgumentException.class, () -> as(other).request(i,Action.BUY,null,null,null));
        UUID buy = as(renter).request(i,Action.BUY,null,null,null);
        as(owner).decide(buy,true);
        as(renter).deposit(r,true);
        as(owner).handover(buy);
        as(renter).handover(buy);
        assertEquals(Stage.RETURNED,get(i,r).stage);
        assertTrue(m.items.get(i).sold);
    }
    @Test void timeoutRepairAndMandatoryDisputeNotifications() {
        UUID i = listing(owner), r = rent(i,renter,0,2);
        UUID pending = rent(i,other,3,4);
        issued(i,r);
        as(other).mute(true);
        as(renter).mute(true);
        clock = Clock.offset(clock,Duration.ofDays(3));
        as(owner).tick();
        assertEquals(Stage.DECLINED,get(i,pending).stage);
        assertEquals(Stage.OVERDUE,get(i,r).stage);
        as(owner).repair(i,true);
        var c = m.items.get(i).complaints.values().iterator().next();
        assertThrows(IllegalArgumentException.class, () -> as(renter).deposit(r,true));
        as(mod).settle(i,c.id,"Согласовано удержание",false);
        assertEquals(Stage.RETURNED,get(i,r).stage);
        assertTrue(as(renter).dashboard("уведомления").stream().anyMatch(v -> v.contains("Просрочка")));
        as(owner).repair(i,false);
    }
    @Test void discoveryCalendarAndEventRescheduling() {
        as(renter).subscribe("техника");
        UUID i = listing(owner);
        assertFalse(as(renter).dashboard("уведомления").isEmpty());
        as(renter).favorite(i);
        UUID wanted = as(renter).wanted("Ищу проектор",period(1,3),"С залогом");
        as(owner).reply(wanted,i);
        as(renter).found(wanted);
        assertTrue(as(owner).wantedList().isEmpty());
        as(owner).calendar(i,period(1,2),true);
        assertThrows(IllegalArgumentException.class, () -> rent(i,renter,2,3));
        var f = new GoodsCatalog.Filter("проек",Offer.RENT,"Техника",Terms.DEPOSIT,BigDecimal.TEN,"1","2",period(2,3));
        assertTrue(as(renter).search(f).isEmpty());
        as(owner).calendar(i,period(1,2),false);
        assertEquals(1,as(renter).search(f).size());
        UUID event = UUID.randomUUID();
        m.events.put(event,new Event(renter,"PUBLISHED","понедельник"));
        UUID r = as(renter).request(i,Action.RENT,period(2,3),null,event);
        as(owner).decide(r,true);
        m.events.put(event,new Event(renter,"PUBLISHED","вторник"));
        as(renter).tick();
        as(renter).reschedule(r,period(3,4));
        assertEquals(Stage.PENDING,get(i,r).stage);
        as(owner).decide(r,true);
        as(renter).extension(r,day.plusDays(5),false);
        as(owner).extension(r,null,true);
        assertEquals(day.plusDays(5),get(i,r).dates.until());
    }
    @Test void complaintModerationAndBlockingKeepHistory() {
        UUID i = listing(owner);
        UUID c = as(other).complaint(i,i,"Неверное описание");
        assertThrows(IllegalArgumentException.class, () -> as(other).moderate(i,true,"скрыть"));
        as(mod).moderate(i,true,"Исправьте");
        assertThrows(IllegalArgumentException.class, () -> as(other).card(i));
        as(owner).resubmit(i);
        as(mod).moderate(i,false,"Одобрено");
        as(mod).resolve(i,c,"Исправлено");
        UUID r = rent(i,renter,0,1);
        issued(i,r);
        as(mod).block(owner,"Жалоба");
        assertThrows(IllegalArgumentException.class, () -> rent(i,other,5,6));
        assertFalse(as(renter).dashboard("аренда").isEmpty());
    }
}
