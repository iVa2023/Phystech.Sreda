package phystechsreda.controller.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public class Dates {
    private static final DateTimeFormatter DATE_INPUT = DateTimeFormatter.ofPattern("d.M.yyyy");
    private static final DateTimeFormatter TIME_INPUT = DateTimeFormatter.ofPattern("d.M.yyyy H:mm");
    private static final DateTimeFormatter DATE_OUTPUT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME_OUTPUT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final DateTimeFormatter CLOCK_OUTPUT = DateTimeFormatter.ofPattern("HH:mm");

    public static LocalDate toDate(String text) {
        try {
            return LocalDate.parse(withYear(text), DATE_INPUT);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Не получилось прочитать дату. Пример: 25.11");
        }
    }

    public static LocalDateTime toDateTime(String text) {
        if (!text.contains(" ")) {
            throw new IllegalArgumentException("Нужны дата и время. Пример: 25.11 19:00");
        }
        String date = text.substring(0, text.indexOf(' '));
        String time = text.substring(text.indexOf(' ') + 1);
        try {
            return LocalDateTime.parse(withYear(date) + " " + time, TIME_INPUT);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Не получилось прочитать дату и время. Пример: 25.11 19:00");
        }
    }

    public static String show(LocalDate date) {
        return date.format(DATE_OUTPUT);
    }

    public static String show(LocalDateTime dateTime) {
        return dateTime.format(TIME_OUTPUT);
    }

    public static String showClock(LocalDateTime dateTime) {
        return dateTime.format(CLOCK_OUTPUT);
    }

    private static String withYear(String date) {
        if (date.length() <= 5) {
            return date + "." + LocalDate.now().getYear();
        }
        return date;
    }
}
