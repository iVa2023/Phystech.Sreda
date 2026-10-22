package phystechsreda.controller;

import phystechsreda.service.AuthService;

public class DefaultConsoleController implements ConsoleController {
    private final AuthService authService;

    public DefaultConsoleController(AuthService authService) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void run() {
        throw new UnsupportedOperationException();
    }
}
