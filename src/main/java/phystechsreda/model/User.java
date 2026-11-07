package phystechsreda.model;

import java.util.UUID;

public class User {
    private final UUID id;
    private final String login;

    public User(UUID id, String login) {
        if (id == null) {
            throw new IllegalArgumentException("id is null");
        }
        if (login == null || !login.matches("[a-z0-9._-]{3,32}")) {
            throw new IllegalArgumentException("invalid login");
        }
        this.id = id;
        this.login = login;
    }

    public UUID id() {
        return id;
    }

    public String login() {
        return login;
    }
}
