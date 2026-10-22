package phystechsreda.service;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import phystechsreda.exception.AuthException;
import phystechsreda.model.StoredUser;
import phystechsreda.model.User;
import phystechsreda.repository.UserRepository;

public class DefaultAuthService implements AuthService {

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;

    public DefaultAuthService(
            UserRepository userRepository, PasswordHasher passwordHasher) {
        if (userRepository == null || passwordHasher == null) {
            throw new IllegalArgumentException("Dependencies cannot be null");
        }
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
    }

    @Override
    public User register(String login, String password) throws AuthException {
        String normalizedLogin = validateAndNormalize(login, password);

        Optional<StoredUser> existingUser =
                userRepository.findByLogin(normalizedLogin);
        if (existingUser.isPresent()) {
            throw new AuthException(AuthException.Code.LOGIN_TAKEN);
        }

        UUID id = UUID.randomUUID();
        User user = new User(id, normalizedLogin);
        String passwordHash = passwordHasher.hash(password);
        StoredUser storedUser = new StoredUser(user, passwordHash);

        userRepository.insert(storedUser);
        return user;
    }

    @Override
    public User login(String login, String password) throws AuthException {
        String normalizedLogin = validateAndNormalize(login, password);

        Optional<StoredUser> existingUser =
                userRepository.findByLogin(normalizedLogin);
        if (existingUser.isEmpty()) {
            throw new AuthException(AuthException.Code.INVALID_CREDENTIALS);
        }

        StoredUser storedUser = existingUser.get();
        boolean isPasswordCorrect =
                passwordHasher.matches(password, storedUser.passwordHash());
        if (!isPasswordCorrect) {
            throw new AuthException(AuthException.Code.INVALID_CREDENTIALS);
        }

        return storedUser.user();
    }

    private String validateAndNormalize(String login, String password) {
        if (login == null || password == null) {
            throw new AuthException(AuthException.Code.INVALID_INPUT);
        }

        String normalizedLogin = login.strip().toLowerCase(Locale.ROOT);
        if (!normalizedLogin.matches("[a-z0-9._-]{3,32}")) {
            throw new AuthException(AuthException.Code.INVALID_INPUT);
        }

        if (password.length() < 8 || password.length() > 128) {
            throw new AuthException(AuthException.Code.INVALID_INPUT);
        }

        return normalizedLogin;
    }
}