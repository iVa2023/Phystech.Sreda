package phystechsreda.service.tasks;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.account.Review;
import phystechsreda.model.account.ReviewRole;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.SkillTag;
import phystechsreda.model.tasks.Candidate;
import phystechsreda.model.tasks.TaskCategory;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.account.AccountRepository;
import phystechsreda.repository.account.ReviewRepository;
import phystechsreda.repository.auth.UserRepository;
import phystechsreda.repository.tasks.TaskRepository;
import phystechsreda.service.account.AccountService;
import phystechsreda.service.notifications.NotificationService;

public class DefaultTaskService implements TaskService {
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");
    private static final BigDecimal MIN_RATING = BigDecimal.ONE;
    private static final BigDecimal MAX_RATING = BigDecimal.valueOf(5);
    private static final int LIST_SIZE = 100;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final TaskRepository taskRepository;
    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final AccountService accountService;
    private final NotificationService notifications;

    public DefaultTaskService(TaskRepository taskRepository, AccountRepository accountRepository,
                              UserRepository userRepository, ReviewRepository reviewRepository,
                              AccountService accountService, NotificationService notifications) {
        if (taskRepository == null || accountRepository == null || userRepository == null
                || reviewRepository == null || accountService == null || notifications == null) {
            throw new IllegalArgumentException("Dependencies cannot be null");
        }
        this.taskRepository = taskRepository;
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.reviewRepository = reviewRepository;
        this.accountService = accountService;
        this.notifications = notifications;
    }

    @Override
    public void checkCanPublish(User customer) {
        if (customer == null) {
            throw new IllegalArgumentException("customer is null");
        }
        if (!customer.emailVerified()) {
            throw new IllegalStateException("Подтвердите почту, чтобы публиковать задания.");
        }
        Optional<AccountProfile> profile = accountRepository.findByUserId(customer.id());
        if (profile.isEmpty()) {
            return;
        }
        if (!profile.get().standing().canPublish()) {
            throw new IllegalStateException("Публикация заданий для вашего аккаунта ограничена.");
        }
        if (!profile.get().contactInfo().isCompleteForDeals()) {
            throw new IllegalStateException("Укажите Telegram или телефон в личном кабинете, чтобы публиковать задания.");
        }
    }

