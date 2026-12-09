package phystechsreda.service.auth;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import phystechsreda.exception.AuthException;
import phystechsreda.model.auth.RegistrationData;
import phystechsreda.model.auth.School;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.repository.auth.UserRepository;

public class DefaultAuthService implements AuthService {

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final EmailVerifier emailVerifier;

    public DefaultAuthService(
            UserRepository userRepository, PasswordHasher passwordHasher, EmailVerifier emailVerifier) {
        if (userRepository == null || passwordHasher == null || emailVerifier == null) {
            throw new IllegalArgumentException("Dependencies cannot be null");
        }
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.emailVerifier = emailVerifier;
    }

    @Override
    public String validateEmail(String email) throws AuthException {
        if (email == null) {
            throw new AuthException(AuthException.Code.INVALID_EMAIL);
        }
        String normalized = normalizeEmail(email);
        if (!normalized.matches("[a-z0-9._%+-]+@phystech\\.edu")) {
            throw new AuthException(AuthException.Code.INVALID_EMAIL);
        }
        if (userRepository.findByEmail(normalized).isPresent()) {
            throw new AuthException(AuthException.Code.EMAIL_TAKEN);
        }
        return normalized;
    }

    @Override
    public String validatePassword(String password) throws AuthException {
        if (password == null || password.length() < 8 || password.length() > 128) {
            throw new AuthException(AuthException.Code.INVALID_PASSWORD);
        }
        return password;
    }

    @Override
    public String validateName(String name) throws AuthException {
        if (name == null) {
            throw new AuthException(AuthException.Code.INVALID_NAME);
        }
        String normalized = name.strip();
        if (!normalized.matches("[A-Za-zА-Яа-яЁё-]{1,50}")) {
            throw new AuthException(AuthException.Code.INVALID_NAME);
        }
        return normalized;
    }

    @Override
    public String validatePhone(String phone) throws AuthException {
        if (phone == null) {
            throw new AuthException(AuthException.Code.INVALID_PHONE);
        }
        String normalized = phone.replaceAll("[\\s()-]", "");
        if (normalized.matches("8\\d{10}")) {
            normalized = "+7" + normalized.substring(1);
        } else if (normalized.matches("7\\d{10}")) {
            normalized = "+" + normalized;
        }
        if (!normalized.matches("\\+7\\d{10}")) {
            throw new AuthException(AuthException.Code.INVALID_PHONE);
        }
        if (userRepository.findByPhone(normalized).isPresent()) {
            throw new AuthException(AuthException.Code.PHONE_TAKEN);
        }
        return normalized;
    }

    @Override
    public School validateSchool(School school) throws AuthException {
        if (school == null) {
            throw new AuthException(AuthException.Code.INVALID_SCHOOL);
        }
        return school;
    }

    @Override
    public int validateCourse(int course) throws AuthException {
        if (course < 1 || course > 6) {
            throw new AuthException(AuthException.Code.INVALID_COURSE);
        }
        return course;
    }

    @Override
    public User register(RegistrationData data) throws AuthException {
        if (data == null) {
            throw new IllegalArgumentException("Registration data cannot be null");
        }

        String email = validateEmail(data.email());
        String password = validatePassword(data.password());
        String firstName = validateName(data.firstName());
        String lastName = validateName(data.lastName());
        String phone = validatePhone(data.phone());
        School school = validateSchool(data.school());
        int course = validateCourse(data.course());

        boolean emailVerified = emailVerifier.confirm(email);
        User user = new User(UUID.randomUUID(), email, firstName, lastName,
                phone, school, course, emailVerified);
        String passwordHash = passwordHasher.hash(password);
        userRepository.insert(new StoredUser(user, passwordHash));
        return user;
    }

    @Override
    public User login(String email, String password) throws AuthException {
        if (email == null || password == null) {
            throw new AuthException(AuthException.Code.INVALID_CREDENTIALS);
        }

        Optional<StoredUser> existingUser = userRepository.findByEmail(normalizeEmail(email));
        if (existingUser.isEmpty()) {
            throw new AuthException(AuthException.Code.INVALID_CREDENTIALS);
        }

        StoredUser storedUser = existingUser.get();
        boolean passwordMatches;
        try {
            passwordMatches = passwordHasher.matches(password, storedUser.passwordHash());
        } catch (IllegalArgumentException e) {
            passwordMatches = false;
        }
        if (!passwordMatches) {
            throw new AuthException(AuthException.Code.INVALID_CREDENTIALS);
        }
        if (storedUser.user().blocked()) {
            throw new AuthException(AuthException.Code.ACCOUNT_BLOCKED, storedUser.user().blockReason());
        }

        return storedUser.user();
    }

    private String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
