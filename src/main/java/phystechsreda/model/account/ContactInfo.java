package phystechsreda.model.account;

public record ContactInfo(String telegramHandle, String phoneNumber) {
    public ContactInfo {
        telegramHandle = (telegramHandle == null) ? "" : telegramHandle.strip();
        phoneNumber = (phoneNumber == null) ? "" : phoneNumber.strip();
    }

    public boolean isCompleteForDeals() {
        return !telegramHandle.isEmpty() || !phoneNumber.isEmpty();
    }
}