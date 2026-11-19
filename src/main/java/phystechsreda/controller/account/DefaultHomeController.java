package phystechsreda.controller.account;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import phystechsreda.controller.common.Screen;
import phystechsreda.controller.goods.GoodsController;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.AccountStatus;
import phystechsreda.model.account.ModerationStanding;
import phystechsreda.model.account.RestrictionType;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.model.account.UserRole;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.SkillTag;
import phystechsreda.repository.account.AccountRepository;
import phystechsreda.repository.auth.UserRepository;
import phystechsreda.service.account.AccountService;
import phystechsreda.service.auth.EmailVerifier;

public final class DefaultHomeController implements HomeController {
    private static final String[] EDIT_ITEMS = {
            "Изменить имя",
            "Изменить почту профиля",
            "Подтвердить почту профиля",
            "Изменить контакты",
            "Указать общежитие и комнату",
            "Изменить навыки и описание",
            "Проверить допуск к сделке"};
    private static final String[] REVIEW_ITEMS = {
            "Оставить отзыв",
            "Изменить свой отзыв",
            "Запросить или подтвердить удаление отзыва"};
    private static final String[] MODERATION_ITEMS = {
            "Изменить статус и ограничения аккаунта",
            "Изменить роли пользователя",
            "Изменить токены доверия"};

    private final AccountService accounts;
    private final AccountRepository profiles;
    private final UserRepository users;
    private final EmailVerifier emailVerifier;
    private final Screen screen;
    private final UUID moderatorId;
    private final GoodsController goods;

    public DefaultHomeController(AccountService accounts, AccountRepository profiles,
                                 UserRepository users, EmailVerifier emailVerifier,
                                 Screen screen, UUID moderatorId, GoodsController goods) {
        this.accounts = Objects.requireNonNull(accounts);
        this.profiles = Objects.requireNonNull(profiles);
        this.users = Objects.requireNonNull(users);
        this.emailVerifier = Objects.requireNonNull(emailVerifier);
        this.screen = Objects.requireNonNull(screen);
        this.moderatorId = moderatorId;
        this.goods = goods;
    }

    @Override
    public void open(User user) {
        prepare(user);
        UUID userId = user.id();
        while (true) {
            screen.open("Личный кабинет");
            int choice;
            if (isStaff(userId)) {
                choice = screen.menu("Назад",
                        "Мой профиль", "Изменить профиль", "Отзывы", "Найти пользователя", "Модерация");
            } else {
                choice = screen.menu("Назад",
                        "Мой профиль", "Изменить профиль", "Отзывы", "Найти пользователя");
            }
            switch (choice) {
                case 1 -> perform(userId, "Мой профиль");
                case 2 -> openSection(userId, "Изменить профиль", EDIT_ITEMS);
                case 3 -> openSection(userId, "Отзывы", REVIEW_ITEMS);
                case 4 -> perform(userId, "Найти пользователя");
                case 5 -> openSection(userId, "Модерация", MODERATION_ITEMS);
                default -> {
                    return;
                }
            }
        }
    }

    private void openSection(UUID userId, String title, String[] items) {
        while (true) {
            screen.open("Личный кабинет / " + title);
            int choice = screen.menu("Назад", items);
            if (choice == 0) {
                return;
            }
            perform(userId, items[choice - 1]);
        }
    }

    private void perform(UUID userId, String action) {
        screen.open("Личный кабинет / " + action);
        try {
            runAction(userId, action);
        } catch (InputCancelled e) {
            return;
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.out.println(e.getMessage());
        }
        screen.pause();
    }

    private boolean isStaff(UUID userId) {
        Set<UserRole> roles = profiles.findByUserId(userId).orElseThrow().roles();
        return roles.contains(UserRole.MODERATOR) || roles.contains(UserRole.DORM_ADMIN);
    }

