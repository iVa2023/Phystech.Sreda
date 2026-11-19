package phystechsreda.model.auth;

import java.util.UUID;

public class User {
    private final UUID id;
    private final String email;
    private final String firstName;
    private final String lastName;
    private final String phone;
    private final School school;
    private final int course;
    private final boolean emailVerified;

    public User(UUID id, String email, String firstName, String lastName,
                String phone, School school, int course, boolean emailVerified) {
        this(id, email, new String[]{requiredName(firstName), requiredName(lastName)},
                phone, school, course, emailVerified);
    }

    public User(UUID id, String email, String name,
                String phone, School school, int course, boolean emailVerified) {
        this(id, email, requiredName(name).strip().split("\\s+", 2),
                phone, school, course, emailVerified);
    }

    private User(UUID id, String email, String[] names,
                 String phone, School school, int course, boolean emailVerified) {
        if (id == null) {
            throw new IllegalArgumentException("id is null");
        }
        if (email == null || !email.matches("[a-z0-9._%+-]+@phystech\\.edu")) {
            throw new IllegalArgumentException("invalid email");
        }
        if (phone == null || !phone.matches("\\+7\\d{10}")) {
            throw new IllegalArgumentException("invalid phone");
        }
        if (school == null) {
            throw new IllegalArgumentException("school is null");
        }
        if (course < 1 || course > 6) {
            throw new IllegalArgumentException("invalid course");
        }
        this.id = id;
        this.email = email;
        this.firstName = names[0];
        this.lastName = names.length == 2 ? names[1] : "";
        this.phone = phone;
        this.school = school;
        this.course = course;
        this.emailVerified = emailVerified;
    }

    public UUID id() {
        return id;
    }

    public String email() {
        return email;
    }

    public String firstName() {
        return firstName;
    }

    public String lastName() {
        return lastName;
    }

    public String name() {
        return lastName.isEmpty() ? firstName : firstName + " " + lastName;
    }

    public String phone() {
        return phone;
    }

    public School school() {
        return school;
    }

    public int course() {
        return course;
    }

    public boolean emailVerified() {
        return emailVerified;
    }

    private static String requiredName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("invalid name");
        }
        return name;
    }
}
