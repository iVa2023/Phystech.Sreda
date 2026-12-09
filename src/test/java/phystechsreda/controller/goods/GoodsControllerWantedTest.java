package phystechsreda.controller.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.controller.common.Dates;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Terms;
import phystechsreda.model.goods.Marketplace.Wanted;

class GoodsControllerWantedTest extends GoodsConsoleTest {

    private UUID wanted(String description) {
        return market.transact(state -> catalog(state, renter).wanted(description, null, "Недорого"));
    }

    private List<Wanted> requests() {
        return new ArrayList<>(member(renter).wanted.values());
    }

    @Test
    void sectionExplainsItself() {
        controller("6").open(renter);

        assertTrue(output().contains("Барахолка / Ищу вещь"));
        assertTrue(output().contains("Не нашли нужную вещь?"));
    }

    @Test
    void requestWithoutDatesIsCreated() {
        controller("6", "3", "Палатка", "1", "Недорого", "4").open(renter);

        assertTrue(output().contains("Барахолка / Ищу вещь — шаг 3 из 3"));
        assertTrue(output().contains("Проверьте запрос."));
        assertTrue(output().contains("Готово: запрос опубликован."));
        Wanted request = requests().getFirst();
        assertEquals("Палатка", request.description);
        assertNull(request.dates);
        assertEquals("Недорого", request.conditions);
    }

    @Test
    void requestWithDatesIsCreated() {
        controller("6", "3", "Палатка", "2", "1", "3", "Недорого", "4").open(renter);

        assertEquals(new Period(LocalDate.now(), LocalDate.now().plusDays(2)), requests().getFirst().dates);
    }

    @Test
    void backFromPeriodReturnsToDatesQuestion() {
        controller("6", "3", "Палатка", "2", "0", "1", "Недорого", "4").open(renter);

        assertEquals(2, times("Когда нужна вещь?"));
        assertNull(requests().getFirst().dates);
    }

    @Test
    void reviewChangesEveryRow() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);

        controller("6", "3", "Палатка", "1", "Недорого", "1", "Шатёр", "2", "2", "2", "1", "3", "Бесплатно", "4")
                .open(renter);

        Wanted request = requests().getFirst();
        assertEquals("Шатёр", request.description);
        assertEquals(new Period(tomorrow, tomorrow), request.dates);
        assertEquals("Бесплатно", request.conditions);
    }

    @Test
    void leavingReviewSavesNothing() {
        controller("6", "3", "Палатка", "1", "Недорого", "0").open(renter);

        assertTrue(output().contains("Запрос не создан."));
        assertTrue(requests().isEmpty());
    }

    @Test
    void backFromConditionsReturnsToDates() {
        controller("6", "3", "Палатка", "1", "0", "0", "0").open(renter);

        assertEquals(2, times("шаг 2 из 3"));
        assertEquals(2, times("шаг 1 из 3"));
        assertTrue(output().contains("Запрос не создан."));
    }

    @Test
    void emptyDescriptionIsAskedAgain() {
        controller("6", "3", "", "0").open(renter);

        assertTrue(output().contains("Напишите, что ищете."));
    }

    @Test
    void userWithoutVerifiedEmailCannotPublishRequest() {
        accounts.updatePhystechEmail(renter.id(), "new@phystech.edu");

        controller("6", "3", "Палатка", "1", "Недорого", "4", "0").open(renter);

        assertTrue(output().contains("Нет допуска."));
        assertTrue(output().contains("Запрос не создан."));
        assertTrue(requests().isEmpty());
    }

    @Test
    void othersRequestsAreListed() {
        wanted("Ищу палатку");

        controller("6", "1").open(owner);

        assertTrue(output().contains("Ищу палатку — даты не важны"));
    }

    @Test
    void requestDatesAreShown() {
        LocalDate today = LocalDate.now();
        market.transact(state -> catalog(state, renter)
                .wanted("Ищу палатку", new Period(today, today.plusDays(1)), "Недорого"));

        controller("6", "1").open(owner);

        assertTrue(output().contains("Ищу палатку — с " + Dates.show(today) + " по " + Dates.show(today.plusDays(1))));
    }

    @Test
    void ownRequestsAreNotInOthersList() {
        wanted("Ищу палатку");

        controller("6", "1").open(renter);

        assertTrue(output().contains("Сейчас никто ничего не ищет."));
    }

    @Test
    void ownerOffersItemToRequest() {
        UUID request = wanted("Ищу палатку");
        UUID tent = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("6", "1", "1", "1", "1").open(owner);

        assertTrue(output().contains("Пользователь Номер2, +79000000002"));
        assertTrue(output().contains("Недорого"));
        assertTrue(output().contains("Какую свою вещь предлагаете?"));
        assertTrue(output().contains("Вещь «Палатка» предложена. Автор запроса получит уведомление."));
        assertTrue(member(renter).wanted.get(request).replies.contains(tent));
        assertTrue(inbox(renter).getFirst().contains("предложили вещь «Палатка»"));
    }

    @Test
    void offerWithoutOwnItemsShowsHint() {
        wanted("Ищу палатку");

        controller("6", "1", "1", "1").open(owner);

        assertTrue(output().contains("У вас нет вещей в каталоге. Сначала добавьте вещь."));
    }

    @Test
    void backFromOwnItemsSendsNothing() {
        UUID request = wanted("Ищу палатку");
        addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("6", "1", "1", "1", "0").open(owner);

        assertTrue(member(renter).wanted.get(request).replies.isEmpty());
    }

    @Test
    void sameItemCannotBeOfferedTwice() {
        UUID request = wanted("Ищу палатку");
        UUID tent = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        act(owner, catalog -> catalog.reply(request, tent));

        controller("6", "1", "1", "1", "1").open(owner);

        assertTrue(output().contains("Отклик недоступен или уже отправлен."));
    }

    @Test
    void authorOpensOfferedItem() {
        UUID request = wanted("Ищу палатку");
        UUID tent = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        act(owner, catalog -> catalog.reply(request, tent));

        controller("6", "2", "1", "1").open(renter);

        assertTrue(output().contains("Ищу палатку — предложили вещей: 1"));
        assertTrue(output().contains("Вам предложили вещи."));
        assertTrue(output().contains("Палатка — аренда бесплатно — свободна"));
        assertTrue(output().contains("Барахолка / Палатка"));
        assertTrue(output().contains("Взять в аренду"));
    }

    @Test
    void authorWithoutOffersSeesMessage() {
        wanted("Ищу палатку");

        controller("6", "2", "1").open(renter);

        assertTrue(output().contains("Пока никто не предложил вещь."));
        assertTrue(output().contains(Dates.show(LocalDate.now().plusDays(14))));
    }

    @Test
    void authorMarksRequestFound() {
        UUID request = wanted("Ищу палатку");

        controller("6", "2", "1", "1").open(renter);

        assertTrue(output().contains("Запрос закрыт."));
        assertTrue(output().contains("Открытых запросов нет."));
        assertTrue(member(renter).wanted.get(request).found);
    }
}
