package phystechsreda;

import phystechsreda.controller.ConsoleController;
import phystechsreda.controller.DefaultConsoleController;
import phystechsreda.repository.InMemoryUserRepository;
import phystechsreda.repository.UserRepository;
import phystechsreda.service.Argon2PasswordHasher;
import phystechsreda.service.AuthService;
import phystechsreda.service.DefaultAuthService;
import phystechsreda.service.PasswordHasher;

public class Main {
     void main() {
        UserRepository repository = new InMemoryUserRepository();
        PasswordHasher passwordHasher = new Argon2PasswordHasher();

        AuthService authService = new DefaultAuthService(repository, passwordHasher);

        ConsoleController controller = new DefaultConsoleController(authService);

        controller.run();
    }
}
