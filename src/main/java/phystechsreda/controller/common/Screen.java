package phystechsreda.controller.common;

import java.util.Scanner;
import java.util.function.Function;

public class Screen {
    private final Scanner scanner;
    private final boolean clearable;
    private String notice;

    public Screen(Scanner scanner, boolean clearable) {
        if (scanner == null) throw new NullPointerException("Принят null в качестве сканера!");
        this.scanner = scanner;
        this.clearable = clearable;
    }

    public void notice(String text) {
        notice = text;
    }

    public void open(String title) {
        if (clearable) {
            System.out.print("\033[H\033[2J");
            System.out.flush();
        }
        System.out.println();
        System.out.println(title);
        System.out.println("-".repeat(62));
        if (notice != null) {
            System.out.println(notice);
            notice = null;
        }
        System.out.println();
    }

    public void line(String text) {
        System.out.println(text);
    }

    public void row(String name, String value) {
        System.out.println("  " + name + " ".repeat(Math.max(2, 25 - name.length())) + value);
    }

    public int menu(String backTitle, String... items) {
        for (int i = 0; i < items.length; i++) {
            System.out.println(String.format("%3d  %s", i + 1, items[i]));
        }
        System.out.println();
        System.out.println("  0  " + backTitle);
        return choose(items.length);
    }

    public int choose(int max) {
        while (true) {
            String line = read("> ");
            if (line == null) {
                return 0;
            }
            int number = toNumber(line.strip());
            if (number >= 1 && number <= max) {
                return number;
            }
            System.out.println("Такого пункта нет. Введите номер из списка.");
        }
    }

    public <T> T ask(String enterHint, Function<String, T> validator) {
        System.out.println();
        System.out.println(enterHint == null ? "0 — назад" : "Enter — " + enterHint + ", 0 — назад");
        while (true) {
            String line = read("> ");
            if (line == null) {
                return null;
            }
            try {
                return validator.apply(line.strip());
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    public String read(String prompt) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            return null;
        }
        String line = scanner.nextLine();
        String command = line.strip();
        if (command.equals("0") || command.equalsIgnoreCase("esc")) {
            return null;
        }
        return line;
    }

    public void pause() {
        System.out.println();
        System.out.print("Enter — продолжить ");
        if (scanner.hasNextLine()) {
            scanner.nextLine();
        }
    }

    private int toNumber(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
