package phystechsreda.controller.account;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import phystechsreda.controller.common.Screen;
import phystechsreda.controller.goods.GoodsController;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.ContactInfo;
import phystechsreda.model.account.DormLocation;
import phystechsreda.model.account.PublicAccountView;
import phystechsreda.model.account.RestrictionType;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.model.account.UserRole;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.SkillTag;
import phystechsreda.repository.account.AccountRepository;
import phystechsreda.repository.auth.UserRepository;
import phystechsreda.service.account.AccountService;
import phystechsreda.service.auth.EmailVerifier;
import phystechsreda.service.notifications.NotificationService;

public final class DefaultHomeController implements HomeController {
    private static final String TITLE = "Личный кабинет";
    private static final String[] EDIT_ITEMS = {
            "Изменить имя",
            "Изменить почту профиля",
            "Подтвердить почту профиля",
            "Изменить контакты",
            "Указать общежитие и комнату",
            "Изменить навыки и описание",
            "Проверить допуск к сделке"};
    private static final String[] STARS = {"Очень плохо", "Плохо", "Нормально", "Хорошо", "Отлично"};
    private static final String EDIT_REVIEW = "Изменить";
    private static final String ASK_DELETION = "Попросить удалить";
    private static final String AGREE_DELETION = "Согласиться на удаление";
    private static final int LATEST_REVIEWS = 3;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final AccountService accounts;
    private final AccountRepository profiles;
    private final UserRepository users;
    private final EmailVerifier emailVerifier;
    private final NotificationService notifications;
    private final Screen screen;
    private final GoodsController goods;

    public DefaultHomeController(AccountService accounts, AccountRepository profiles,
                                 UserRepository users, EmailVerifier emailVerifier,
                                 NotificationService notifications, Screen screen, GoodsController goods) {
        this.accounts = Objects.requireNonNull(accounts);
        this.profiles = Objects.requireNonNull(profiles);
        this.users = Objects.requireNonNull(users);
        this.emailVerifier = Objects.requireNonNull(emailVerifier);
        this.notifications = Objects.requireNonNull(notifications);
        this.screen = Objects.requireNonNull(screen);
        this.goods = goods;
    }

    @Override
    public void open(User user) {
        prepare(user);
        UUID userId = user.id();
        while (true) {
            screen.open(TITLE);
            int choice = screen.menu("Назад",
                    "Мой профиль", "Изменить профиль", "Отзывы", "Найти пользователя");
            switch (choice) {
                case 1 -> perform(userId, "Мой профиль");
                case 2 -> openEditSection(userId);
                case 3 -> openReviews(userId);
                case 4 -> perform(userId, "Найти пользователя");
                default -> {
                    return;
                }
            }
        }
    }

    @Override
    public void prepare(User user) {
        AccountProfile profile = profiles.findByUserId(user.id()).orElse(null);
        if (profile == null || profile.fullName().isEmpty()) {
            profile = accounts.initializeProfileOnRegistration(
                    user.id(), user.name(), user.email(), user.phone());
            if (user.emailVerified()) {
                profile = accounts.verifyPhystechEmail(user.id());
            }
        }
        Set<UserRole> roles = new HashSet<>(profile.roles());
        if (user.moderator()) {
            roles.add(UserRole.MODERATOR);
        } else {
            roles.remove(UserRole.MODERATOR);
        }
        if (!roles.equals(profile.roles())) {
            profiles.save(profile.withRoles(roles));
        }
    }

    private void openEditSection(UUID userId) {
        while (true) {
            screen.open(TITLE + " / Изменить профиль");
            int choice = screen.menu("Назад", EDIT_ITEMS);
            if (choice == 0) {
                return;
            }
            perform(userId, EDIT_ITEMS[choice - 1]);
        }
    }

