package phystechsreda.model.account;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AccountEnumsTest {

    @Test
    void accountStatusHasRussianNames() {
        assertEquals("Активен", AccountStatus.NORMAL.displayName());
        assertEquals("Ограничен", AccountStatus.RESTRICTED.displayName());
        assertEquals("Заблокирован", AccountStatus.BLOCKED.displayName());
    }

    @Test
    void restrictionTypeHasRussianNames() {
        assertEquals("Запрет на публикацию", RestrictionType.CANNOT_PUBLISH.displayName());
        assertEquals("Запрет на публикацию отзывов", RestrictionType.CANNOT_LEAVE_REVIEWS.displayName());
    }

    @Test
    void reviewRoleHasRussianNames() {
        assertEquals("Заказчик", ReviewRole.CUSTOMER.displayName());
        assertEquals("Арендодатель / Арендатор", ReviewRole.ITEM_OWNER_RENTER.displayName());
    }

    @Test
    void userRoleHasRussianNames() {
        assertEquals("Студент / Обычный пользователь", UserRole.STUDENT.displayName());
        assertEquals("Модератор платформы", UserRole.MODERATOR.displayName());
    }
}
