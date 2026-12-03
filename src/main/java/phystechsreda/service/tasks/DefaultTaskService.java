package phystechsreda.service.tasks;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import phystechsreda.model.account.AccountProfile;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.SkillTag;
import phystechsreda.model.tasks.TaskCategory;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.account.AccountRepository;
import phystechsreda.repository.auth.UserRepository;
import phystechsreda.repository.common.ListingRepository;

public class DefaultTaskService implements TaskService {
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");
    private static final BigDecimal MIN_RATING = BigDecimal.ONE;
    private static final BigDecimal MAX_RATING = BigDecimal.valueOf(5);
    private static final int LIST_SIZE = 100;

    private final ListingRepository<TaskListing, TaskListing.Details> taskRepository;
    private final AccountRepository accountRepository;
    private final UserRepository userRepository;

    public DefaultTaskService(ListingRepository<TaskListing, TaskListing.Details> taskRepository,
                              AccountRepository accountRepository, UserRepository userRepository) {
        if (taskRepository == null || accountRepository == null || userRepository == null) {
            throw new IllegalArgumentException("Dependencies cannot be null");
        }
        this.taskRepository = taskRepository;
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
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
        TaskListing.Details checked = new TaskListing.Details(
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
        return taskRepository.create(customer.id(), checked);
    }

    @Override
    public List<TaskListing> findByCustomer(UUID customerId) {
        if (customerId == null) {
            throw new IllegalArgumentException("customerId is null");
        }
        return taskRepository.findByAuthor(customerId);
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