    private void perform(UUID userId, String action) {
        screen.open(TITLE + " / " + action);
        try {
            runAction(userId, action);
        } catch (InputCancelled e) {
            return;
        } catch (IllegalArgumentException | IllegalStateException e) {
            screen.line(e.getMessage());
        }
        screen.pause();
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
                screen.line("Имя сохранено.");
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
                screen.line("Контакты сохранены.");
            }
            case "Указать общежитие и комнату" -> {
                String building = read("Корпус или общежитие: ");
                String room = read("Номер комнаты: ");
                accounts.updateDormLocation(userId, building, room);
                screen.line("Адрес сохранён.");
            }
            case "Изменить навыки и описание" -> updateSkills(userId);
            case "Проверить допуск к сделке" -> checkDeal(userId);
        }
    }

    private void showProfile(UUID viewerId, UUID targetId) {
        PublicAccountView view = accounts.getAccountView(viewerId, targetId);
        AccountProfile profile = view.profile();
        screen.row("Имя", profile.fullName());
        screen.row("Навыки", skillsTitle(profile.skills()));
        screen.row("О себе", textTitle(profile.skillsDescription()));
        if (view.visibleContactInfo().isPresent()) {
            screen.row("Контакты", contactTitle(view.visibleContactInfo().get()));
        }
        if (viewerId.equals(targetId)) {
            screen.row("Почта профиля", profile.phystechEmail() + " — "
                    + profile.emailVerificationBadge().toLowerCase(Locale.ROOT));
            screen.row("Общежитие", locationTitle(profile.location()));
            screen.row("Роли", rolesTitle(profile.roles()));
            screen.row("Статус", profile.standing().status().displayName());
            if (!profile.standing().reason().isEmpty()) {
                screen.row("Причина", profile.standing().reason());
            }
            screen.row("Ограничения", restrictionsTitle(profile.standing().activeRestrictions()));
            screen.row("Токены доверия", String.valueOf(profile.trustTokens()));
        }
        screen.line("");
        screen.line("Рейтинг за задания и события");
        screen.row("Общий", view.compositeRatingDisplay());
        for (ReviewRole role : ReviewRole.values()) {
            if (role == ReviewRole.ITEM_OWNER_RENTER) {
                continue;
            }
            screen.row(role.displayName(), view.roleRatingsDisplay().get(role));
            List<Review> reviews = view.reviewsByRole().getOrDefault(role, List.of());
            for (int i = 0; i < reviews.size() && i < LATEST_REVIEWS; i++) {
                Review review = reviews.get(i);
                screen.line("      " + starsTitle(review.rating()) + " — " + commentTitle(review.comment())
                        + " — " + nameOf(review.authorId()) + ", " + dateTitle(review.updatedAt()));
            }
        }
        if (goods != null) {
            screen.line("");
            screen.line("Барахолка (в общий рейтинг не входит)");
            screen.line("  " + goods.reputation(viewerId, targetId));
        }
    }

    private void openReviews(UUID userId) {
        while (true) {
            screen.open(TITLE + " / Отзывы");
            int choice = screen.menu("Назад", "Отзывы обо мне", "Мои отзывы");
            if (choice == 0) {
                return;
            }
            showReviews(userId, choice == 2);
        }
    }

    private void showReviews(UUID userId, boolean mine) {
        String title = TITLE + (mine ? " / Мои отзывы" : " / Отзывы обо мне");
        while (true) {
            List<Review> reviews = mine ? accounts.findReviewsByAuthor(userId) : accounts.findReviewsAbout(userId);
            screen.open(title);
            if (reviews.isEmpty()) {
                screen.line(mine
                        ? "Вы ещё не оставляли отзывов. Отзыв оставляют после завершённого задания или события."
                        : "О вас пока нет отзывов.");
                screen.pause();
                return;
            }
            String[] rows = new String[reviews.size()];
            for (int i = 0; i < rows.length; i++) {
                rows[i] = reviewRow(reviews.get(i), userId);
            }
            int choice = screen.menu("Назад", rows);
            if (choice == 0) {
                return;
            }
            try {
                showReview(userId, reviews.get(choice - 1), title);
            } catch (IllegalArgumentException | IllegalStateException e) {
                screen.notice(e.getMessage());
            }
        }
    }

    private void showReview(UUID userId, Review review, String title) {
        boolean author = review.authorId().equals(userId);
        boolean asked = author ? review.authorRequestedDeletion() : review.targetRequestedDeletion();
        boolean otherAsked = author ? review.targetRequestedDeletion() : review.authorRequestedDeletion();
        screen.open(title);
        screen.row("Автор", nameOf(review.authorId()));
        screen.row("О ком", nameOf(review.targetUserId()));
        screen.row("Роль в сделке", review.targetRole().displayName());
        screen.row("Оценка", starsTitle(review.rating()));
        screen.row("Комментарий", commentTitle(review.comment()));
        screen.row("Дата", dateTitle(review.updatedAt()));
        if (otherAsked) {
            screen.row("Удаление", "вторая сторона просит удалить отзыв");
        }
        if (asked) {
            screen.row("Удаление", "вы попросили удалить, ждём согласия второй стороны");
        }
        screen.line("");
        List<String> actions = new ArrayList<>();
        if (author) {
            actions.add(EDIT_REVIEW);
        }
        if (otherAsked) {
            actions.add(AGREE_DELETION);
        }
        if (!asked && !otherAsked) {
            actions.add(ASK_DELETION);
        }
        int choice = screen.menu("Назад", actions.toArray(new String[0]));
        if (choice == 0) {
            return;
        }
        if (actions.get(choice - 1).equals(EDIT_REVIEW)) {
            editReview(userId, review, title);
        } else {
            deleteReview(userId, review, title, actions.get(choice - 1));
        }
    }

    private void editReview(UUID userId, Review review, String title) {
        int stars = 0;
        String comment = null;
        while (comment == null) {
            screen.open(title + " — изменение");
            screen.line("Какую оценку поставить теперь? Сейчас: " + starsTitle(review.rating()) + ".");
            screen.line("");
            stars = screen.menu("Назад", STARS);
            if (stars == 0) {
                return;
            }
            screen.open(title + " — изменение");
            screen.line("Напишите новый комментарий. Сейчас: " + commentTitle(review.comment()) + ".");
            comment = screen.ask("оставить прежний", line -> line);
        }
        if (comment.isEmpty()) {
            comment = review.comment();
        }
        accounts.editOwnReview(userId, review.id(), stars, comment);
        notifications.notify(review.targetUserId(), "Отзыв о вас изменён: " + nameOf(userId)
                + " теперь ставит " + starsTitle(stars) + ".");
        screen.notice("Отзыв обновлён.");
    }

    private void deleteReview(UUID userId, Review review, String title, String action) {
        screen.open(title);
        if (action.equals(AGREE_DELETION)) {
            screen.line("Отзыв удалится насовсем и перестанет влиять на рейтинг.");
        } else {
            screen.line("Отзыв удалится, только когда вторая сторона согласится. До этого он виден всем.");
        }
        screen.line("");
        if (screen.menu("Не удалять", action) == 0) {
            return;
        }
        UUID other = review.authorId().equals(userId) ? review.targetUserId() : review.authorId();
        if (accounts.requestMutualReviewDeletion(userId, review.id())) {
            notifications.notify(other, "Отзыв с оценкой " + starsTitle(review.rating())
                    + " удалён по взаимному согласию с пользователем " + nameOf(userId) + ".");
            screen.notice("Отзыв удалён: обе стороны согласились.");
        } else {
            notifications.notify(other, nameOf(userId) + " просит удалить отзыв с оценкой "
                    + starsTitle(review.rating()) + ". Ответить можно в личном кабинете, пункт «Отзывы».");
            screen.notice("Запрос отправлен. Отзыв удалится, когда вторая сторона согласится.");
        }
    }

    private String reviewRow(Review review, UUID userId) {
        boolean author = review.authorId().equals(userId);
        String row;
        if (author) {
            row = nameOf(review.targetUserId()) + " (" + review.targetRole().displayName() + ")";
        } else {
            row = review.targetRole().displayName() + ", автор " + nameOf(review.authorId());
        }
        row = row + " — " + starsTitle(review.rating()) + " — " + commentTitle(review.comment())
                + " — " + dateTitle(review.updatedAt());
        if (author ? review.targetRequestedDeletion() : review.authorRequestedDeletion()) {
            return row + " — просят удалить";
        }
        if (author ? review.authorRequestedDeletion() : review.targetRequestedDeletion()) {
            return row + " — вы попросили удалить";
        }
        return row;
    }

    private void updateEmail(UUID userId) {
        String email = read("Новая почта профиля (@phystech.edu): ").toLowerCase(Locale.ROOT);
        if (!email.matches("[a-z0-9._%+-]+@phystech\\.edu")) {
            throw new IllegalArgumentException("Укажите корректную почту @phystech.edu.");
        }
        accounts.updatePhystechEmail(userId, email);
        screen.line("Почта профиля сохранена. Для входа используется адрес регистрации.");
    }

    private void verifyEmail(UUID userId) {
        String email = profiles.findByUserId(userId).orElseThrow().phystechEmail();
        if (email.isEmpty() || !emailVerifier.confirm(email)) {
            throw new IllegalStateException("Не удалось подтвердить почту профиля.");
        }
        accounts.verifyPhystechEmail(userId);
        screen.line("Почта профиля подтверждена.");
    }

    private void updateSkills(UUID userId) {
        AccountProfile profile = profiles.findByUserId(userId).orElseThrow();
        while (true) {
            screen.line("Что вы умеете? Сейчас: " + skillsTitle(profile.skills()) + ".");
            screen.line("");
            SkillTag[] tags = SkillTag.values();
            for (int i = 0; i < tags.length; i++) {
                screen.line(String.format("%3d  %s", i + 1, tags[i].displayName()));
            }
            screen.line("");
            screen.line("Введите номера через пробел. Например: 1 4");
            Set<SkillTag> skills = screen.ask("без навыков", this::toSkills);
            if (skills == null) {
                throw new InputCancelled();
            }
            screen.open(TITLE + " / Описание умений");
            screen.line("Расскажите, что умеете. Сейчас: " + textTitle(profile.skillsDescription()) + ".");
            screen.line("Например: объясняю матанализ, чиню ноутбуки");
            String description = screen.ask("без описания", line -> line);
            if (description != null) {
                accounts.updateSkills(userId, skills, description);
                screen.line("Навыки сохранены.");
                return;
            }
            screen.open(TITLE + " / Изменить навыки и описание");
        }
    }

    private void checkDeal(UUID userId) {
        screen.line("Для какой сделки проверить условия?");
        screen.line("");
        int choice = screen.menu("Назад", "Задание или событие", "Вещь с передачей в общежитии");
        if (choice == 0) {
            throw new InputCancelled();
        }
        accounts.assertCanParticipateInDeal(userId, choice == 2);
        screen.line("Условия для участия выполнены.");
    }

    private UUID readTarget() {
        String email = read("Почта, с которой пользователь зарегистрировался: ").toLowerCase(Locale.ROOT);
        User target = users.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Пользователь не найден.")).user();
        prepare(target);
        return target.id();
    }

    private Set<SkillTag> toSkills(String line) {
        SkillTag[] tags = SkillTag.values();
        Set<SkillTag> skills = new HashSet<>();
        for (String part : line.split(" ")) {
            if (part.isEmpty()) {
                continue;
            }
            int number = toInt(part);
            if (number < 1 || number > tags.length) {
                throw new IllegalArgumentException("Нужны номера из списка через пробел. Например: 1 4");
            }
            skills.add(tags[number - 1]);
        }
        return skills;
    }

    private int toInt(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String nameOf(UUID userId) {
        Optional<AccountProfile> profile = profiles.findByUserId(userId);
        if (profile.isPresent() && !profile.get().fullName().isEmpty()) {
            return profile.get().fullName();
        }
        Optional<StoredUser> user = users.findById(userId);
        if (user.isPresent()) {
            return user.get().user().name();
        }
        return "неизвестный пользователь";
    }

    private String skillsTitle(Set<SkillTag> skills) {
        List<String> titles = new ArrayList<>();
        for (SkillTag tag : SkillTag.values()) {
            if (skills.contains(tag)) {
                titles.add(tag.displayName());
            }
        }
        return titles.isEmpty() ? "не указаны" : String.join(", ", titles);
    }

    private String rolesTitle(Set<UserRole> roles) {
        List<String> titles = new ArrayList<>();
        for (UserRole role : UserRole.values()) {
            if (roles.contains(role)) {
                titles.add(role.displayName());
            }
        }
        return String.join(", ", titles);
    }

    private String restrictionsTitle(Set<RestrictionType> restrictions) {
        List<String> titles = new ArrayList<>();
        for (RestrictionType restriction : RestrictionType.values()) {
            if (restrictions.contains(restriction)) {
                titles.add(restriction.displayName());
            }
        }
        return titles.isEmpty() ? "нет" : String.join(", ", titles);
    }

    private String contactTitle(ContactInfo contact) {
        List<String> parts = new ArrayList<>();
        if (!contact.telegramHandle().isEmpty()) {
            parts.add("Telegram " + contact.telegramHandle());
        }
        if (!contact.phoneNumber().isEmpty()) {
            parts.add("телефон " + contact.phoneNumber());
        }
        return parts.isEmpty() ? "не указаны" : String.join(", ", parts);
    }

    private String locationTitle(DormLocation location) {
        if (location.buildingOrBlock().isEmpty() && location.roomNumber().isEmpty()) {
            return "не указано";
        }
        return location.buildingOrBlock() + ", комната " + location.roomNumber();
    }

    private String textTitle(String text) {
        return text.isEmpty() ? "не указано" : text;
    }

    private String starsTitle(int rating) {
        return rating + " из 5";
    }

    private String commentTitle(String comment) {
        return comment.isEmpty() ? "без комментария" : "«" + comment + "»";
    }

    private String dateTitle(Instant time) {
        return DATE_FORMAT.format(time.atZone(ZoneId.systemDefault()));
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
