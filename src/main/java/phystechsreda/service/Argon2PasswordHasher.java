package phystechsreda.service;

import de.mkammerer.argon2.Argon2;
import de.mkammerer.argon2.Argon2Factory;

public class Argon2PasswordHasher implements PasswordHasher {

    private final Argon2 argon2 =
            Argon2Factory.create(Argon2Factory.Argon2Types.ARGON2id);

    @Override
    public String hash(String password) {
        if (password == null) {
            throw new IllegalArgumentException("Password cannot be null");
        }
        // 3 iterations, 65536 KB memory, 1 thread
        return argon2.hash(3, 65536, 1, password.toCharArray());
    }

    @Override
    public boolean matches(String password, String encodedHash) {
        if (password == null || encodedHash == null || encodedHash.isEmpty()) {
            throw new IllegalArgumentException("Password and hash cannot be null or empty");
        }
        if (!encodedHash.startsWith("$argon2id$")) {
            throw new IllegalArgumentException("Invalid or unsupported Argon2id hash format");
        }
        try {
            return argon2.verify(encodedHash, password.toCharArray());
        } catch (Exception e) {
            throw new IllegalArgumentException("Corrupted hash", e);
        }
    }
}