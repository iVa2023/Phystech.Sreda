package phystechsreda.controller.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Scanner;
import org.junit.jupiter.api.Test;
import phystechsreda.support.ConsoleTest;

class ScreenTest extends ConsoleTest {

    @Test
    void constructorRejectsNullScanner() {
        assertThrows(NullPointerException.class, () -> new Screen(null, false));
    }

    @Test
    void openPrintsTitleAndSeparator() {
        screen().open("Заголовок");

        assertTrue(output().contains("Заголовок"));
        assertTrue(output().contains("-".repeat(62)));
    }

    @Test
    void openClearsConsoleWhenClearable() {
        new Screen(new Scanner(""), true).open("Заголовок");

        assertTrue(output().contains("\033[H\033[2J"));
    }

    @Test
    void openDoesNotClearConsoleByDefault() {
        screen().open("Заголовок");

        assertFalse(output().contains("\033[H\033[2J"));
    }

    @Test
    void noticeIsShownOnlyOnce() {
        Screen screen = screen();
        screen.notice("Сохранено");

        screen.open("Первый");
        screen.open("Второй");

        assertEquals(output().indexOf("Сохранено"), output().lastIndexOf("Сохранено"));
    }

    @Test
    void linePrintsText() {
        screen().line("Привет");

        assertTrue(output().contains("Привет"));
    }

    @Test
    void rowAlignsValue() {
        screen().row("Имя", "Иван");

        assertTrue(output().contains("  Имя" + " ".repeat(22) + "Иван"));
    }

    @Test
    void rowKeepsTwoSpacesAfterLongName() {
        screen().row("Очень длинное название поля", "да");

        assertTrue(output().contains("  Очень длинное название поля  да"));
    }

    @Test
    void menuPrintsItemsAndReturnsChoice() {
        int choice = screen("2").menu("Назад", "Первый", "Второй");

        assertEquals(2, choice);
        assertTrue(output().contains("  1  Первый"));
        assertTrue(output().contains("  2  Второй"));
        assertTrue(output().contains("  0  Назад"));
    }

    @Test
    void menuAsksAgainAfterWrongNumber() {
        int choice = screen("5", "abc", "1").menu("Назад", "Первый", "Второй");

        assertEquals(1, choice);
        assertTrue(output().contains("Такого пункта нет. Введите номер из списка."));
    }

    @Test
    void menuReturnsZeroOnBack() {
        assertEquals(0, screen("0").menu("Назад", "Первый"));
    }

    @Test
    void chooseReturnsZeroAtEndOfInput() {
        assertEquals(0, new Screen(new Scanner(""), false).choose(3));
    }

    @Test
    void askReturnsValidatedValue() {
        Integer value = screen(" 42 ").ask("пропустить", Integer::valueOf);

        assertEquals(42, value);
        assertTrue(output().contains("Enter — пропустить, 0 — назад"));
    }

    @Test
    void askWithoutHintShowsOnlyBack() {
        screen("текст").ask(null, line -> line);

        assertTrue(output().contains("0 — назад"));
        assertFalse(output().contains("Enter —"));
    }

    @Test
    void askRepeatsAfterInvalidValue() {
        String value = screen("", "Иван").ask(null, this::notEmpty);

        assertEquals("Иван", value);
        assertTrue(output().contains("Пустая строка"));
    }

    @Test
    void askReturnsNullOnBack() {
        assertNull(screen("0").ask(null, line -> line));
    }

    @Test
    void readReturnsLineWithoutChanges() {
        assertEquals("  текст ", screen("  текст ").read("> "));
    }

    @Test
    void readReturnsNullOnZero() {
        assertNull(screen(" 0 ").read("> "));
    }

    @Test
    void readReturnsNullOnEsc() {
        assertNull(screen("ESC").read("> "));
    }

    @Test
    void readReturnsNullAtEndOfInput() {
        assertNull(new Screen(new Scanner(""), false).read("> "));
    }

    @Test
    void readPrintsPrompt() {
        screen("да").read("Ваш ответ: ");

        assertTrue(output().contains("Ваш ответ: "));
    }

    @Test
    void pauseWaitsForEnter() {
        Screen screen = screen("", "дальше");

        screen.pause();

        assertTrue(output().contains("Enter — продолжить "));
        assertEquals("дальше", screen.read("> "));
    }

    @Test
    void pauseWorksAtEndOfInput() {
        new Screen(new Scanner(""), false).pause();

        assertTrue(output().contains("Enter — продолжить "));
    }

    private String notEmpty(String line) {
        if (line.isEmpty()) {
            throw new IllegalArgumentException("Пустая строка");
        }
        return line;
    }
}
