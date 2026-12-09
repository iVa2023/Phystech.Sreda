package phystechsreda.controller.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Scanner;
import org.junit.jupiter.api.Test;
import phystechsreda.support.ConsoleTest;
import phystechsreda.support.TestUsers;

class StubHomeControllerTest extends ConsoleTest {

    @Test
    void constructorRejectsNullScanner() {
        assertThrows(NullPointerException.class, () -> new StubHomeController(null));
    }

    @Test
    void openShowsUserName() {
        new StubHomeController(new Scanner("esc\n")).open(TestUsers.user(1));

        assertTrue(output().contains("Аккаунт: Пользователь Номер1"));
        assertTrue(output().contains("Личный кабинет в разработке."));
    }

    @Test
    void openIgnoresOtherInputUntilEsc() {
        new StubHomeController(new Scanner("привет\n ESC \n")).open(TestUsers.user(1));

        assertTrue(output().contains("Введите esc, чтобы выйти из аккаунта: "));
        assertTrue(output().contains("Вы вышли из аккаунта."));
    }

    @Test
    void openReturnsAtEndOfInput() {
        new StubHomeController(new Scanner("")).open(TestUsers.user(1));

        assertFalse(output().contains("Вы вышли из аккаунта."));
    }

    @Test
    void prepareDoesNotPrintAnything() {
        new StubHomeController(new Scanner("")).prepare(TestUsers.user(1));

        assertEquals("", output());
    }
}
