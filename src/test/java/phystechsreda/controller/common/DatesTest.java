package phystechsreda.controller.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class DatesTest {

    @Test
    void toDateReadsFullDate() {
        assertEquals(LocalDate.of(2026, 11, 25), Dates.toDate("25.11.2026"));
    }

    @Test
    void toDateAddsCurrentYear() {
        int year = LocalDate.now().getYear();

        assertEquals(LocalDate.of(year, 3, 5), Dates.toDate("5.3"));
    }

    @Test
    void toDateRejectsText() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> Dates.toDate("завтра"));

        assertEquals("Не получилось прочитать дату. Пример: 25.11", error.getMessage());
    }

    @Test
    void toDateTimeReadsFullDateAndTime() {
        assertEquals(LocalDateTime.of(2026, 11, 25, 19, 0), Dates.toDateTime("25.11.2026 19:00"));
    }

    @Test
    void toDateTimeAddsCurrentYear() {
        int year = LocalDate.now().getYear();

        assertEquals(LocalDateTime.of(year, 11, 25, 9, 5), Dates.toDateTime("25.11 9:05"));
    }

    @Test
    void toDateTimeRequiresTime() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> Dates.toDateTime("25.11"));

        assertEquals("Нужны дата и время. Пример: 25.11 19:00", error.getMessage());
    }

    @Test
    void toDateTimeRejectsWrongTime() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> Dates.toDateTime("25.11 25:99"));

        assertEquals("Не получилось прочитать дату и время. Пример: 25.11 19:00", error.getMessage());
    }

    @Test
    void showFormatsDate() {
        assertEquals("05.03.2026", Dates.show(LocalDate.of(2026, 3, 5)));
    }

    @Test
    void showFormatsDateTime() {
        assertEquals("05.03.2026 09:07", Dates.show(LocalDateTime.of(2026, 3, 5, 9, 7)));
    }

    @Test
    void showClockFormatsTime() {
        assertEquals("09:07", Dates.showClock(LocalDateTime.of(2026, 3, 5, 9, 7)));
    }
}
