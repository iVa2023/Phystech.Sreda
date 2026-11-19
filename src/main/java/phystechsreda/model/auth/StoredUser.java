package phystechsreda.model.auth;

public class StoredUser {
    private final User user;
    private final String passwordHash;

    public StoredUser(User user, String passwordHash) {
        if (user == null) {
            throw new IllegalArgumentException("user is null");
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("passwordHash is empty");
        }
        this.user = user;
        this.passwordHash = passwordHash;
    }

    public User user() {
        return user;
    }

    public String passwordHash() {
        return passwordHash;
    }
}
