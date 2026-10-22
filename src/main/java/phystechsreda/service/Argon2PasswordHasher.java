package phystechsreda.service;

public class Argon2PasswordHasher implements PasswordHasher {
    @Override
    public String hash(String password) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean matches(String password, String encodedHash) {
        throw new UnsupportedOperationException();
    }
}
