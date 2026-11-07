package phystechsreda.repository;

import java.util.UUID;

public interface DealConfirmationChecker {
    boolean hasConfirmedDealBetween(UUID firstUserId, UUID secondUserId);
}