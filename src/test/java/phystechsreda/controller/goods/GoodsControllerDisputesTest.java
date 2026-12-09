package phystechsreda.controller.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Complaint;
import phystechsreda.model.goods.Marketplace.DepositDecision;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Request;
import phystechsreda.model.goods.Marketplace.Stage;
import phystechsreda.model.goods.Marketplace.Terms;

class GoodsControllerDisputesTest extends GoodsConsoleTest {
    private final LocalDate today = LocalDate.now();
    private UUID tent;

    private UUID approvedRent(Terms terms) {
        tent = addItem(owner, "Палатка", Offer.RENT, terms);
        UUID request = market.transact(state -> catalog(state, renter)
                .request(tent, Action.RENT, new Period(today, today), null, null));
        act(owner, catalog -> catalog.decide(request, true));
        return request;
    }

    private UUID issuedRent(Terms terms) {
        UUID request = approvedRent(terms);
        if (terms == Terms.DEPOSIT) {
            act(owner, catalog -> catalog.deposit(request, false));
        }
        act(owner, catalog -> catalog.handover(request));
        act(renter, catalog -> catalog.handover(request));
        return request;
    }

    private void dispute(UUID request) {
        act(renter, catalog -> catalog.complaint(tent, request, "Вещь сломалась"));
    }

    private Request request(UUID id) {
        return item(tent).requests.get(id);
    }

    private Complaint complaint() {
        return item(tent).complaints.values().iterator().next();
    }

    @Test
    void moderatorWithoutDisputesSeesMessage() {
        controller("").disputes(moderator);

        assertTrue(output().contains("Модерация / Споры в барахолке"));
        assertTrue(output().contains("Открытых споров нет."));
    }

    @Test
    void userCannotSeeDisputes() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> controller().disputes(renter));

        assertEquals("Требуются права модератора.", error.getMessage());
    }

    @Test
    void moderatorReturnsDeposit() {
        UUID request = issuedRent(Terms.DEPOSIT);
        dispute(request);

        controller("1", "1", "Вещь сломалась до аренды").disputes(moderator);

        assertTrue(output().contains("Палатка — аренда на "));
        assertTrue(output().contains(" — Вещь сломалась"));
        assertTrue(output().contains("Спор открыл" + " ".repeat(14) + "получатель"));
        assertTrue(output().contains("Спор закрыт, сделка завершена."));
        assertTrue(output().contains("Открытых споров нет."));
        assertEquals(Stage.RETURNED, request(request).stage);
        assertTrue(request(request).depositReturned);
        assertEquals("Вещь сломалась до аренды Залог возвращён.", complaint().resolution);
    }

    @Test
    void moderatorKeepsDeposit() {
        UUID request = issuedRent(Terms.DEPOSIT);
        dispute(request);

        controller("1", "2", "Вещь сломал получатель").disputes(moderator);

        assertEquals(Stage.RETURNED, request(request).stage);
        assertFalse(request(request).depositReturned);
        assertEquals(DepositDecision.RETAINED, request(request).depositDecision);
        String messages = String.join("\n", inbox(renter));
        assertTrue(messages.contains("решение модератора: Вещь сломал получатель Залог удержан."));
    }

    @Test
    void moderatorClosesDealWithoutDeposit() {
        UUID request = issuedRent(Terms.FREE);
        dispute(request);

        controller("1", "1", "Вещь вернули").disputes(moderator);

        assertTrue(output().contains("Закрыть сделку"));
        assertEquals(Stage.RETURNED, request(request).stage);
    }

    @Test
    void moderatorClosesOnlyDispute() {
        UUID request = issuedRent(Terms.FREE);
        dispute(request);

        controller("1", "2", "Договоритесь сами").disputes(moderator);

        assertTrue(output().contains("Спор закрыт, сделка продолжается."));
        assertEquals(Stage.ISSUED, request(request).stage);
        assertEquals("Договоритесь сами", complaint().resolution);
    }

    @Test
    void dealBeforeHandoverCanOnlyCloseDispute() {
        UUID request = approvedRent(Terms.FREE);
        dispute(request);

        controller("1", "1", "Решено").disputes(moderator);

        assertFalse(output().contains("Закрыть сделку"));
        assertEquals(Stage.APPROVED, request(request).stage);
        assertEquals("Решено", complaint().resolution);
    }

    @Test
    void backFromDecisionChangesNothing() {
        UUID request = issuedRent(Terms.FREE);
        dispute(request);

        controller("1", "1", "0").disputes(moderator);

        assertNull(complaint().resolution);
    }

    @Test
    void emptyDecisionIsAskedAgain() {
        UUID request = issuedRent(Terms.FREE);
        dispute(request);

        controller("1", "1", "", "0").disputes(moderator);

        assertTrue(output().contains("Решение не может быть пустым."));
    }

    @Test
    void backFromDisputeKeepsIt() {
        UUID request = issuedRent(Terms.FREE);
        dispute(request);

        controller("1", "0").disputes(moderator);

        assertNull(complaint().resolution);
    }
}
