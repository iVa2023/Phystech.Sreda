package phystechsreda.support;

import java.util.UUID;
import phystechsreda.model.auth.School;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;

public final class TestUsers {
    private TestUsers() {
    }

    public static UUID id(int number) {
        return UUID.fromString(String.format("00000000-0000-0000-0000-%012d", number));
    }

    public static User user(int number) {
        return new User(id(number), String.format("user%02d@phystech.edu", number), "Пользователь Номер" + number,
                String.format("+7900000%04d", number), School.FPMI, 2, true, false, null);
    }

    public static User moderator(int number) {
        return new User(id(number), String.format("moderator%02d@phystech.edu", number), "Модератор Номер" + number,
                String.format("+7900000%04d", number), School.FPMI, 4, true, true, null);
    }

    public static StoredUser stored(User user) {
        return new StoredUser(user, "hash");
    }
}
