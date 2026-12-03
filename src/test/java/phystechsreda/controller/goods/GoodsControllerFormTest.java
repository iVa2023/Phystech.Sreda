package phystechsreda.controller.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.goods.Marketplace.Item;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Terms;

class GoodsControllerFormTest extends GoodsConsoleTest {

    private GoodsController addingKettle(String... reviewLines) {
        List<String> lines = new ArrayList<>(List.of("3", "Чайник", "Электрический", "1", "1", "2", "500",
                "общежитие 6", "412"));
        lines.addAll(List.of(reviewLines));
        return controller(lines.toArray(new String[0]));
    }

    private Item onlyItem() {
        List<Item> items = items();
        assertEquals(1, items.size());
        return items.getFirst();
    }

    @Test
    void addedItemIsPublished() {
        addingKettle("8").open(owner);

        assertTrue(output().contains("Готово: вещь «Чайник» сохранена."));
        Item item = onlyItem();
        assertEquals("Чайник", item.card.title());
        assertEquals("Техника", item.card.category());
        assertEquals("Новая", item.card.condition());
        assertEquals(Offer.SALE, item.card.offer());
        assertEquals(0, new BigDecimal("500").compareTo(item.card.price()));
        assertEquals(ListingStatus.PUBLISHED, item.status);
    }

    @Test
    void reviewScreenShowsAllAnswers() {
        addingKettle().open(owner);

        assertTrue(output().contains("Барахолка / Вещь — проверка"));
        assertTrue(output().contains("продажа за 500 руб."));
        assertTrue(output().contains("общежитие 6, комната 412"));
        assertTrue(output().contains("подойдёт любой"));
        assertTrue(output().contains("Опубликовать вещь"));
    }

    @Test
    void leavingReviewWithoutSavingAddsNothing() {
        addingKettle("0").open(owner);

        assertTrue(output().contains("Вещь не сохранена."));
        assertTrue(items().isEmpty());
    }

    @Test
    void rentForFeeIsSaved() {
        controller("3", "Палатка", "На четверых", "5", "2", "1", "2", "300", "общежитие 6", "412", "8").open(owner);

        assertTrue(output().contains("Сколько берёте за аренду, в рублях?"));
        assertTrue(output().contains("аренда за 300 руб."));
        assertEquals(Terms.FEE, onlyItem().card.terms());
    }

    @Test
    void rentUnderDepositIsSaved() {
        controller("3", "Палатка", "На четверых", "5", "2", "1", "3", "1000", "общежитие 6", "412", "8").open(owner);

        assertTrue(output().contains("Какой залог, в рублях?"));
        assertTrue(output().contains("аренда под залог 1000 руб."));
        assertEquals(Terms.DEPOSIT, onlyItem().card.terms());
    }

    @Test
    void freeRentAndSaleAreSaved() {
        controller("3", "Книга", "Учебник", "3", "3", "3", "1", "200", "общежитие 6", "412", "8").open(owner);

        assertTrue(output().contains("аренда бесплатно, продажа за 200 руб."));
        assertEquals(Offer.BOTH, onlyItem().card.offer());
    }

    @Test
    void emptyTitleIsRejected() {
        controller("3", "").open(owner);

        assertTrue(output().contains("Название не может быть пустым."));
    }

    @Test
    void tooLongTitleIsRejected() {
        controller("3", "а".repeat(201)).open(owner);

        assertTrue(output().contains("Слишком длинно: до 200 символов."));
    }

    @Test
    void emptyDescriptionIsRejected() {
        controller("3", "Чайник", "").open(owner);

        assertTrue(output().contains("Опишите вещь хотя бы парой слов."));
    }

    @Test
    void wrongPriceIsRejected() {
        controller("3", "Чайник", "Электрический", "1", "1", "2", "дорого").open(owner);

        assertTrue(output().contains("Введите целое число рублей больше нуля."));
    }

    @Test
    void emptyBuildingIsRejected() {
        controller("3", "Чайник", "Электрический", "1", "1", "2", "500", "").open(owner);

        assertTrue(output().contains("Укажите общежитие или корпус."));
    }

    @Test
    void emptyRoomIsRejected() {
        controller("3", "Чайник", "Электрический", "1", "1", "2", "500", "общежитие 6", "").open(owner);

        assertTrue(output().contains("Укажите комнату."));
    }

