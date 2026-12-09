package phystechsreda.service.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import phystechsreda.exception.AuthException;
import phystechsreda.model.auth.RegistrationData;
import phystechsreda.model.auth.School;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.repository.auth.InMemoryUserRepository;
import phystechsreda.support.TestUsers;

class DefaultAuthServiceTest {
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final DefaultAuthService auth = new DefaultAuthService(users, new PlainHasher(), new StubEmailVerifier());

    @Test
    void constructorRejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultAuthService(null, new PlainHasher(), new StubEmailVerifier()));
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultAuthService(users, null, new StubEmailVerifier()));
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultAuthService(users, new PlainHasher(), null));
    }

    @Test
    void validateEmailNormalizesEmail() {
        assertEquals("ivan@phystech.edu", auth.validateEmail("  Ivan@Phystech.EDU "));
    }

    @Test
    void validateEmailRejectsOtherDomain() {
        assertEquals(AuthException.Code.INVALID_EMAIL, codeOf(() -> auth.validateEmail("ivan@mail.ru")));
    }

    @Test
    void validateEmailRejectsNull() {
        assertEquals(AuthException.Code.INVALID_EMAIL, codeOf(() -> auth.validateEmail(null)));
    }

    @Test
    void validateEmailRejectsTakenEmail() {
        users.insert(TestUsers.stored(TestUsers.user(1)));

        assertEquals(AuthException.Code.EMAIL_TAKEN, codeOf(() -> auth.validateEmail("user01@phystech.edu")));
    }

    @Test
    void validatePasswordAcceptsEightCharacters() {
        assertEquals("12345678", auth.validatePassword("12345678"));
    }

    @Test
    void validatePasswordRejectsShortPassword() {
        assertEquals(AuthException.Code.INVALID_PASSWORD, codeOf(() -> auth.validatePassword("1234567")));
    }

    @Test
    void validatePasswordRejectsLongPassword() {
        String password = "a".repeat(129);

        assertEquals(AuthException.Code.INVALID_PASSWORD, codeOf(() -> auth.validatePassword(password)));
    }

    @Test
    void validatePasswordRejectsNull() {
        assertEquals(AuthException.Code.INVALID_PASSWORD, codeOf(() -> auth.validatePassword(null)));
    }

    @Test
    void validateNameStripsSpaces() {
        assertEquals("Анна-Мария", auth.validateName("  Анна-Мария "));
    }

    @Test
    void validateNameRejectsDigits() {
        assertEquals(AuthException.Code.INVALID_NAME, codeOf(() -> auth.validateName("Иван1")));
    }

    @Test
    void validateNameRejectsNull() {
        assertEquals(AuthException.Code.INVALID_NAME, codeOf(() -> auth.validateName(null)));
    }

    @Test
    void validatePhoneConvertsEightToPlusSeven() {
        assertEquals("+79001234567", auth.validatePhone("8 (900) 123-45-67"));
    }

    @Test
    void validatePhoneAddsPlus() {
        assertEquals("+79001234567", auth.validatePhone("79001234567"));
    }

    @Test
    void validatePhoneKeepsCorrectPhone() {
        assertEquals("+79001234567", auth.validatePhone("+79001234567"));
    }

    @Test
    void validatePhoneRejectsShortPhone() {
        assertEquals(AuthException.Code.INVALID_PHONE, codeOf(() -> auth.validatePhone("123")));
    }

    @Test
    void validatePhoneRejectsNull() {
        assertEquals(AuthException.Code.INVALID_PHONE, codeOf(() -> auth.validatePhone(null)));
    }

    @Test
    void validatePhoneRejectsTakenPhone() {
        users.insert(TestUsers.stored(TestUsers.user(1)));

        assertEquals(AuthException.Code.PHONE_TAKEN, codeOf(() -> auth.validatePhone("+79000000001")));
    }

    @Test
    void validateSchoolAcceptsSchool() {
        assertEquals(School.FPMI, auth.validateSchool(School.FPMI));
    }

    @Test
    void validateSchoolRejectsNull() {
        assertEquals(AuthException.Code.INVALID_SCHOOL, codeOf(() -> auth.validateSchool(null)));
    }

    @Test
    void validateCourseAcceptsSix() {
        assertEquals(6, auth.validateCourse(6));
    }

    @Test
    void validateCourseRejectsZero() {
        assertEquals(AuthException.Code.INVALID_COURSE, codeOf(() -> auth.validateCourse(0)));
    }

    @Test
    void validateCourseRejectsSeven() {
        assertEquals(AuthException.Code.INVALID_COURSE, codeOf(() -> auth.validateCourse(7)));
    }

    @Test
    void registerCreatesUser() {
        User user = auth.register(data("Ivan@phystech.edu"));

        assertEquals("ivan@phystech.edu", user.email());
        assertEquals("Иван Петров", user.name());
        assertEquals("+79001234567", user.phone());
        assertEquals(School.FPMI, user.school());
        assertEquals(2, user.course());
        assertTrue(user.emailVerified());
    }

    @Test
    void registerStoresPasswordHash() {
        auth.register(data("ivan@phystech.edu"));

        StoredUser stored = users.findByEmail("ivan@phystech.edu").orElseThrow();
        assertEquals("hashed:password1", stored.passwordHash());
    }

    @Test
    void registerRejectsNullData() {
        assertThrows(IllegalArgumentException.class, () -> auth.register(null));
    }

    @Test
    void registerRejectsTakenEmail() {
        auth.register(data("ivan@phystech.edu"));

        assertEquals(AuthException.Code.EMAIL_TAKEN, codeOf(() -> auth.register(data("ivan@phystech.edu"))));
    }

    @Test
    void loginReturnsUser() {
        users.insert(new StoredUser(TestUsers.user(1), "hashed:password1"));

        User user = auth.login("user01@phystech.edu", "password1");

        assertEquals(TestUsers.id(1), user.id());
    }

    @Test
    void loginNormalizesEmail() {
        users.insert(new StoredUser(TestUsers.user(1), "hashed:password1"));

        User user = auth.login("  USER01@phystech.edu ", "password1");

        assertEquals(TestUsers.id(1), user.id());
    }

    @Test
    void loginRejectsUnknownEmail() {
        assertEquals(AuthException.Code.INVALID_CREDENTIALS,
                codeOf(() -> auth.login("nobody@phystech.edu", "password1")));
    }

    @Test
    void loginRejectsWrongPassword() {
        users.insert(new StoredUser(TestUsers.user(1), "hashed:password1"));

        assertEquals(AuthException.Code.INVALID_CREDENTIALS,
                codeOf(() -> auth.login("user01@phystech.edu", "password2")));
    }

    @Test
    void loginRejectsNullValues() {
        assertEquals(AuthException.Code.INVALID_CREDENTIALS, codeOf(() -> auth.login(null, "password1")));
        assertEquals(AuthException.Code.INVALID_CREDENTIALS, codeOf(() -> auth.login("user01@phystech.edu", null)));
    }

    @Test
    void loginRejectsBlockedUser() {
        users.insert(new StoredUser(TestUsers.user(1).withBlockReason("Спам"), "hashed:password1"));

        AuthException error = assertThrows(AuthException.class,
                () -> auth.login("user01@phystech.edu", "password1"));

        assertEquals(AuthException.Code.ACCOUNT_BLOCKED, error.code());
        assertEquals("Аккаунт заблокирован модератором. Причина: Спам", error.getMessage());
    }

    @Test
    void loginTreatsBrokenHashAsWrongPassword() {
        users.insert(new StoredUser(TestUsers.user(1), "broken"));
        DefaultAuthService strict = new DefaultAuthService(users, new StrictHasher(), new StubEmailVerifier());

        assertEquals(AuthException.Code.INVALID_CREDENTIALS,
                codeOf(() -> strict.login("user01@phystech.edu", "password1")));
    }

    private RegistrationData data(String email) {
        return new RegistrationData(email, "password1", "Иван", "Петров", "+79001234567", School.FPMI, 2);
    }

    private AuthException.Code codeOf(Executable action) {
        return assertThrows(AuthException.class, action).code();
    }

    private static class StrictHasher implements PasswordHasher {
        @Override
        public String hash(String password) {
            return "hashed:" + password;
        }

        @Override
        public boolean matches(String password, String encodedHash) {
            throw new IllegalArgumentException("Corrupted hash");
        }
    }

    private static class PlainHasher implements PasswordHasher {
        @Override
        public String hash(String password) {
            return "hashed:" + password;
        }

        @Override
        public boolean matches(String password, String encodedHash) {
            return encodedHash.equals("hashed:" + password);
        }
    }
}