    private void runAction(UUID userId, String command) {
        switch (command) {
            case "Мой профиль" -> showProfile(userId, userId);
            case "Найти пользователя" -> showProfile(userId, readTarget());
            case "Изменить имя" -> {
                String name = read("Имя и фамилия: ");
                if (name.isBlank()) {
                    throw new IllegalArgumentException("Укажите имя.");
                }
                accounts.updateFullName(userId, name);
                System.out.println("Имя сохранено.");
            }
            case "Изменить почту профиля" -> updateEmail(userId);
            case "Подтвердить почту профиля" -> verifyEmail(userId);
            case "Изменить контакты" -> {
                String telegram = read("Telegram (можно оставить пустым): ");
                String phone = read("Телефон (можно оставить пустым): ");
                if (!phone.isEmpty() && !phone.matches("\\+7[0-9]{10}")) {
                    throw new IllegalArgumentException("Телефон должен быть в формате +7XXXXXXXXXX.");
                }
                accounts.updateContactInfo(userId, telegram, phone);
                System.out.println("Контакты сохранены.");
            }
            case "Указать общежитие и комнату" -> {
                String building = read("Корпус или общежитие: ");
                String room = read("Номер комнаты: ");
                accounts.updateDormLocation(userId, building, room);
                System.out.println("Адрес сохранён.");
            }
            case "Изменить навыки и описание" -> {
                Set<SkillTag> skills = readSet("Навыки", SkillTag.class);
                accounts.updateSkills(userId, skills, read("Описание умений: "));
                System.out.println("Навыки сохранены.");
            }
            case "Проверить допуск к сделке" -> {
                accounts.assertCanParticipateInDeal(userId, readYesNo("Нужна передача в общежитии? (да/нет): "));
                System.out.println("Условия для участия выполнены.");
            }
            case "Оставить отзыв" -> leaveReview(userId);
            case "Изменить свой отзыв" -> {
                UUID reviewId = readId("ID отзыва: ");
                accounts.editOwnReview(userId, reviewId, readNumber("Оценка (1–5): "), read("Комментарий: "));
                System.out.println("Отзыв обновлён.");
            }
            case "Запросить или подтвердить удаление отзыва" -> {
                boolean deleted = accounts.requestMutualReviewDeletion(userId, readId("ID отзыва: "));
                System.out.println(deleted ? "Отзыв удалён." : "Запрос сохранён. Требуется согласие второй стороны.");
            }
            case "Изменить статус и ограничения аккаунта" -> updateStanding(userId);
            case "Изменить роли пользователя" -> updateRoles(userId);
            case "Изменить токены доверия" -> adjustTokens(userId);
            default -> System.out.println("Неизвестная команда.");
        }
    }

    @Override
    public void prepare(User user) {
        AccountProfile existing = profiles.findByUserId(user.id()).orElse(null);
        if (existing != null && !existing.fullName().isEmpty()) {
            return;
        }
        AccountProfile profile = accounts.initializeProfileOnRegistration(
                user.id(), user.name(), user.email(), user.phone());
        if (user.emailVerified()) {
            profile = accounts.verifyPhystechEmail(user.id());
        }
        if (user.id().equals(moderatorId)) {
            profiles.save(profile.withRoles(Set.of(UserRole.STUDENT, UserRole.MODERATOR)));
        }
    }

    private void showProfile(UUID viewerId, UUID targetId) {
        var view = accounts.getAccountView(viewerId, targetId);
        AccountProfile profile = view.profile();
        System.out.println("Профиль: " + profile.fullName());
        System.out.println("Навыки: " + profile.skills() + " " + profile.skillsDescription());
        System.out.println("Общий рейтинг: " + view.compositeRatingDisplay());
        if (goods != null) {
            System.out.println(goods.reputation(viewerId, targetId));
        }
        view.visibleContactInfo().ifPresent(contact ->
                System.out.printf("Контакты: Telegram %s, телефон %s%n",
                        contact.telegramHandle(), contact.phoneNumber()));
        if (viewerId.equals(targetId)) {
            System.out.println("ID аккаунта: " + profile.userId());
            System.out.println("Почта профиля: " + profile.phystechEmail() + " — " + profile.emailVerificationBadge());
            System.out.println("Общежитие: " + profile.location().buildingOrBlock() + " " + profile.location().roomNumber());
            System.out.println("Роли: " + profile.roles().stream().map(UserRole::displayName).toList());
            System.out.println("Статус: " + profile.standing().status().displayName());
            System.out.println("Причина: " + profile.standing().reason());
            System.out.println("Ограничения: " + profile.standing().activeRestrictions().stream()
                    .map(RestrictionType::displayName).toList());
            System.out.println("Токены доверия: " + profile.trustTokens());
        }
        for (ReviewRole role : ReviewRole.values()) {
            System.out.println(role.displayName() + " — " + view.roleRatingsDisplay().get(role));
            var reviews = view.reviewsByRole().get(role);
            if (reviews != null) {
                reviews.forEach(review -> System.out.printf("  %s | %d/5 | %s%n",
                        review.id(), review.rating(), review.comment()));
            }
        }
    }

