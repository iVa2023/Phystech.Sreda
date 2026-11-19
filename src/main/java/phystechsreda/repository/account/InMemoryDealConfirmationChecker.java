package phystechsreda.repository.account;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class InMemoryDealConfirmationChecker implements DealConfirmationChecker {
    private final Map<UUID, Set<UUID>> confirmedCounterparts = new HashMap<>();

    public synchronized void recordConfirmedDeal(
            UUID firstUserId, UUID secondUserId) {
        if (firstUserId == null || secondUserId == null) {
            throw new IllegalArgumentException("User IDs cannot be null");
        }
        confirmedCounterparts
                .computeIfAbsent(firstUserId, k -> new HashSet<>())
                .add(secondUserId);
        confirmedCounterparts
                .computeIfAbsent(secondUserId, k -> new HashSet<>())
                .add(firstUserId);
    }

    @Override
    public synchronized boolean hasConfirmedDealBetween(
            UUID firstUserId, UUID secondUserId) {
        if (firstUserId == null || secondUserId == null) {
            return false;
        }
        return confirmedCounterparts
                .getOrDefault(firstUserId, Set.of())
                .contains(secondUserId);
    }
}