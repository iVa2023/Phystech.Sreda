package phystechsreda.model.account;

import java.util.Set;

public record ModerationStanding(
        AccountStatus status,
        String reason,
        Set<RestrictionType> activeRestrictions) {

    public ModerationStanding {
        if (status == null) {
            throw new IllegalArgumentException("status cannot be null");
        }
        reason = (reason == null) ? "" : reason.strip();
        activeRestrictions =
                (activeRestrictions == null) ? Set.of() : Set.copyOf(activeRestrictions);
    }

    public static ModerationStanding normal() {
        return new ModerationStanding(AccountStatus.NORMAL, "", Set.of());
    }

    public boolean canPublish() {
        return status != AccountStatus.BLOCKED
                && !activeRestrictions.contains(RestrictionType.CANNOT_PUBLISH);
    }

    public boolean canApply() {
        return status != AccountStatus.BLOCKED
                && !activeRestrictions.contains(RestrictionType.CANNOT_APPLY);
    }
}