    private void updateEmail(UUID userId) {
        String email = read("Новая почта профиля (@phystech.edu): ").toLowerCase(Locale.ROOT);
        if (!email.matches("[a-z0-9._%+-]+@phystech\\.edu")) {
            throw new IllegalArgumentException("Укажите корректную почту @phystech.edu.");
        }
        accounts.updatePhystechEmail(userId, email);
        System.out.println("Почта профиля сохранена. Для входа используется адрес регистрации.");
    }

    private void verifyEmail(UUID userId) {
        String email = profiles.findByUserId(userId).orElseThrow().phystechEmail();
        if (email.isEmpty() || !emailVerifier.confirm(email)) {
            throw new IllegalStateException("Не удалось подтвердить почту профиля.");
        }
        accounts.verifyPhystechEmail(userId);
        System.out.println("Почта профиля подтверждена.");
    }

    private void leaveReview(UUID authorId) {
        UUID target = readTarget();
        UUID dealId = readId("ID завершённого задания: ");
        ReviewRole role = readOption("Роль получателя", ReviewRole.class);
        var review = accounts.leaveReview(authorId, target, dealId, role,
                readNumber("Оценка (1–5): "), read("Комментарий: "));
        System.out.println("Отзыв сохранён. ID: " + review.id());
    }

    private void updateStanding(UUID moderatorId) {
        requireRole(moderatorId, UserRole.MODERATOR);
        UUID target = readTarget();
        AccountStatus status = readOption("Статус аккаунта", AccountStatus.class);
        String reason = read("Причина: ");
        Set<RestrictionType> restrictions = readSet("Ограничения", RestrictionType.class);
        accounts.updateModerationStanding(moderatorId, target, new ModerationStanding(status, reason, restrictions));
        System.out.println("Статус аккаунта обновлён.");
    }

    private void updateRoles(UUID actorId) {
        requireRole(actorId, UserRole.MODERATOR, UserRole.DORM_ADMIN);
        UUID target = readTarget();
        accounts.updateUserRoles(actorId, target, readSet("Роли", UserRole.class));
        System.out.println("Роли обновлены.");
    }

    private void adjustTokens(UUID actorId) {
        requireRole(actorId, UserRole.MODERATOR);
        UUID target = readTarget();
        int delta = readNumber("Изменение количества токенов (например 5 или -3): ");
        System.out.println("Токены доверия: " + accounts.adjustTrustTokens(target, delta).trustTokens());
    }

    private void requireRole(UUID userId, UserRole... roles) {
        Set<UserRole> current = profiles.findByUserId(userId).orElseThrow().roles();
        if (Arrays.stream(roles).noneMatch(current::contains)) {
            throw new IllegalStateException("Недостаточно прав для этой команды.");
        }
    }

    private UUID readTarget() {
        String email = read("Почта, с которой пользователь зарегистрировался: ").toLowerCase(Locale.ROOT);
        User target = users.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Пользователь не найден.")).user();
        prepare(target);
        return target.id();
    }

    private <E extends Enum<E>> E readOption(String label, Class<E> type) {
        System.out.println(label + " — " + Arrays.toString(type.getEnumConstants()));
        return Enum.valueOf(type, read("Вариант: ").toUpperCase(Locale.ROOT));
    }

    private <E extends Enum<E>> Set<E> readSet(String label, Class<E> type) {
        System.out.println(label + " — " + Arrays.toString(type.getEnumConstants()));
        String line = read("Варианты через запятую (пустая строка очищает список): ");
        Set<E> selected = EnumSet.noneOf(type);
        if (!line.isBlank()) {
            for (String value : line.split(",", -1)) {
                selected.add(Enum.valueOf(type, value.strip().toUpperCase(Locale.ROOT)));
            }
        }
        return selected;
    }

    private UUID readId(String prompt) {
        return UUID.fromString(read(prompt));
    }

    private int readNumber(String prompt) {
        return Integer.parseInt(read(prompt));
    }

    private boolean readYesNo(String prompt) {
        return switch (read(prompt).toLowerCase(Locale.ROOT)) {
            case "да" -> true;
            case "нет" -> false;
            default -> throw new IllegalArgumentException("Введите да или нет.");
        };
    }

    private String read(String prompt) {
        String line = screen.read(prompt);
        if (line == null) {
            throw new InputCancelled();
        }
        return line.strip();
    }

    private static final class InputCancelled extends RuntimeException {
    }
}
