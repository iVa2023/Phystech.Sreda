package phystechsreda.service;

import phystechsreda.exception.AuthException;

import phystechsreda.model.User;
import phystechsreda.repository.UserRepository;

public class DefaultAuthService implements AuthService {
    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;

    public DefaultAuthService(UserRepository userRepository, PasswordHasher passwordHasher) {
        throw new UnsupportedOperationException();
    }

    @Override
    public User register(String login, String password) throws AuthException {
        throw new UnsupportedOperationException();
    }

    @Override
    public User login(String login, String password) throws AuthException {
        throw new UnsupportedOperationException();
    }
}
