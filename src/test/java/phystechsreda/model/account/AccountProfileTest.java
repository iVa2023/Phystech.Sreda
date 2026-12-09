package phystechsreda.model.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import phystechsreda.model.common.SkillTag;

class AccountProfileTest {
    private final UUID id = UUID.randomUUID();

    @Test
    void defaultProfileIsEmpty() {
        AccountProfile profile = AccountProfile.createDefault(id);

        assertEquals(id, profile.userId());
        assertEquals("", profile.fullName());
        assertEquals("", profile.phystechEmail());
        assertFalse(profile.emailVerified());
        assertEquals(ModerationStanding.normal(), profile.standing());
        assertEquals(Set.of(UserRole.STUDENT), profile.roles());
        assertEquals(Set.of(), profile.skills());
        assertEquals(0, profile.trustTokens());
    }

    @Test
    void registrationProfileKeepsNameEmailAndPhone() {
        AccountProfile profile = AccountProfile.createFromRegistration(
                id, " Иван Петров ", " Ivan@Phystech.edu ", "+79001234567");

        assertEquals("Иван Петров", profile.fullName());
        assertEquals("ivan@phystech.edu", profile.phystechEmail());
        assertEquals(new ContactInfo("", "+79001234567"), profile.contactInfo());
        assertFalse(profile.emailVerified());
    }

    @Test
    void nullUserIdIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> AccountProfile.createDefault(null));
    }

    @Test
    void otherEmailDomainIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> AccountProfile.createFromRegistration(id, "Иван", "ivan@mail.ru", ""));

        assertEquals("Почта должна оканчиваться на @phystech.edu", error.getMessage());
    }

    @Test
    void emptyEmailCannotBeVerified() {
        AccountProfile profile = AccountProfile.createDefault(id).withPhystechEmail("  ", true);

        assertEquals("", profile.phystechEmail());
        assertFalse(profile.emailVerified());
    }

    @Test
    void nullFieldsGetDefaults() {
        AccountProfile profile = new AccountProfile(id, null, null, false, null, null, null, null, null, null, 0);

        assertEquals("", profile.fullName());
        assertEquals(ModerationStanding.normal(), profile.standing());
        assertEquals(Set.of(UserRole.STUDENT), profile.roles());
        assertEquals(new ContactInfo("", ""), profile.contactInfo());
        assertEquals(new DormLocation("", ""), profile.location());
        assertEquals(Set.of(), profile.skills());
        assertEquals("", profile.skillsDescription());
    }

    @Test
    void emptyRolesBecomeStudent() {
        AccountProfile profile = AccountProfile.createDefault(id).withRoles(Set.of());

        assertEquals(Set.of(UserRole.STUDENT), profile.roles());
    }

    @Test
    void badgeShowsVerification() {
        AccountProfile profile = AccountProfile.createDefault(id);

        assertEquals("Не подтверждена", profile.emailVerificationBadge());
        assertEquals("Подтверждена", profile.withPhystechEmail("ivan@phystech.edu", true).emailVerificationBadge());
    }

    @Test
    void withFullNameChangesName() {
        AccountProfile profile = AccountProfile.createDefault(id).withFullName("Иван Петров");

        assertEquals("Иван Петров", profile.fullName());
        assertEquals(id, profile.userId());
    }

    @Test
    void withPhystechEmailChangesEmail() {
        AccountProfile profile = AccountProfile.createDefault(id).withPhystechEmail("ivan@phystech.edu", true);

        assertEquals("ivan@phystech.edu", profile.phystechEmail());
        assertTrue(profile.emailVerified());
    }

    @Test
    void withStandingChangesStanding() {
        ModerationStanding blocked = new ModerationStanding(AccountStatus.BLOCKED, "Спам", Set.of());

        AccountProfile profile = AccountProfile.createDefault(id).withStanding(blocked);

        assertEquals(blocked, profile.standing());
    }

    @Test
    void withRolesChangesRoles() {
        AccountProfile profile = AccountProfile.createDefault(id).withRoles(Set.of(UserRole.MODERATOR));

        assertEquals(Set.of(UserRole.MODERATOR), profile.roles());
    }

    @Test
    void withContactInfoChangesContacts() {
        AccountProfile profile = AccountProfile.createDefault(id).withContactInfo(new ContactInfo("@ivan", ""));

        assertEquals("@ivan", profile.contactInfo().telegramHandle());
    }

    @Test
    void withLocationChangesLocation() {
        AccountProfile profile = AccountProfile.createDefault(id).withLocation(new DormLocation("6", "412"));

        assertEquals(new DormLocation("6", "412"), profile.location());
    }

    @Test
    void withSkillsChangesSkillsAndDescription() {
        AccountProfile profile = AccountProfile.createDefault(id).withSkills(Set.of(SkillTag.JAVA), " Пишу код ");

        assertEquals(Set.of(SkillTag.JAVA), profile.skills());
        assertEquals("Пишу код", profile.skillsDescription());
    }

    @Test
    void withTrustTokensChangesTokens() {
        AccountProfile profile = AccountProfile.createDefault(id).withTrustTokens(5);

        assertEquals(5, profile.trustTokens());
    }
}