    @Override
    public String validateTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Название не может быть пустым.");
        }
        if (title.strip().length() > 200) {
            throw new IllegalArgumentException("Слишком длинно: в названии до 200 символов.");
        }
        return title.strip();
    }

    @Override
    public String validateDescription(String description) {
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Опишите задание хотя бы парой слов.");
        }
        return description.strip();
    }

    @Override
    public String validateCategory(String category) {
        for (TaskCategory known : TaskCategory.values()) {
            if (known.title().equals(category)) {
                return category;
            }
        }
        throw new IllegalArgumentException("Выберите категорию из списка.");
    }

    @Override
    public OffsetDateTime validateDeadline(OffsetDateTime deadline) {
        if (deadline == null) {
            throw new IllegalArgumentException("Не получилось прочитать дату. Введите её как в примерах.");
        }
        if (!deadline.isAfter(OffsetDateTime.now())) {
            throw new IllegalArgumentException("Этот срок уже прошёл. Нужна дата в будущем.");
        }
        return deadline;
    }

    @Override
    public TaskListing.RewardKind validateRewardKind(TaskListing.RewardKind rewardKind) {
        if (rewardKind == null) {
            throw new IllegalArgumentException("Выберите вознаграждение из списка.");
        }
        return rewardKind;
    }

    @Override
    public BigDecimal validatePrice(BigDecimal price) {
        if (price == null) {
            return null;
        }
        if (price.signum() <= 0 || price.compareTo(MAX_PRICE) > 0) {
            throw new IllegalArgumentException("Нужно число больше нуля. Например: 300");
        }
        return price;
    }

    @Override
    public List<String> validateSkills(List<String> skills) {
        if (skills == null) {
            throw new IllegalArgumentException("skills is null");
        }
        List<String> checked = new ArrayList<>();
        for (String skill : skills) {
            String name = skill.strip().toUpperCase(Locale.ROOT);
            if (!isSkill(name)) {
                throw new IllegalArgumentException("Неизвестный навык: " + skill.strip());
            }
            if (!checked.contains(name)) {
                checked.add(name);
            }
        }
        return checked;
    }

    @Override
    public BigDecimal validateMinRating(BigDecimal minRating) {
        if (minRating == null) {
            return null;
        }
        if (minRating.compareTo(MIN_RATING) < 0 || minRating.compareTo(MAX_RATING) > 0) {
            throw new IllegalArgumentException("Порог рейтинга: число от 1 до 5.");
        }
        return minRating;
    }

    @Override
    public TaskListing publish(User customer, TaskListing.Details details) {
        checkCanPublish(customer);
        return taskRepository.create(customer.id(), checkDetails(details));
    }

    @Override
    public void update(User customer, UUID taskId, TaskListing.Details details) {
        checkCanPublish(customer);
        TaskListing task = customerTask(customer, taskId);
        if (!task.isOpen()) {
            throw new IllegalStateException("Изменить можно только открытое задание без исполнителя.");
        }
        taskRepository.update(taskId, customer.id(), checkDetails(details));
        notifyApplicants(task, customer.id(), "заказчик изменил условия задания");
    }

    @Override
    public void cancel(User customer, UUID taskId) {
        TaskListing task = customerTask(customer, taskId);
        if (!task.isOpen()) {
            throw new IllegalStateException("Снять с публикации можно только открытое задание без исполнителя.");
        }
        taskRepository.withdraw(taskId, customer.id());
        notifyApplicants(task, customer.id(), "заказчик снял задание с публикации");
    }

    @Override
    public TaskListing findById(UUID taskId) {
        Optional<TaskListing> task = taskRepository.findById(taskId);
        if (task.isEmpty()) {
            throw new IllegalArgumentException("Задание не найдено.");
        }
        return task.get();
    }

    @Override
    public List<TaskListing> findByCustomer(UUID customerId) {
        if (customerId == null) {
            throw new IllegalArgumentException("customerId is null");
        }
        return taskRepository.findByAuthor(customerId);
    }

    @Override
    public List<TaskListing> findWork(UUID executorId) {
        if (executorId == null) {
            throw new IllegalArgumentException("executorId is null");
        }
        return taskRepository.findByExecutor(executorId);
    }

    @Override
    public List<TaskListing> findOpenTasks(UUID viewerId, String word, String category,
                                           TaskListing.RewardKind reward) {
        List<TaskListing> found = new ArrayList<>();
        for (TaskListing task : taskRepository.findVisible(LIST_SIZE, 0)) {
            TaskListing.Details details = task.details();
            String text = (details.title() + " " + details.description()).toLowerCase(Locale.ROOT);
            if (task.customerId().equals(viewerId)) continue;
            if (isBlocked(task.customerId())) continue;
            if (word != null && !text.contains(word.toLowerCase(Locale.ROOT))) continue;
            if (category != null && !category.equals(details.category())) continue;
            if (reward != null && reward != details.rewardKind()) continue;
            found.add(task);
        }
        return found;
    }

    @Override
    public void checkCanApply(User executor, UUID taskId) {
        if (executor == null) {
            throw new IllegalArgumentException("executor is null");
        }
        TaskListing task = findById(taskId);
        if (!executor.emailVerified()) {
            throw new IllegalStateException("Подтвердите почту, чтобы откликаться на задания.");
        }
        if (executor.id().equals(task.customerId())) {
            throw new IllegalStateException("Нельзя откликнуться на своё задание.");
        }
        if (!task.isOpen() || task.hiddenReason() != null) {
            throw new IllegalStateException("На это задание уже нельзя откликнуться.");
        }
        if (task.applicationOf(executor.id()) != null) {
            throw new IllegalStateException("Вы уже откликнулись на это задание.");
        }
        Optional<AccountProfile> profile = accountRepository.findByUserId(executor.id());
        if (profile.isPresent() && !profile.get().contactInfo().isCompleteForDeals()) {
            throw new IllegalStateException("Укажите Telegram или телефон в личном кабинете, чтобы откликаться на задания.");
        }
        checkPerformer(executor.id(), task);
    }

    @Override
    public void apply(User executor, UUID taskId, String message) {
        checkCanApply(executor, taskId);
        TaskListing task = findById(taskId);
        List<TaskListing.Application> applications = new ArrayList<>(task.applications());
        applications.add(new TaskListing.Application(executor.id(), message == null ? "" : message.strip()));
        taskRepository.saveApplications(taskId, applications);
        if (task.invitations().contains(executor.id())) {
            taskRepository.saveInvitations(taskId, withoutUser(task.invitations(), executor.id()));
        }
        notify(task.customerId(), task, "новый отклик — " + executor.name());
    }

    @Override
    public void withdrawApplication(User executor, UUID taskId) {
        TaskListing task = findById(taskId);
        if (task.applicationOf(executor.id()) == null) {
            throw new IllegalStateException("Вы не откликались на это задание.");
        }
        if (!task.isOpen()) {
            throw new IllegalStateException("Отозвать отклик можно, пока исполнитель не выбран.");
        }
        taskRepository.saveApplications(taskId, without(task.applications(), executor.id()));
        notify(task.customerId(), task, "отклик отозван — " + executor.name());
    }

    @Override
    public List<Candidate> findCandidates(User customer, UUID taskId) {
        TaskListing task = openTaskOf(customer, taskId);
        BigDecimal minRating = task.details().minRating();
        List<Candidate> found = new ArrayList<>();
        for (User user : userRepository.findAll()) {
            if (user.id().equals(customer.id()) || user.blocked()) continue;
            if (task.invitations().contains(user.id()) || task.applicationOf(user.id()) != null) continue;
            Set<SkillTag> skills = skillsOf(user.id());
            if (!hasSkills(skills, task.details().requiredSkills())) continue;
            BigDecimal rating = performerRating(user.id());
            if (minRating != null && (rating == null || rating.compareTo(minRating) < 0)) continue;
            found.add(new Candidate(user, rating, skills));
        }
        return found;
    }

    @Override
    public void invite(User customer, UUID taskId, UUID userId) {
        TaskListing task = openTaskOf(customer, taskId);
        if (customer.id().equals(userId)) {
            throw new IllegalStateException("Нельзя пригласить самого себя.");
        }
        if (task.invitations().contains(userId)) {
            throw new IllegalStateException("Этот пользователь уже приглашён.");
        }
        if (task.applicationOf(userId) != null) {
            throw new IllegalStateException("Этот пользователь уже откликнулся.");
        }
        Optional<StoredUser> invited = userRepository.findById(userId);
        if (invited.isEmpty() || invited.get().user().blocked()) {
            throw new IllegalArgumentException("Этого пользователя нельзя пригласить.");
        }
        List<UUID> invitations = new ArrayList<>(task.invitations());
        invitations.add(userId);
        taskRepository.saveInvitations(taskId, invitations);
        notify(userId, task, "заказчик приглашает вас откликнуться");
    }

    @Override
    public void declineInvitation(User user, UUID taskId) {
        TaskListing task = findById(taskId);
        if (!task.invitations().contains(user.id())) {
            throw new IllegalStateException("Вас не приглашали в это задание.");
        }
        taskRepository.saveInvitations(taskId, withoutUser(task.invitations(), user.id()));
        notify(task.customerId(), task, "приглашение отклонено — " + user.name());
    }

    @Override
    public void chooseExecutor(User customer, UUID taskId, UUID executorId) {
        TaskListing task = customerTask(customer, taskId);
        if (!task.isOpen()) {
            throw new IllegalStateException("Выбрать исполнителя можно только в открытом задании.");
        }
        if (task.applicationOf(executorId) == null) {
            throw new IllegalArgumentException("Этот пользователь не откликался на задание.");
        }
        checkPerformer(executorId, task);
        move(task, TaskListing.Status.IN_PROGRESS, executorId);
        notify(executorId, task, "вас выбрали исполнителем");
        notifyApplicants(task, executorId, "заказчик выбрал другого исполнителя");
    }

    @Override
    public void refuse(User executor, UUID taskId) {
        TaskListing task = executorTask(executor, taskId);
        if (!task.isWorking()) {
            throw new IllegalStateException("Отказаться можно, пока задание в работе.");
        }
        move(task, TaskListing.Status.REOPENED, null);
        taskRepository.saveApplications(taskId, without(task.applications(), executor.id()));
        notify(task.customerId(), task, "исполнитель отказался, задание снова открыто для откликов");
    }

    @Override
    public void extendDeadline(User customer, UUID taskId, OffsetDateTime deadline) {
        TaskListing task = customerTask(customer, taskId);
        if (!task.isWorking()) {
            throw new IllegalStateException("Продлить срок можно, пока задание в работе.");
        }
        OffsetDateTime checked = validateDeadline(deadline);
        if (!checked.isAfter(task.details().deadlineAt())) {
            throw new IllegalArgumentException("Новый срок должен быть позже текущего.");
        }
        taskRepository.changeDeadline(taskId, checked);
        notify(task.assigneeId(), task, "срок продлён до " + show(checked));
    }

    @Override
    public void markReady(User executor, UUID taskId) {
        TaskListing task = executorTask(executor, taskId);
        if (!task.isWorking()) {
            throw new IllegalStateException("Отметить готовность можно, пока задание в работе.");
        }
        move(task, TaskListing.Status.IN_REVIEW, executor.id());
        notify(task.customerId(), task, "исполнитель сообщил, что работа готова. Проверьте её");
    }

    @Override
    public void accept(User customer, UUID taskId) {
        TaskListing task = customerTask(customer, taskId);
        if (task.status() != TaskListing.Status.IN_REVIEW) {
            throw new IllegalStateException("Принять работу можно, когда исполнитель отметил, что она готова.");
        }
        move(task, TaskListing.Status.COMPLETED, task.assigneeId());
        notify(task.assigneeId(), task, "заказчик принял работу, задание завершено");
    }

    @Override
    public void returnForRework(User customer, UUID taskId) {
        TaskListing task = customerTask(customer, taskId);
        if (task.status() != TaskListing.Status.IN_REVIEW) {
            throw new IllegalStateException("Вернуть на доработку можно, когда исполнитель отметил, что работа готова.");
        }
        move(task, TaskListing.Status.REWORK, task.assigneeId());
        notify(task.assigneeId(), task, "заказчик вернул работу на доработку");
    }

    @Override
    public void reportMissedDeadline(User customer, UUID taskId, String reason) {
        TaskListing task = customerTask(customer, taskId);
        if (!task.isWorking()) {
            throw new IllegalStateException("Сообщить о срыве срока можно, пока задание в работе.");
        }
        if (task.details().deadlineAt().isAfter(OffsetDateTime.now())) {
            throw new IllegalStateException("Срок ещё не прошёл.");
        }
        startDispute(task, customer, "Срыв срока: " + checkReason(reason));
        notify(task.assigneeId(), task, "заказчик сообщил о срыве срока. Спор рассмотрит модератор");
    }

    @Override
    public void openDispute(User user, UUID taskId, String reason) {
        TaskListing task = findById(taskId);
        if (task.status() != TaskListing.Status.IN_REVIEW) {
            throw new IllegalStateException("Открыть спор можно, пока работа на проверке.");
        }
        UUID other = counterpart(user.id(), task);
        if (other == null) {
            throw new IllegalStateException("Открыть спор могут только заказчик и исполнитель.");
        }
        startDispute(task, user, checkReason(reason));
        String side = other.equals(task.assigneeId()) ? "заказчик" : "исполнитель";
        notify(other, task, side + " открыл спор по приёмке работы. Спор рассмотрит модератор");
    }

    @Override
    public List<TaskListing> findDisputes(User moderator) {
        requireModerator(moderator);
        return taskRepository.findByStatus(TaskListing.Status.DISPUTED);
    }

    @Override
    public void decideDispute(User moderator, UUID taskId, TaskListing.Status result, OffsetDateTime deadline) {
        requireModerator(moderator);
        TaskListing task = findById(taskId);
        if (task.status() != TaskListing.Status.DISPUTED) {
            throw new IllegalStateException("Спор по этому заданию уже решён.");
        }
        String text = switch (result) {
            case COMPLETED -> "модератор засчитал выполнение, задание завершено";
            case IN_PROGRESS -> "модератор вернул задание в работу";
            case CANCELLED -> "модератор отменил задание";
            default -> throw new IllegalArgumentException("Такого решения нет.");
        };
        if (deadline != null) {
            validateDeadline(deadline);
            text = text + ", новый срок до " + show(deadline);
        }
        move(task, result, result == TaskListing.Status.CANCELLED ? null : task.assigneeId());
        if (deadline != null) {
            taskRepository.changeDeadline(taskId, deadline);
        }
        notify(task.customerId(), task, text);
        notify(task.assigneeId(), task, text);
    }

    @Override
    public void tick(OffsetDateTime now) {
        for (TaskListing task : taskRepository.findByStatus(TaskListing.Status.IN_REVIEW)) {
            if (task.autoAcceptAt().isAfter(now)) continue;
            if (taskRepository.changeStatus(task.id(), TaskListing.Status.IN_REVIEW, TaskListing.Status.COMPLETED,
                    task.assigneeId())) {
                String text = "заказчик не проверил работу за 3 дня, задание завершено автоматически";
                notify(task.customerId(), task, text);
                notify(task.assigneeId(), task, text);
            }
        }
    }

    @Override
    public BigDecimal performerRating(UUID userId) {
        int sum = 0;
        int count = 0;
        for (Review review : reviewRepository.findByTargetUserId(userId)) {
            if (review.targetRole() == ReviewRole.PERFORMER) {
                sum = sum + review.rating();
                count = count + 1;
            }
        }
        if (count == 0) {
            return null;
        }
        return BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
    }

    @Override
    public boolean canReview(UUID userId, TaskListing task) {
        UUID target = counterpart(userId, task);
        if (task.status() != TaskListing.Status.COMPLETED || target == null) {
            return false;
        }
        for (Review review : reviewRepository.findByTargetUserId(target)) {
            if (review.authorId().equals(userId) && review.dealId().equals(task.id())) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void leaveReview(User author, UUID taskId, int rating, String comment) {
        TaskListing task = findById(taskId);
        if (task.status() != TaskListing.Status.COMPLETED) {
            throw new IllegalStateException("Отзыв можно оставить после завершения задания.");
        }
        UUID target = counterpart(author.id(), task);
        if (target == null) {
            throw new IllegalStateException("Отзыв могут оставить только заказчик и исполнитель.");
        }
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("Оценка — число от 1 до 5.");
        }
        ReviewRole role = target.equals(task.assigneeId()) ? ReviewRole.PERFORMER : ReviewRole.CUSTOMER;
        accountService.leaveReview(author.id(), target, taskId, role, rating, comment);
        notify(target, task, "вам оставили отзыв, оценка " + rating);
    }

    private TaskListing.Details checkDetails(TaskListing.Details details) {
        if (details == null) {
            throw new IllegalArgumentException("details is null");
        }
        TaskListing.RewardKind rewardKind = validateRewardKind(details.rewardKind());
        BigDecimal price = null;
        String barterDescription = null;
        if (rewardKind == TaskListing.RewardKind.PAID) {
            price = validatePrice(details.price());
        }
        if (rewardKind == TaskListing.RewardKind.BARTER) {
            barterDescription = blankToNull(details.barterDescription());
        }
        return new TaskListing.Details(
                validateTitle(details.title()),
                validateDescription(details.description()),
                validateCategory(details.category()),
                validateDeadline(details.deadlineAt()),
                blankToNull(details.room()),
                validateSkills(details.requiredSkills()),
                validateMinRating(details.minRating()),
                rewardKind,
                price,
                barterDescription);
    }

    private TaskListing customerTask(User customer, UUID taskId) {
        TaskListing task = findById(taskId);
        if (!task.customerId().equals(customer.id())) {
            throw new IllegalStateException("Это может сделать только автор задания.");
        }
        return task;
    }

    private TaskListing openTaskOf(User customer, UUID taskId) {
        TaskListing task = customerTask(customer, taskId);
        if (!task.isOpen() || task.hiddenReason() != null) {
            throw new IllegalStateException("Пригласить исполнителя можно только в открытое задание.");
        }
        return task;
    }

    private TaskListing executorTask(User executor, UUID taskId) {
        TaskListing task = findById(taskId);
        if (!executor.id().equals(task.assigneeId())) {
            throw new IllegalStateException("Это может сделать только исполнитель задания.");
        }
        return task;
    }

    private void checkPerformer(UUID userId, TaskListing task) {
        Optional<AccountProfile> profile = accountRepository.findByUserId(userId);
        if (profile.isPresent() && !profile.get().standing().canApply()) {
            throw new IllegalStateException("Отклики на задания для этого аккаунта ограничены.");
        }
        BigDecimal minRating = task.details().minRating();
        if (minRating == null) {
            return;
        }
        String needed = "Нужен рейтинг исполнителя не ниже " + minRating.stripTrailingZeros().toPlainString();
        BigDecimal rating = performerRating(userId);
        if (rating == null) {
            throw new IllegalStateException(needed + ", а оценок пока нет.");
        }
        if (rating.compareTo(minRating) < 0) {
            throw new IllegalStateException(needed + ", а сейчас " + rating + ": не хватает "
                    + minRating.subtract(rating) + ".");
        }
    }

    private void move(TaskListing task, TaskListing.Status status, UUID assigneeId) {
        if (!taskRepository.changeStatus(task.id(), task.status(), status, assigneeId)) {
            throw new IllegalStateException("Задание уже изменилось. Откройте его заново.");
        }
    }

    private void startDispute(TaskListing task, User author, String reason) {
        if (!taskRepository.openDispute(task.id(), task.status(), new TaskListing.Dispute(author.id(), reason))) {
            throw new IllegalStateException("Задание уже изменилось. Откройте его заново.");
        }
    }

    private void requireModerator(User user) {
        if (user == null || !user.moderator()) {
            throw new IllegalStateException("Действие доступно только модератору.");
        }
    }

    private String checkReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Опишите, что случилось.");
        }
        return reason.strip();
    }

    private void notify(UUID userId, TaskListing task, String text) {
        notifications.notify(userId, "Задание «" + task.details().title() + "»: " + text);
    }

    private void notifyApplicants(TaskListing task, UUID except, String text) {
        for (TaskListing.Application application : task.applications()) {
            if (!application.userId().equals(except)) {
                notify(application.userId(), task, text);
            }
        }
        for (UUID invited : task.invitations()) {
            notify(invited, task, text);
        }
    }

    private String show(OffsetDateTime time) {
        return time.atZoneSameInstant(ZoneId.systemDefault()).format(DATE_FORMAT);
    }

    private Set<SkillTag> skillsOf(UUID userId) {
        Optional<AccountProfile> profile = accountRepository.findByUserId(userId);
        if (profile.isEmpty()) {
            return Set.of();
        }
        return profile.get().skills();
    }

    private boolean hasSkills(Set<SkillTag> skills, List<String> required) {
        for (String skill : required) {
            if (!skills.contains(SkillTag.valueOf(skill))) {
                return false;
            }
        }
        return true;
    }

    private List<UUID> withoutUser(List<UUID> users, UUID userId) {
        List<UUID> left = new ArrayList<>();
        for (UUID user : users) {
            if (!user.equals(userId)) {
                left.add(user);
            }
        }
        return left;
    }

    private List<TaskListing.Application> without(List<TaskListing.Application> applications, UUID userId) {
        List<TaskListing.Application> left = new ArrayList<>();
        for (TaskListing.Application application : applications) {
            if (!application.userId().equals(userId)) {
                left.add(application);
            }
        }
        return left;
    }

    private UUID counterpart(UUID userId, TaskListing task) {
        if (userId.equals(task.customerId())) {
            return task.assigneeId();
        }
        if (userId.equals(task.assigneeId())) {
            return task.customerId();
        }
        return null;
    }

    private boolean isBlocked(UUID userId) {
        Optional<StoredUser> user = userRepository.findById(userId);
        return user.isPresent() && user.get().user().blocked();
    }

    private boolean isSkill(String name) {
        for (SkillTag tag : SkillTag.values()) {
            if (tag.name().equals(name)) {
                return true;
            }
        }
        return false;
    }

    private String blankToNull(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return text.strip();
    }
}
