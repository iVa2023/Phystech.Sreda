package phystechsreda.model.auth;

public class RegistrationData {
    private final String email;
    private final String password;
    private final String firstName;
    private final String lastName;
    private final String phone;
    private final School school;
    private final int course;

    public RegistrationData(String email, String password, String firstName, String lastName,
                            String phone, School school, int course) {
        this.email = email;
        this.password = password;
        this.firstName = firstName;
        this.lastName = lastName;
        this.phone = phone;
        this.school = school;
        this.course = course;
    }

    public String email() {
        return email;
    }

    public String password() {
        return password;
    }

    public String firstName() {
        return firstName;
    }

    public String lastName() {
        return lastName;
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
}
