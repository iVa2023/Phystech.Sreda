package phystechsreda.service.auth;

public class StubEmailVerifier implements EmailVerifier {
    @Override
    public boolean confirm(String email) {
        if (email == null) {
            throw new IllegalArgumentException("email is null");
        }
        return true;
    }
}
