package phystechsreda.controller.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.controller.common.Dates;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Card;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Request;
import phystechsreda.model.goods.Marketplace.Terms;
import phystechsreda.repository.events.JdbcEventsRepository;

class GoodsControllerCatalogTest extends GoodsConsoleTest {

    @Test
    void constructorRejectsMissingRepository() {
        assertThrows(NullPointerException.class, () -> new GoodsController(screen(), null, profiles, null));
    }

    @Test
    void emptyCatalogSaysNothingFound() {
        controller("1").open(renter);

        assertTrue(output().contains("Барахолка / Все вещи"));
        assertTrue(output().contains("Ничего не найдено."));
    }

    @Test
    void catalogShowsItemsOfOtherUsers() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("1").open(renter);

        assertTrue(output().contains("Чайник — продажа за 500 руб. — свободна"));
    }

    @Test
    void catalogHidesOwnItems() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("1").open(owner);

        assertTrue(output().contains("Ничего не найдено."));
    }

    @Test
    void itemCardShowsDetails() {
        addItem(owner, "Палатка", Offer.RENT, Terms.DEPOSIT);

        controller("1", "1").open(renter);

        assertTrue(output().contains("Барахолка / Палатка"));
        assertTrue(output().contains("аренда под залог 300 руб."));
        assertTrue(output().contains("общежитие 6, комната 412"));
        assertTrue(output().contains("Пользователь Номер1, +79000000001, рейтинг: нет оценок"));
        assertTrue(output().contains("Взять в аренду"));
        assertFalse(output().contains("Купить"));
    }

    @Test
    void itemCardShowsRentAndSaleTogether() {
        addItem(owner, "Велосипед", Offer.BOTH, Terms.FEE);

        controller("1", "1").open(renter);

        assertTrue(output().contains("аренда за 300 руб., продажа за 500 руб."));
        assertTrue(output().contains("Взять в аренду"));
        assertTrue(output().contains("Купить"));
    }

    @Test
    void itemCardShowsMinimumRating() {
        addItem(owner, new Card("Палатка", "Хорошая вещь", "Спорт", "Новая", Offer.RENT, Terms.FREE,
                null, null, "—", "общежитие 6", "—", "412", 4));

        controller("1", "1").open(renter);

        assertTrue(output().contains("аренда бесплатно"));
        assertTrue(output().contains("получателям с рейтингом не ниже 4"));
    }

    @Test
    void itemCardShowsBusyDates() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        LocalDate today = LocalDate.now();
        UUID request = market.transact(state -> catalog(state, renter)
                .request(item, Action.RENT, new Period(today, today.plusDays(2)), null, null));
        act(owner, catalog -> catalog.decide(request, true));

        controller("1", "1").open(moderator);

        assertTrue(output().contains("Палатка — аренда бесплатно — забронирована"));
        assertTrue(output().contains("с " + Dates.show(today) + " по " + Dates.show(today.plusDays(2))));
    }

    @Test
    void buyingSendsRequestToOwner() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("1", "1", "1").open(renter);

        assertTrue(output().contains("Заявка на покупку отправлена владельцу."));
        Request request = item(item).requests.values().iterator().next();
        assertEquals(Action.BUY, request.action);
        assertEquals(renter.id(), request.applicant);
    }

    @Test
    void rentingFromTodaySendsRequest() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("1", "1", "1", "1", "3").open(renter);

        assertTrue(output().contains("Заявка на аренду отправлена владельцу."));
        Request request = item(item).requests.values().iterator().next();
        assertEquals(new Period(LocalDate.now(), LocalDate.now().plusDays(2)), request.dates);
    }

    @Test
    void rentingFromTomorrowSendsRequest() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("1", "1", "1", "2", "1").open(renter);

        Request request = item(item).requests.values().iterator().next();
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        assertEquals(new Period(tomorrow, tomorrow), request.dates);
    }

    @Test
    void rentingFromChosenDateSendsRequest() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        LocalDate start = LocalDate.now().plusDays(5);

        controller("1", "1", "1", "3", Dates.show(start), "2").open(renter);

        Request request = item(item).requests.values().iterator().next();
        assertEquals(new Period(start, start.plusDays(1)), request.dates);
    }

    @Test
    void pastStartDateIsRejected() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("1", "1", "1", "3", "01.01.2020", "0").open(renter);

        assertTrue(output().contains("Эта дата уже прошла."));
        assertTrue(item(item).requests.isEmpty());
    }

    @Test
    void unreadableStartDateIsRejected() {
        addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("1", "1", "1", "3", "завтра").open(renter);

        assertTrue(output().contains("Не получилось прочитать дату. Пример: 25.11"));
    }

    @Test
    void wrongNumberOfDaysIsRejected() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("1", "1", "1", "1", "400").open(renter);

        assertTrue(output().contains("Введите число дней от 1 до 365."));
        assertTrue(item(item).requests.isEmpty());
    }

    @Test
    void backFromRentDateSendsNothing() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("1", "1", "1", "0").open(renter);

        assertTrue(output().contains("С какого дня нужна вещь?"));
        assertTrue(item(item).requests.isEmpty());
    }

    @Test
    void backFromRentDaysSendsNothing() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("1", "1", "1", "1", "0").open(renter);

        assertTrue(output().contains("На сколько дней берёте вещь?"));
        assertTrue(item(item).requests.isEmpty());
    }

    @Test
    void lowRatingShowsError() {
        addItem(owner, new Card("Палатка", "Хорошая вещь", "Спорт", "Новая", Offer.RENT, Terms.FREE,
                null, null, "—", "общежитие 6", "—", "412", 4));

        controller("1", "1", "1", "1", "1").open(renter);

        assertTrue(output().contains("Рейтинг ниже порога владельца."));
    }

    @Test
    void userWithoutVerifiedEmailCannotBuy() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        accounts.updatePhystechEmail(renter.id(), "new@phystech.edu");

        controller("1", "1", "1").open(renter);

        assertTrue(output().contains("Нет допуска. Проверьте подтверждение почты и ограничения аккаунта."));
    }

    @Test
    void complaintIsSentToModerator() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("1", "1", "2", "Обман").open(renter);

        assertTrue(output().contains("Что не так с объявлением?"));
        assertTrue(output().contains("Жалоба отправлена модератору."));
    }

    @Test
    void moderatorHidesItem() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("1", "1", "2", "Запрещённая вещь").open(moderator);

        assertTrue(output().contains("Объявление скрыто из каталога."));
        assertTrue(item(item).moderatorHidden);
        assertTrue(output().contains("Ничего не найдено."));
    }

    @Test
    void searchByWordShowsMatchingItems() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        addItem(owner, "Стул", Offer.SALE, Terms.FREE);

        controller("2", "чайник", "1", "1").open(renter);

        assertTrue(output().contains("Барахолка / Поиск"));
        assertTrue(output().contains("Чайник — "));
        assertFalse(output().contains("Стул — "));
    }

    @Test
    void searchByCategoryShowsMatchingItems() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        addItem(owner, new Card("Стул", "Деревянный", "Мебель", "Новая", Offer.SALE, Terms.FREE,
                null, BigDecimal.TEN, "—", "общежитие 6", "—", "412", 0));

        controller("2", "", "3", "1").open(renter);

        assertTrue(output().contains("Стул — продажа за 10 руб."));
        assertFalse(output().contains("Чайник — "));
    }

    @Test
    void searchForRentShowsRentableItems() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("2", "", "1", "2").open(renter);

        assertTrue(output().contains("Палатка — "));
        assertFalse(output().contains("Чайник — "));
    }

    @Test
    void searchForSaleShowsItemsForSale() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("2", "", "1", "3").open(renter);

        assertTrue(output().contains("Чайник — "));
        assertFalse(output().contains("Палатка — "));
    }

    @Test
    void searchWithoutMatchesSaysNothingFound() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("2", "утюг", "1", "1").open(renter);

        assertTrue(output().contains("Ничего не найдено."));
    }

    @Test
    void backFromFirstSearchStepLeavesSearch() {
        controller("2", "0").open(renter);

        assertTrue(output().contains("Барахолка / Поиск — шаг 1 из 3"));
        assertFalse(output().contains("шаг 2 из 3"));
    }

    @Test
    void backFromCategoryReturnsToWord() {
        controller("2", "чайник", "0").open(renter);

        assertEquals(2, times("шаг 1 из 3"));
        assertEquals(1, times("шаг 2 из 3"));
    }

    @Test
    void backFromNeedReturnsToCategory() {
        controller("2", "", "1", "0").open(renter);

        assertEquals(2, times("шаг 2 из 3"));
        assertEquals(1, times("шаг 3 из 3"));
    }

    @Test
    void rentForEventWithoutRentableItems() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller().rentForEvent(renter, UUID.randomUUID());

        assertTrue(output().contains("Сейчас никто не сдаёт вещи в аренду."));
    }

    @Test
    void rentForEventSendsRequestWithEvent() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        UUID event = new JdbcEventsRepository(source).create(renter.id(), new EventListing.Details("Поход",
                "Поход в лес", "Спорт", "Лес", OffsetDateTime.now().plusDays(1), null, null)).id();

        controller("1", "1", "2").rentForEvent(renter, event);

        assertTrue(output().contains("Барахолка / Вещи для события"));
        assertTrue(output().contains("Палатка — аренда бесплатно — свободна"));
        assertEquals(event, item(item).requests.values().iterator().next().event);
    }

    @Test
    void backFromEventItemsSendsNothing() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);

        controller("0").rentForEvent(renter, UUID.randomUUID());

        assertTrue(output().contains("Какую вещь хотите взять для события?"));
        assertTrue(item(item).requests.isEmpty());
    }

    @Test
    void reputationWithoutReviews() {
        assertEquals("Барахолка: пока нет оценок", controller().reputation(renter.id(), owner.id()));
    }
}
