package phystechsreda.support;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import phystechsreda.controller.common.Screen;

public abstract class ConsoleTest {
    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private PrintStream original;

    @BeforeEach
    void captureOutput() {
        original = System.out;
        System.setOut(new PrintStream(output, true, StandardCharsets.UTF_8));
    }

    @AfterEach
    void restoreOutput() {
        System.setOut(original);
    }

    protected Screen screen(String... lines) {
        return new Screen(new Scanner(String.join("\n", lines) + "\n"), false);
    }

    protected String output() {
        return output.toString(StandardCharsets.UTF_8);
    }
}
