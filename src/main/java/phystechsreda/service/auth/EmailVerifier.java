package phystechsreda.service.auth;

public interface EmailVerifier {
    boolean confirm(String email);
}
