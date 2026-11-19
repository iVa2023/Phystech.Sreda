package phystechsreda.model.account;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import phystechsreda.model.common.SkillTag;

public record AccountProfile(
        UUID userId,
        String fullName,
        String phystechEmail,
        boolean emailVerified,
        ModerationStanding standing,
        Set<UserRole> roles,
        ContactInfo contactInfo,
        DormLocation location,
        Set<SkillTag> skills,
        String skillsDescription,
        int trustTokens) {

    public AccountProfile {
        if (userId == null) {
            throw new IllegalArgumentException("userId cannot be null");
        }
        fullName = (fullName == null) ? "" : fullName.strip();
        if (phystechEmail != null && !phystechEmail.isBlank()) {
            String normalizedEmail = phystechEmail.strip().toLowerCase(Locale.ROOT);
            if (!normalizedEmail.endsWith("@phystech.edu")) {
                throw new IllegalArgumentException(
                        "Почта должна оканчиваться на @phystech.edu");
            }
            phystechEmail = normalizedEmail;
        } else {
            phystechEmail = "";
            emailVerified = false;
        }
        standing = (standing == null) ? ModerationStanding.normal() : standing;
        roles =
                (roles == null || roles.isEmpty())
                        ? Set.of(UserRole.STUDENT)
                        : Set.copyOf(roles);
        contactInfo =
                (contactInfo == null) ? new ContactInfo("", "") : contactInfo;
        location = (location == null) ? new DormLocation("", "") : location;
        skills = (skills == null) ? Set.of() : Set.copyOf(skills);
        skillsDescription =
                (skillsDescription == null) ? "" : skillsDescription.strip();
    }

    public static AccountProfile createDefault(UUID userId) {
        return new AccountProfile(
                userId,
                "",
                "",
                false,
                ModerationStanding.normal(),
                Set.of(UserRole.STUDENT),
                new ContactInfo("", ""),
                new DormLocation("", ""),
                Set.of(),
                "",
                0);
    }

    public static AccountProfile createFromRegistration(
            UUID userId, String fullName, String phystechEmail, String phoneNumber) {
        return new AccountProfile(
                userId,
                fullName,
                phystechEmail,
                false,
                ModerationStanding.normal(),
                Set.of(UserRole.STUDENT),
                new ContactInfo("", phoneNumber),
                new DormLocation("", ""),
                Set.of(),
                "",
                0);
    }

    public String emailVerificationBadge() {
        return emailVerified ? "Подтверждена" : "Не подтверждена";
    }

    public AccountProfile withFullName(String newFullName) {
        return new AccountProfile(
                userId,
                newFullName,
                phystechEmail,
                emailVerified,
                standing,
                roles,
                contactInfo,
                location,
                skills,
                skillsDescription,
                trustTokens);
    }

    public AccountProfile withPhystechEmail(String newEmail, boolean verified) {
        return new AccountProfile(
                userId,
                fullName,
                newEmail,
                verified,
                standing,
                roles,
                contactInfo,
                location,
                skills,
                skillsDescription,
                trustTokens);
    }

    public AccountProfile withStanding(ModerationStanding newStanding) {
        return new AccountProfile(
                userId,
                fullName,
                phystechEmail,
                emailVerified,
                newStanding,
                roles,
                contactInfo,
                location,
                skills,
                skillsDescription,
                trustTokens);
    }

    public AccountProfile withRoles(Set<UserRole> newRoles) {
        return new AccountProfile(
                userId,
                fullName,
                phystechEmail,
                emailVerified,
                standing,
                newRoles,
                contactInfo,
                location,
                skills,
                skillsDescription,
                trustTokens);
    }

    public AccountProfile withContactInfo(ContactInfo newContactInfo) {
        return new AccountProfile(
                userId,
                fullName,
                phystechEmail,
                emailVerified,
                standing,
                roles,
                newContactInfo,
                location,
                skills,
                skillsDescription,
                trustTokens);
    }

    public AccountProfile withLocation(DormLocation newLocation) {
        return new AccountProfile(
                userId,
                fullName,
                phystechEmail,
                emailVerified,
                standing,
                roles,
                contactInfo,
                newLocation,
                skills,
                skillsDescription,
                trustTokens);
    }

    public AccountProfile withSkills(
            Set<SkillTag> newSkills, String newDescription) {
        return new AccountProfile(
                userId,
                fullName,
                phystechEmail,
                emailVerified,
                standing,
                roles,
                contactInfo,
                location,
                newSkills,
                newDescription,
                trustTokens);
    }

    public AccountProfile withTrustTokens(int newTrustTokens) {
        return new AccountProfile(
                userId,
                fullName,
                phystechEmail,
                emailVerified,
                standing,
                roles,
                contactInfo,
                location,
                skills,
                skillsDescription,
                newTrustTokens);
    }
}