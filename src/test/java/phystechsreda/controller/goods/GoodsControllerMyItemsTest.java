package phystechsreda.controller.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.goods.Marketplace.Action;
import phystechsreda.model.goods.Marketplace.Offer;
import phystechsreda.model.goods.Marketplace.Period;
import phystechsreda.model.goods.Marketplace.Terms;
import phystechsreda.service.goods.GoodsCatalog;

class GoodsControllerMyItemsTest extends GoodsConsoleTest {

    private void approveRent(UUID item) {
        LocalDate today = LocalDate.now();
        UUID request = market.transact(state -> catalog(state, renter)
                .request(item, Action.RENT, new Period(today, today), null, null));
        act(owner, catalog -> catalog.decide(request, true));
    }

    @Test
    void userWithoutItemsSeesMessage() {
        controller("4").open(owner);

        assertTrue(output().contains("Барахолка / Мои вещи"));
        assertTrue(output().contains("У вас пока нет вещей."));
    }

    @Test
    void listShowsOwnItems() {
        addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("4").open(owner);

        assertTrue(output().contains("Чайник — продажа за 500 руб. — свободна"));
    }

    @Test
    void itemCanBeHidden() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("4", "1", "2").open(owner);

        assertTrue(output().contains("Вещь убрана из каталога."));
        assertTrue(output().contains("Чайник — продажа за 500 руб. — убрана из каталога"));
        assertEquals(ListingStatus.ARCHIVED, item(item).status);
    }

    @Test
    void hiddenItemCanBeReturned() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        act(owner, catalog -> catalog.hide(item, false));

        controller("4", "1", "2").open(owner);

        assertTrue(output().contains("Вернуть в каталог"));
        assertTrue(output().contains("Вещь снова в каталоге."));
        assertEquals(ListingStatus.PUBLISHED, item(item).status);
    }

    @Test
    void itemIsDeletedAfterConfirmation() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("4", "1", "3", "1").open(owner);

        assertTrue(output().contains("Удалить вещь? Вернуть её будет нельзя."));
        assertTrue(output().contains("Вещь удалена."));
        assertTrue(item(item).removed);
    }

    @Test
    void deletingCanBeCancelled() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("4", "1", "3", "0").open(owner);

        assertFalse(output().contains("Вещь удалена."));
        assertFalse(item(item).removed);
    }

    @Test
    void itemWithActiveDealCannotBeDeleted() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        approveRent(item);

        controller("4", "1", "3", "1").open(owner);

        assertTrue(output().contains("Сначала завершите или отмените сделку."));
        assertFalse(item(item).removed);
    }

    @Test
    void itemCanBeEdited() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);

        controller("4", "1", "1", "1", "Новый чайник", "8").open(owner);

        assertTrue(output().contains("Сохранить изменения"));
        assertTrue(output().contains("Готово: вещь «Новый чайник» сохранена."));
        assertEquals("Новый чайник", item(item).card.title());
        assertEquals(ListingStatus.PUBLISHED, item(item).status);
    }

    @Test
    void itemWithActiveDealKeepsItsTitle() {
        UUID item = addItem(owner, "Палатка", Offer.RENT, Terms.FREE);
        approveRent(item);

        controller("4", "1", "1", "1", "Шатёр", "8").open(owner);

        assertTrue(output().contains("При действующей сделке для повторной проверки можно изменить только описание и фото."));
        assertEquals("Палатка", item(item).card.title());
    }

    @Test
    void soldItemHasNoActions() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        UUID request = market.transact(state -> catalog(state, renter).request(item, Action.BUY, null, null, null));
        act(owner, catalog -> catalog.decide(request, true));
        act(owner, catalog -> catalog.handover(request));
        act(renter, catalog -> catalog.handover(request));

        controller("4", "1").open(owner);

        assertTrue(output().contains("продана"));
        assertFalse(output().contains("Убрать из каталога"));
    }

    @Test
    void hiddenByModeratorShowsReason() {
        UUID item = addItem(owner, "Чайник", Offer.SALE, Terms.FREE);
        market.transact(state -> {
            new GoodsCatalog(state, moderator.id(), true, true, true, Clock.systemDefaultZone())
                    .moderate(item, true, "Запрещённая вещь");
            return null;
        });

        controller("4", "1").open(owner);

        assertTrue(output().contains("скрыта модератором"));
        assertTrue(output().contains("Причина скрытия"));
        assertTrue(output().contains("Запрещённая вещь"));
    }
}
