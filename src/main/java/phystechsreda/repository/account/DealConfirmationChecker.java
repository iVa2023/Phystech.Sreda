package phystechsreda.repository.account;

import java.util.UUID;

public interface DealConfirmationChecker {
    boolean hasConfirmedDealBetween(UUID firstUserId, UUID secondUserId);

    default boolean hasConfirmedDeal(UUID dealId, UUID firstUserId, UUID secondUserId) {
        return false;
    }
}
