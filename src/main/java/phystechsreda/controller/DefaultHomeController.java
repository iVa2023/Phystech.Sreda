package phystechsreda.controller;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Scanner;
import java.util.Set;
import java.util.UUID;
import phystechsreda.model.AccountProfile;
import phystechsreda.model.AccountStatus;
import phystechsreda.model.ModerationStanding;
import phystechsreda.model.ReviewRole;
import phystechsreda.model.RestrictionType;
import phystechsreda.model.SkillTag;
import phystechsreda.model.User;
import phystechsreda.model.UserRole;
import phystechsreda.repository.AccountRepository;
import phystechsreda.repository.UserRepository;
import phystechsreda.service.AccountService;
import phystechsreda.service.EmailVerifier;

public final class DefaultHomeController implements HomeController {
    private final AccountService accounts;
    private final AccountRepository profiles;
    private final UserRepository users;
    private final EmailVerifier emailVerifier;
    private final Scanner scanner;
    private final UUID moderatorId;
    private final GoodsController goods;

    public DefaultHomeController(AccountService accounts, AccountRepository profiles,
                                 UserRepository users, EmailVerifier emailVerifier,
                                 Scanner scanner, UUID moderatorId) {
        this(accounts, profiles, users, emailVerifier, scanner, moderatorId, null);
    }

    public DefaultHomeController(AccountService accounts, AccountRepository profiles,
                                 UserRepository users, EmailVerifier emailVerifier,
                                 Scanner scanner, UUID moderatorId, GoodsController goods) {
        this.accounts = Objects.requireNonNull(accounts);
        this.profiles = Objects.requireNonNull(profiles);
        this.users = Objects.requireNonNull(users);
        this.emailVerifier = Objects.requireNonNull(emailVerifier);
        this.scanner = Objects.requireNonNull(scanner);
        this.moderatorId = moderatorId;
        this.goods = goods;
    }

    @Override
    public void open(User user) {
        initializeProfile(user);
        while (true) {
            printMenu(profiles.findByUserId(user.id()).orElseThrow());
            String command;
            try {
                command = read("Действие: ");
            } catch (InputCancelled e) {
                return;
            }
            try {
                runAction(user.id(), command);
            } catch (InputCancelled e) {
                // Return to the account menu without saving partial input.
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void runAction(UUID userId, String command) {
        switch (command) {
            case "1" -> showProfile(userId, userId);
            case "2" -> showProfile(userId, readTarget());
            case "3" -> {
                String name = read("Имя и фамилия: ");
                if (name.isBlank()) {
                    throw new IllegalArgumentException("Укажите имя.");
                }
                accounts.updateFullName(userId, name);
                System.out.println("Имя сохранено.");
            }
            case "4" -> updateEmail(userId);
            case "5" -> verifyEmail(userId);
            case "6" -> {
                String telegram = read("Telegram (можно оставить пустым): ");
                String phone = read("Телефон (можно оставить пустым): ");
                if (!phone.isEmpty() && !phone.matches("\\+7[0-9]{10}")) {
                    throw new IllegalArgumentException("Телефон должен быть в формате +7XXXXXXXXXX.");
                }
                accounts.updateContactInfo(userId, telegram, phone);
                System.out.println("Контакты сохранены.");
            }
            case "7" -> {
                String building = read("Корпус или общежитие: ");
                String room = read("Номер комнаты: ");
                accounts.updateDormLocation(userId, building, room);
                System.out.println("Адрес сохранён.");
            }
            case "8" -> {
                Set<SkillTag> skills = readSet("Навыки", SkillTag.class);
                accounts.updateSkills(userId, skills, read("Описание умений: "));
                System.out.println("Навыки сохранены.");
            }
            case "9" -> {
                accounts.assertCanParticipateInDeal(userId, readYesNo("Нужна передача в общежитии? (да/нет): "));
                System.out.println("Условия для участия выполнены.");
            }
            case "10" -> leaveReview(userId);
            case "11" -> {
                UUID reviewId = readId("ID отзыва: ");
                accounts.editOwnReview(userId, reviewId, readNumber("Оценка (1–5): "), read("Комментарий: "));
                System.out.println("Отзыв обновлён.");
            }
            case "12" -> {
                boolean deleted = accounts.requestMutualReviewDeletion(userId, readId("ID отзыва: "));
                System.out.println(deleted ? "Отзыв удалён." : "Запрос сохранён. Требуется согласие второй стороны.");
            }
            case "13" -> updateStanding(userId);
            case "14" -> updateRoles(userId);
            case "15" -> adjustTokens(userId);
            case "16", "17" -> {
                if (goods == null) System.out.println("Для барахолки запустите PostgreSQL и перезапустите приложение.");
                else if (command.equals("16")) goods.open(userId);
                else goods.fromEvent(userId);
            }
            default -> System.out.println("Неизвестная команда.");
        }
    }

    private void initializeProfile(User user) {
        if (profiles.findByUserId(user.id()).isPresent()) {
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
        if (goods != null) System.out.println(goods.reputation(viewerId,targetId));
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
        initializeProfile(target);
        return target.id();
    }

    private static void printMenu(AccountProfile profile) {
        System.out.println("""

                Личный кабинет
                1. Мой профиль и рейтинг
                2. Посмотреть профиль пользователя
                3. Изменить имя
                4. Изменить почту профиля
                5. Подтвердить почту профиля
                6. Изменить контакты
                7. Указать общежитие и комнату
                8. Изменить навыки и описание
                9. Проверить допуск к сделке
                10. Оставить отзыв
                11. Изменить свой отзыв
                12. Запросить или подтвердить удаление отзыва""");
        boolean moderator = profile.roles().contains(UserRole.MODERATOR);
        if (moderator) {
            System.out.println("13. Изменить статус и ограничения аккаунта");
        }
        if (moderator || profile.roles().contains(UserRole.DORM_ADMIN)) {
            System.out.println("14. Изменить роли пользователя");
        }
        if (moderator) {
            System.out.println("15. Изменить токены доверия");
        }
        System.out.println("16. Барахолка\n17. Мои события — забронировать оборудование");
        System.out.println("Введите esc, чтобы выйти из аккаунта или отменить текущее действие.");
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
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            throw new InputCancelled();
        }
        String line = scanner.nextLine().strip();
        if (line.equalsIgnoreCase("esc")) {
            throw new InputCancelled();
        }
        return line;
    }

    private static final class InputCancelled extends RuntimeException {
    }
}