    @Test
    void backFromFirstStepCancelsForm() {
        controller("3", "0").open(owner);

        assertTrue(output().contains("Вещь не добавлена."));
    }

    @Test
    void backFromDescriptionReturnsToTitle() {
        controller("3", "Чайник", "0").open(owner);

        assertEquals(2, times("Барахолка / Вещь — шаг 1 из 6"));
    }

    @Test
    void backFromCategoryReturnsToDescription() {
        controller("3", "Чайник", "Электрический", "0").open(owner);

        assertEquals(2, times("Барахолка / Вещь — шаг 2 из 6"));
    }

    @Test
    void backFromConditionReturnsToCategory() {
        controller("3", "Чайник", "Электрический", "1", "0").open(owner);

        assertEquals(2, times("Барахолка / Вещь — шаг 3 из 6"));
    }

    @Test
    void backFromOfferReturnsToCondition() {
        controller("3", "Чайник", "Электрический", "1", "1", "0").open(owner);

        assertEquals(2, times("Барахолка / Вещь — шаг 4 из 6"));
    }

    @Test
    void backFromTermsReturnsToOffer() {
        controller("3", "Чайник", "Электрический", "1", "1", "1", "0").open(owner);

        assertEquals(2, times("Что хотите сделать с вещью?"));
    }

    @Test
    void backFromRentAmountReturnsToOffer() {
        controller("3", "Чайник", "Электрический", "1", "1", "1", "2", "0").open(owner);

        assertEquals(2, times("Что хотите сделать с вещью?"));
    }

    @Test
    void backFromPriceReturnsToOffer() {
        controller("3", "Чайник", "Электрический", "1", "1", "2", "0").open(owner);

        assertEquals(2, times("Что хотите сделать с вещью?"));
    }

    @Test
    void backFromBuildingReturnsToOffer() {
        controller("3", "Чайник", "Электрический", "1", "1", "2", "500", "0").open(owner);

        assertEquals(2, times("Что хотите сделать с вещью?"));
    }

    @Test
    void backFromRoomReturnsToOffer() {
        controller("3", "Чайник", "Электрический", "1", "1", "2", "500", "общежитие 6", "0").open(owner);

        assertEquals(2, times("Что хотите сделать с вещью?"));
    }

    @Test
    void reviewCanChangeTitle() {
        addingKettle("1", "Новый чайник", "8").open(owner);

        assertTrue(output().contains("Барахолка / Вещь — изменение"));
        assertEquals("Новый чайник", onlyItem().card.title());
    }

    @Test
    void reviewCanChangeDescription() {
        addingKettle("2", "Почти новый", "8").open(owner);

        assertEquals("Почти новый", onlyItem().card.description());
    }

    @Test
    void reviewCanChangeCategory() {
        addingKettle("3", "7", "8").open(owner);

        assertEquals("Другое", onlyItem().card.category());
    }

    @Test
    void reviewCanChangeCondition() {
        addingKettle("4", "3", "8").open(owner);

        assertEquals("Есть следы использования", onlyItem().card.condition());
    }

    @Test
    void reviewCanChangeOffer() {
        addingKettle("5", "1", "1", "8").open(owner);

        assertEquals(Offer.RENT, onlyItem().card.offer());
        assertEquals(Terms.FREE, onlyItem().card.terms());
    }

    @Test
    void reviewCanChangePlace() {
        addingKettle("6", "корпус 2", "101", "8").open(owner);

        assertEquals("корпус 2", onlyItem().card.building());
        assertEquals("101", onlyItem().card.room());
    }

    @Test
    void reviewCanSetMinimumRating() {
        addingKettle("7", "3", "8").open(owner);

        assertTrue(output().contains("Нужен ли получатель с высоким рейтингом?"));
        assertTrue(output().contains("не ниже 4"));
        assertEquals(4, onlyItem().card.minimumRating());
    }

    @Test
    void reviewCanResetMinimumRating() {
        addingKettle("7", "4", "7", "1", "8").open(owner);

        assertEquals(0, onlyItem().card.minimumRating());
    }

    @Test
    void userWithoutVerifiedEmailCannotPublish() {
        accounts.updatePhystechEmail(owner.id(), "new@phystech.edu");

        addingKettle("8").open(owner);

        assertTrue(output().contains("Нет допуска. Проверьте подтверждение почты и ограничения аккаунта."));
        assertTrue(output().contains("Вещь не сохранена."));
        assertTrue(items().isEmpty());
    }
}
