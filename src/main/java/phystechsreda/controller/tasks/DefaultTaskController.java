package phystechsreda.controller.tasks;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import phystechsreda.controller.common.Screen;
import phystechsreda.controller.moderation.ModerationActions;
import phystechsreda.model.auth.StoredUser;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.SkillTag;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.model.tasks.Candidate;
import phystechsreda.model.tasks.TaskCategory;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.auth.UserRepository;
import phystechsreda.service.moderation.ModerationService;
import phystechsreda.service.tasks.TaskService;

public class DefaultTaskController implements TaskController {
    private static final String TITLE = "Задания";
    private static final String FORM = "Задания / Новое задание — ";
    private static final String EDIT_FORM = "Задания / Изменение задания — ";
    private static final String SEARCH = "Задания / Поиск — ";
    private static final DateTimeFormatter INPUT_FORMAT = DateTimeFormatter.ofPattern("d.M.yyyy H:mm");
    private static final DateTimeFormatter OUTPUT_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final String APPLY = "Откликнуться";
    private static final String WITHDRAW = "Отозвать отклик";
    private static final String CHOOSE = "Выбрать исполнителя";
    private static final String EDIT = "Изменить";
    private static final String CANCEL = "Снять с публикации";
    private static final String EXTEND = "Продлить срок";
    private static final String ACCEPT = "Принять работу";
    private static final String REWORK = "Вернуть на доработку";
    private static final String READY = "Работа готова";
    private static final String REFUSE = "Отказаться от задания";
    private static final String REVIEW = "Оставить отзыв";
    private static final String INVITE = "Пригласить исполнителя";
    private static final String DECLINE = "Отказаться от приглашения";
    private static final String MISSED_DEADLINE = "Сообщить о срыве срока";
    private static final String DISPUTE = "Открыть спор";

    private final TaskService taskService;
    private final UserRepository users;
    private final ModerationActions moderation;
    private final Screen screen;

    public DefaultTaskController(TaskService taskService, UserRepository users,
                                 ModerationService moderation, Screen screen) {
        if (taskService == null) throw new NullPointerException("Принят null в качестве сервиса заданий!");
        if (users == null) throw new NullPointerException("Принят null в качестве хранилища пользователей!");
        if (screen == null) throw new NullPointerException("Принят null в качестве экрана!");
        this.taskService = taskService;
        this.users = users;
        this.moderation = new ModerationActions(moderation, screen);
        this.screen = screen;
    }

    @Override
    public void open(User user) {
        taskService.tick(OffsetDateTime.now());
        while (true) {
            screen.open(TITLE);
            int choice = screen.menu("Назад", "Все задания", "Найти задание", "Опубликовать задание", "Мои задания",
                    "Моя работа");
            if (choice == 0) return;
            try {
                if (choice == 1) showCatalog(user, new Search(), "Все задания");
                if (choice == 2) search(user);
                if (choice == 3) publish(user);
                if (choice == 4) showMyTasks(user);
                if (choice == 5) showMyWork(user);
            } catch (IllegalArgumentException | IllegalStateException e) {
                screen.notice(e.getMessage());
            }
        }
    }

    private void showCatalog(User user, Search search, String title) {
        while (true) {
            List<TaskListing> tasks = taskService.findOpenTasks(user.id(), search.word, search.category, search.reward);
            screen.open(TITLE + " / " + title);
            if (tasks.isEmpty()) {
                screen.line("Ничего не найдено.");
                screen.pause();
                return;
            }
            String[] titles = new String[tasks.size()];
            for (int i = 0; i < titles.length; i++) {
                TaskListing.Details details = tasks.get(i).details();
                titles[i] = details.title() + " — "
                        + rewardTitle(details.rewardKind(), details.price(), details.barterDescription())
                        + " — до " + deadlineTitle(details.deadlineAt());
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            showTask(user, tasks.get(choice - 1));
        }
    }

    private void showTask(User user, TaskListing task) {
        TaskListing.Details details = task.details();
        TaskListing.Application application = task.applicationOf(user.id());
        screen.open(TITLE + " / " + details.title());
        printDetails(details);
        screen.row("Заказчик", personTitle(task.customerId()));
        if (application != null) screen.row("Ваш отклик", messageTitle(application));
        screen.line("");
        int choice = screen.menu("Назад", application == null ? APPLY : WITHDRAW, moderation.title(user));
        if (choice == 2) {
            moderation.perform(user, ListingKind.TASK, task.id(), TITLE + " / " + details.title());
        }
        if (choice != 1) return;
        try {
            if (application == null) {
                apply(user, task);
            } else {
                taskService.withdrawApplication(user, task.id());
                screen.notice("Отклик отозван.");
            }
        } catch (IllegalArgumentException | IllegalStateException e) {
            screen.notice(e.getMessage());
        }
    }

    private void apply(User user, TaskListing task) {
        taskService.checkCanApply(user, task.id());
        screen.open(TITLE + " / " + task.details().title());
        screen.line("Что написать заказчику?");
        screen.line("Например: могу сделать завтра вечером");
        String message = screen.ask("без сообщения", line -> line);
        if (message == null) return;
        taskService.apply(user, task.id(), message);
        screen.notice("Отклик отправлен. Ответ заказчика смотрите в пункте «Моя работа».");
    }

    private void printDetails(TaskListing.Details details) {
        screen.row("Описание", details.description());
        screen.row("Категория", details.category());
        screen.row("Вознаграждение", rewardTitle(details.rewardKind(), details.price(), details.barterDescription()));
        screen.row("Срок", "до " + deadlineTitle(details.deadlineAt()));
        if (details.room() != null) screen.row("Комната", details.room());
        if (!details.requiredSkills().isEmpty()) screen.row("Нужные навыки", skillTitles(details.requiredSkills()));
        if (details.minRating() != null) screen.row("Рейтинг исполнителя", "не ниже " + details.minRating());
    }

    private void search(User user) {
        Search search = new Search();
        int step = 1;
        while (step >= 1 && step <= 3) {
            boolean answered = switch (step) {
                case 1 -> askWord(search);
                case 2 -> askSearchCategory(search);
                default -> askSearchReward(search);
            };
            step = answered ? step + 1 : step - 1;
        }
        if (step > 3) showCatalog(user, search, "Поиск");
    }

    private boolean askWord(Search search) {
        screen.open(SEARCH + "шаг 1 из 3");
        screen.line("Какое слово искать в названии и описании?");
        screen.line("Например: матан");
        String word = screen.ask("искать любые задания", line -> line);
        if (word == null) return false;
        search.word = word.isEmpty() ? null : word;
        return true;
    }

    private boolean askSearchCategory(Search search) {
        screen.open(SEARCH + "шаг 2 из 3");
        screen.line("Какая категория нужна?");
        screen.line("");
        TaskCategory[] categories = TaskCategory.values();
        String[] titles = new String[categories.length + 1];
        titles[0] = "Любая категория";
        for (int i = 0; i < categories.length; i++) {
            titles[i + 1] = categories[i].title();
        }
        int choice = screen.menu("Назад", titles);
        if (choice == 0) return false;
        search.category = choice == 1 ? null : titles[choice - 1];
        return true;
    }

    private boolean askSearchReward(Search search) {
        screen.open(SEARCH + "шаг 3 из 3");
        screen.line("Какое вознаграждение интересует?");
        screen.line("");
        int choice = screen.menu("Назад", "Не важно", "Деньги", "Бартер", "Бесплатная помощь");
        if (choice == 0) return false;
        search.reward = null;
        if (choice == 2) search.reward = TaskListing.RewardKind.PAID;
        if (choice == 3) search.reward = TaskListing.RewardKind.BARTER;
        if (choice == 4) search.reward = TaskListing.RewardKind.FREE;
        return true;
    }

    private String personTitle(UUID userId) {
        Optional<StoredUser> person = users.findById(userId);
        if (person.isEmpty()) return "неизвестен";
        return person.get().user().name() + ", " + person.get().user().phone();
    }

    private String nameTitle(UUID userId) {
        Optional<StoredUser> person = users.findById(userId);
        if (person.isEmpty()) return "неизвестен";
        return person.get().user().name();
    }

    private String deadlineTitle(OffsetDateTime deadline) {
        return deadline.atZoneSameInstant(ZoneId.systemDefault()).format(OUTPUT_FORMAT);
    }

    private void publish(User user) {
        taskService.checkCanPublish(user);
        Draft draft = new Draft();
        int step = 1;
        while (step >= 1 && step <= 5) {
            boolean answered = switch (step) {
                case 1 -> askTitle(draft, "шаг 1 из 5");
                case 2 -> askDescription(draft, "шаг 2 из 5");
                case 3 -> askCategory(draft, "шаг 3 из 5");
                case 4 -> askDeadline(draft, "шаг 4 из 5");
                default -> askReward(draft, "шаг 5 из 5");
            };
            step = answered ? step + 1 : step - 1;
        }
        if (step < 1) {
            screen.notice("Задание не опубликовано.");
            return;
        }
        review(user, draft);
    }

    private void review(User user, Draft draft) {
        boolean editing = draft.taskId != null;
        while (true) {
            screen.open(draft.form + "проверка");
            screen.line("Проверьте задание. Чтобы изменить строку, введите её номер.");
            screen.line("");
            screen.row("1  Название", draft.title);
            screen.row("2  Описание", draft.description);
            screen.row("3  Категория", draft.category);
            screen.row("4  Срок", "до " + deadlineTitle(draft.deadline));
            screen.row("5  Вознаграждение", rewardTitle(draft.rewardKind, draft.price, draft.barterDescription));
            screen.row("6  Комната", draft.room.isEmpty() ? "не указана" : draft.room);
            screen.row("7  Нужные навыки", draft.skills.isEmpty() ? "подойдёт любой исполнитель" : skillTitles(draft.skills));
            screen.row("8  Рейтинг исполнителя", draft.minRating == null ? "подойдёт любой" : "не ниже " + draft.minRating);
            screen.line("");
            screen.line(editing ? "  9  Сохранить изменения" : "  9  Опубликовать задание");
            screen.line(editing ? "  0  Выйти без сохранения" : "  0  Выйти без публикации");
            switch (screen.choose(9)) {
                case 1 -> askTitle(draft, "изменение");
                case 2 -> askDescription(draft, "изменение");
                case 3 -> askCategory(draft, "изменение");
                case 4 -> askDeadline(draft, "изменение");
                case 5 -> askReward(draft, "изменение");
                case 6 -> askRoom(draft);
                case 7 -> askSkills(draft);
                case 8 -> askMinRating(draft);
                case 9 -> {
                    try {
                        if (editing) {
                            taskService.update(user, draft.taskId, toDetails(draft));
                            screen.notice("Изменения сохранены.");
                        } else {
                            taskService.publish(user, toDetails(draft));
                            screen.notice("Готово: задание «" + draft.title + "» опубликовано.");
                        }
                        return;
                    } catch (IllegalArgumentException e) {
                        screen.notice(e.getMessage());
                    }
                }
                default -> {
                    screen.notice(editing ? "Изменения не сохранены." : "Задание не опубликовано.");
                    return;
                }
            }
        }
    }

    private boolean askTitle(Draft draft, String step) {
        screen.open(draft.form + step);
        screen.line("Как назвать задание?");
        screen.line("Коротко и по делу. Например: Помочь с лабораторной по Java");
        String title = screen.ask(null, taskService::validateTitle);
        if (title == null) return false;
        draft.title = title;
        return true;
    }

    private boolean askDescription(Draft draft, String step) {
        screen.open(draft.form + step);
        screen.line("Что нужно сделать?");
        screen.line("Опишите подробнее: что именно, где, сколько времени займёт.");
        String description = screen.ask(null, taskService::validateDescription);
        if (description == null) return false;
        draft.description = description;
        return true;
    }

    private boolean askCategory(Draft draft, String step) {
        screen.open(draft.form + step);
        screen.line("К какой категории относится задание?");
        screen.line("");
        TaskCategory[] categories = TaskCategory.values();
        String[] titles = new String[categories.length];
        for (int i = 0; i < categories.length; i++) {
            titles[i] = categories[i].title();
        }
        int choice = screen.menu("Назад", titles);
        if (choice == 0) return false;
        draft.category = titles[choice - 1];
        return true;
    }

    private boolean askDeadline(Draft draft, String step) {
        while (true) {
            screen.open(draft.form + step);
            screen.line("К какому сроку нужно выполнить задание?");
            screen.line("");
            int choice = screen.menu("Назад",
                    "Сегодня до 23:59",
                    "Завтра до 23:59",
                    "Через три дня",
                    "Через неделю",
                    "Указать свою дату и время");
            if (choice == 0) return false;
            if (choice < 5) {
                int[] days = {0, 1, 3, 7};
                draft.deadline = toOffset(LocalDate.now().plusDays(days[choice - 1]).atTime(23, 59));
                return true;
            }
            screen.open(draft.form + step);
            screen.line("К какому сроку нужно выполнить задание?");
            screen.line("Введите дату. Время можно не писать, тогда срок до конца дня.");
            screen.line("Примеры: 25.11 или 25.11 18:00");
            OffsetDateTime deadline = screen.ask(null, line -> taskService.validateDeadline(toDeadline(line)));
            if (deadline != null) {
                draft.deadline = deadline;
                return true;
            }
        }
    }

    private boolean askReward(Draft draft, String step) {
        while (true) {
            screen.open(draft.form + step);
            screen.line("Что получит исполнитель?");
            screen.line("");
            int choice = screen.menu("Назад",
                    "Деньги, цену укажу",
                    "Деньги, цена договорная",
                    "Бартер: вещь или услуга взамен",
                    "Ничего, помощь бесплатная");
            if (choice == 0) return false;
            BigDecimal price = null;
            String barterDescription = "";
            if (choice == 1) {
                screen.open(draft.form + step);
                screen.line("Сколько платите, в рублях?");
                screen.line("Например: 300");
                price = screen.ask(null, line -> taskService.validatePrice(BigDecimal.valueOf(toInt(line))));
                if (price == null) continue;
            }
            if (choice == 3) {
                screen.open(draft.form + step);
                screen.line("Что предлагаете взамен?");
                screen.line("Например: настольная игра или помощь с матанализом");
                barterDescription = screen.ask("обсудим при встрече", line -> line);
                if (barterDescription == null) continue;
            }
            if (choice <= 2) draft.rewardKind = TaskListing.RewardKind.PAID;
            if (choice == 3) draft.rewardKind = TaskListing.RewardKind.BARTER;
            if (choice == 4) draft.rewardKind = TaskListing.RewardKind.FREE;
            draft.price = price;
            draft.barterDescription = barterDescription;
            return true;
        }
    }

    private void askRoom(Draft draft) {
        screen.open(draft.form + "изменение");
        screen.line("В какой комнате нужна помощь?");
        screen.line("Например: 6-412");
        String room = screen.ask("не указывать", line -> line);
        if (room != null) draft.room = room;
    }

    private void askSkills(Draft draft) {
        screen.open(draft.form + "изменение");
        screen.line("Какие навыки нужны исполнителю?");
        screen.line("");
        SkillTag[] tags = SkillTag.values();
        for (int i = 0; i < tags.length; i++) {
            screen.line(String.format("%3d  %s", i + 1, tags[i].displayName()));
        }
        screen.line("");
        screen.line("Введите номера через пробел. Например: 1 4");
        List<String> skills = screen.ask("подойдёт любой исполнитель", this::toSkills);
        if (skills != null) draft.skills = skills;
    }

    private void askMinRating(Draft draft) {
        screen.open(draft.form + "изменение");
        screen.line("Нужен ли исполнитель с высоким рейтингом?");
        screen.line("Рейтинг — средняя оценка из отзывов, от 1 до 5.");
        screen.line("Откликнуться смогут только те, у кого рейтинг не ниже порога.");
        screen.line("");
        int choice = screen.menu("Назад", "Подойдёт любой", "Не ниже 3", "Не ниже 4", "Не ниже 4.5");
        if (choice == 1) draft.minRating = null;
        if (choice == 2) draft.minRating = new BigDecimal("3");
        if (choice == 3) draft.minRating = new BigDecimal("4");
        if (choice == 4) draft.minRating = new BigDecimal("4.5");
    }

    private void showMyTasks(User user) {
        while (true) {
            List<TaskListing> tasks = taskService.findByCustomer(user.id());
            screen.open(TITLE + " / Мои задания");
            if (tasks.isEmpty()) {
                screen.line("У вас пока нет заданий.");
                screen.pause();
                return;
            }
            String[] titles = new String[tasks.size()];
            for (int i = 0; i < titles.length; i++) {
                TaskListing task = tasks.get(i);
                titles[i] = task.details().title() + " — " + statusTitle(task.status());
                if (task.isOpen()) titles[i] += " — " + applicationsTitle(task.applications().size());
                if (task.hiddenReason() != null) titles[i] += " — скрыто модератором: " + task.hiddenReason();
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            showDeal(user, tasks.get(choice - 1).id());
        }
    }

    private void showMyWork(User user) {
        while (true) {
            List<TaskListing> tasks = taskService.findWork(user.id());
            screen.open(TITLE + " / Моя работа");
            if (tasks.isEmpty()) {
                screen.line("Здесь появятся задания, на которые вы откликнулись или куда вас пригласили.");
                screen.pause();
                return;
            }
            String[] titles = new String[tasks.size()];
            for (int i = 0; i < titles.length; i++) {
                TaskListing task = tasks.get(i);
                titles[i] = task.details().title() + " — " + statusTitle(task.status()) + " — " + workTitle(task, user.id());
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            showDeal(user, tasks.get(choice - 1).id());
        }
    }

    private void showDeal(User user, UUID taskId) {
        while (true) {
            TaskListing task = taskService.findById(taskId);
            TaskListing.Details details = task.details();
            boolean customer = task.customerId().equals(user.id());
            TaskListing.Application application = task.applicationOf(user.id());
            boolean invited = task.invitations().contains(user.id());
            if (!customer && application == null && !invited && !user.id().equals(task.assigneeId())) return;
            screen.open(TITLE + " / " + details.title());
            screen.row("Статус", statusTitle(task.status()));
            printDetails(details);
            if (!customer) screen.row("Заказчик", personTitle(task.customerId()));
            if (customer && task.assigneeId() != null) screen.row("Исполнитель", personTitle(task.assigneeId()));
            if (customer && task.isOpen()) screen.row("Отклики", applicationsTitle(task.applications().size()));
            if (customer && task.isOpen() && !task.invitations().isEmpty()) {
                screen.row("Приглашены", namesTitle(task.invitations()));
            }
            if (application != null) screen.row("Ваш отклик", messageTitle(application));
            if (task.dispute() != null) {
                screen.row("Спор открыл", task.dispute().openedBy().equals(task.customerId()) ? "заказчик" : "исполнитель");
                screen.row("Причина спора", task.dispute().reason());
            }
            if (task.hiddenReason() != null) screen.row("Скрыто модератором", task.hiddenReason());
            screen.line("");
            screen.line(hint(task, user.id()));
            screen.line("");
            List<String> actions = dealActions(task, user.id());
            int choice = screen.menu("Назад", actions.toArray(new String[0]));
            if (choice == 0) return;
            try {
                perform(user, task, actions.get(choice - 1));
            } catch (IllegalArgumentException | IllegalStateException e) {
                screen.notice(e.getMessage());
            }
        }
    }

    private List<String> dealActions(TaskListing task, UUID userId) {
        List<String> actions = new ArrayList<>();
        TaskListing.Status status = task.status();
        boolean working = task.isWorking();
        if (task.customerId().equals(userId)) {
            if (task.isOpen() && !task.applications().isEmpty()) actions.add(CHOOSE);
            if (task.isOpen() && task.hiddenReason() == null) actions.add(INVITE);
            if (task.isOpen()) {
                actions.add(EDIT);
                actions.add(CANCEL);
            }
            if (working) actions.add(EXTEND);
            if (working && deadlinePassed(task)) actions.add(MISSED_DEADLINE);
            if (status == TaskListing.Status.IN_REVIEW) {
                actions.add(ACCEPT);
                actions.add(REWORK);
                actions.add(DISPUTE);
            }
        } else {
            if (task.isOpen() && task.invitations().contains(userId)) {
                actions.add(APPLY);
                actions.add(DECLINE);
            }
            if (task.isOpen() && task.applicationOf(userId) != null) actions.add(WITHDRAW);
            if (working && userId.equals(task.assigneeId())) {
                actions.add(READY);
                actions.add(REFUSE);
            }
            if (status == TaskListing.Status.IN_REVIEW && userId.equals(task.assigneeId())) actions.add(DISPUTE);
        }
        if (taskService.canReview(userId, task)) actions.add(REVIEW);
        return actions;
    }

    private String hint(TaskListing task, UUID userId) {
        boolean customer = task.customerId().equals(userId);
        TaskListing.Status status = task.status();
        if (status == TaskListing.Status.CANCELLED) return "Задание снято с публикации.";
        if (status == TaskListing.Status.COMPLETED) {
            if (!taskService.canReview(userId, task)) return "Задание завершено.";
            return customer ? "Задание завершено. Оставьте отзыв об исполнителе." : "Задание завершено. Оставьте отзыв о заказчике.";
        }
        if (task.isOpen() && task.invitations().contains(userId)) {
            return "Заказчик приглашает вас выполнить это задание. Откликнитесь или откажитесь от приглашения.";
        }
        if (task.isOpen() && !customer) return "Заказчик ещё не выбрал исполнителя.";
        if (task.isOpen() && task.applications().isEmpty()) {
            return "Откликов пока нет. Когда они появятся, выберите исполнителя. Можно и самому пригласить исполнителя.";
        }
        if (task.isOpen()) return "Выберите исполнителя из тех, кто откликнулся.";
        if (!customer && !userId.equals(task.assigneeId())) return "Заказчик выбрал другого исполнителя.";
        if (status == TaskListing.Status.DISPUTED) {
            return "Идёт спор. Его рассматривает модератор, решение придёт в уведомления.";
        }
        if (status == TaskListing.Status.IN_REVIEW) {
            String until = deadlineTitle(task.autoAcceptAt());
            return customer ? "Исполнитель сообщил, что работа готова. Проверьте её и примите или верните на доработку. "
                    + "Если не ответить до " + until + ", работа будет принята автоматически."
                    : "Заказчик проверяет работу. Если он не ответит до " + until + ", работа будет принята автоматически.";
        }
        if (customer && deadlinePassed(task)) {
            return "Срок прошёл. Продлите его или сообщите о срыве срока: спор рассмотрит модератор.";
        }
        if (status == TaskListing.Status.REWORK) {
            return customer ? "Исполнитель исправляет работу и снова отметит, когда она будет готова."
                    : "Заказчик вернул работу на доработку. Когда исправите, снова отметьте, что работа готова.";
        }
        return customer ? "Исполнитель выполняет задание. Его телефон указан выше."
                : "Выполните задание и отметьте, что работа готова. Телефон заказчика указан выше.";
    }

    private void perform(User user, TaskListing task, String action) {
        UUID id = task.id();
        if (action.equals(CHOOSE)) chooseExecutor(user, task);
        if (action.equals(INVITE)) invite(user, task);
        if (action.equals(APPLY)) apply(user, task);
        if (action.equals(MISSED_DEADLINE)) openDispute(user, task, true);
        if (action.equals(DISPUTE)) openDispute(user, task, false);
        if (action.equals(DECLINE)) {
            taskService.declineInvitation(user, id);
            screen.notice("Вы отказались от приглашения в задание «" + task.details().title() + "».");
        }
        if (action.equals(EDIT)) review(user, new Draft(task));
        if (action.equals(CANCEL)) cancel(user, task);
        if (action.equals(EXTEND)) extend(user, task);
        if (action.equals(REVIEW)) leaveReview(user, task);
        if (action.equals(ACCEPT)) {
            taskService.accept(user, id);
            screen.notice("Работа принята, задание завершено.");
        }
        if (action.equals(REWORK)) {
            taskService.returnForRework(user, id);
            screen.notice("Задание возвращено на доработку.");
        }
        if (action.equals(READY)) {
            taskService.markReady(user, id);
            screen.notice("Отмечено: работа готова. Заказчик её проверит.");
        }
        if (action.equals(REFUSE)) {
            taskService.refuse(user, id);
            screen.notice("Вы отказались от задания «" + task.details().title() + "». Оно снова открыто для откликов.");
        }
        if (action.equals(WITHDRAW)) {
            taskService.withdrawApplication(user, id);
            screen.notice("Отклик на задание «" + task.details().title() + "» отозван.");
        }
    }

    private void chooseExecutor(User user, TaskListing task) {
        List<TaskListing.Application> applications = task.applications();
        String[] titles = new String[applications.size()];
        for (int i = 0; i < titles.length; i++) {
            TaskListing.Application application = applications.get(i);
            titles[i] = nameTitle(application.userId()) + " — "
                    + ratingTitle(taskService.performerRating(application.userId())) + " — " + messageTitle(application);
        }
        screen.open(TITLE + " / " + task.details().title() + " — отклики");
        screen.line("Кого выбрать исполнителем? После выбора вы увидите его телефон, а он — ваш.");
        screen.line("");
        int choice = screen.menu("Назад", titles);
        if (choice == 0) return;
        UUID executorId = applications.get(choice - 1).userId();
        taskService.chooseExecutor(user, task.id(), executorId);
        screen.notice("Исполнитель выбран: " + personTitle(executorId) + ". Задание в работе.");
    }

    private void invite(User user, TaskListing task) {
        List<Candidate> candidates = taskService.findCandidates(user, task.id());
        screen.open(TITLE + " / " + task.details().title() + " — приглашение");
        screen.line("В списке те, у кого есть нужные навыки и рейтинг не ниже порога.");
        screen.line("Кто уже приглашён или откликнулся, сюда не попадает.");
        screen.line("");
        if (candidates.isEmpty()) {
            screen.line("Подходящих исполнителей пока нет.");
            screen.pause();
            return;
        }
        screen.line("Кого пригласить? Он получит уведомление и сможет откликнуться.");
        screen.line("");
        String[] titles = new String[candidates.size()];
        for (int i = 0; i < titles.length; i++) {
            Candidate candidate = candidates.get(i);
            titles[i] = candidate.user().name() + " — " + ratingTitle(candidate.rating()) + " — "
                    + skillSetTitle(candidate.skills());
        }
        int choice = screen.menu("Назад", titles);
        if (choice == 0) return;
        User invited = candidates.get(choice - 1).user();
        taskService.invite(user, task.id(), invited.id());
        screen.notice("Приглашение отправлено: " + invited.name() + ".");
    }

    private void openDispute(User user, TaskListing task, boolean missedDeadline) {
        screen.open(TITLE + " / " + task.details().title() + " — спор");
        if (missedDeadline) {
            screen.line("Что случилось со сроком? Обращение рассмотрит модератор.");
            screen.line("Например: срок прошёл, исполнитель не выходит на связь");
        } else {
            screen.line("В чём спор? Его рассмотрит модератор.");
            screen.line("Например: работа сделана не полностью");
        }
        String reason = screen.ask(null, line -> {
            if (line.isEmpty()) throw new IllegalArgumentException("Опишите, что случилось.");
            return line;
        });
        if (reason == null) return;
        if (missedDeadline) {
            taskService.reportMissedDeadline(user, task.id(), reason);
        } else {
            taskService.openDispute(user, task.id(), reason);
        }
        screen.notice("Спор открыт. Модератор рассмотрит его, решение придёт в уведомления.");
    }

    private void cancel(User user, TaskListing task) {
        screen.open(TITLE + " / " + task.details().title());
        screen.line("Снять задание с публикации? Оно пропадёт из каталога, откликнуться на него будет нельзя.");
        screen.line("");
        if (screen.menu("Не снимать", "Снять с публикации") == 0) return;
        taskService.cancel(user, task.id());
        screen.notice("Задание снято с публикации.");
    }

    private void extend(User user, TaskListing task) {
        Draft draft = new Draft();
        draft.form = TITLE + " / " + task.details().title() + " — ";
        if (!askDeadline(draft, "новый срок")) return;
        taskService.extendDeadline(user, task.id(), draft.deadline);
        screen.notice("Срок продлён: до " + deadlineTitle(draft.deadline) + ".");
    }

    private void leaveReview(User user, TaskListing task) {
        screen.open(TITLE + " / Отзыв");
        screen.line("Как прошло задание «" + task.details().title() + "»? Поставьте оценку от 1 до 5.");
        screen.line("");
        int stars = screen.menu("Назад", "Очень плохо", "Плохо", "Нормально", "Хорошо", "Отлично");
        if (stars == 0) return;
        screen.open(TITLE + " / Отзыв");
        screen.line("Напишите пару слов о том, как всё прошло.");
        String comment = screen.ask("без комментария", line -> line);
        if (comment == null) return;
        taskService.leaveReview(user, task.id(), stars, comment);
        screen.notice("Спасибо, отзыв сохранён.");
    }

    private String workTitle(TaskListing task, UUID userId) {
        if (userId.equals(task.assigneeId())) return "вы исполнитель";
        if (task.assigneeId() != null) return "выбран другой исполнитель";
        if (task.invitations().contains(userId)) return "вас пригласили";
        return "ваш отклик";
    }

    private boolean deadlinePassed(TaskListing task) {
        return task.details().deadlineAt().isBefore(OffsetDateTime.now());
    }

    private String namesTitle(List<UUID> userIds) {
        List<String> names = new ArrayList<>();
        for (UUID userId : userIds) {
            names.add(nameTitle(userId));
        }
        return String.join(", ", names);
    }

    private String skillSetTitle(Set<SkillTag> skills) {
        List<String> titles = new ArrayList<>();
        for (SkillTag tag : SkillTag.values()) {
            if (skills.contains(tag)) titles.add(tag.displayName());
        }
        if (titles.isEmpty()) return "навыки не указаны";
        return String.join(", ", titles);
    }

    private String messageTitle(TaskListing.Application application) {
        if (application.message().isEmpty()) return "без сообщения";
        return "«" + application.message() + "»";
    }

    private String ratingTitle(BigDecimal rating) {
        if (rating == null) return "нет оценок";
        return "рейтинг " + rating;
    }

    private String applicationsTitle(int count) {
        if (count % 10 == 1 && count % 100 != 11) return count + " отклик";
        if (count % 10 >= 2 && count % 10 <= 4 && (count % 100 < 12 || count % 100 > 14)) return count + " отклика";
        return count + " откликов";
    }

    private TaskListing.Details toDetails(Draft draft) {
        return new TaskListing.Details(draft.title, draft.description, draft.category, draft.deadline,
                draft.room, draft.skills, draft.minRating, draft.rewardKind, draft.price, draft.barterDescription);
    }

    private OffsetDateTime toDeadline(String line) {
        String date = line;
        String time = "23:59";
        if (line.contains(" ")) {
            date = line.substring(0, line.indexOf(' '));
            time = line.substring(line.indexOf(' ') + 1);
        }
        if (date.length() <= 5) {
            date = date + "." + LocalDate.now().getYear();
        }
        try {
            return toOffset(LocalDateTime.parse(date + " " + time, INPUT_FORMAT));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private OffsetDateTime toOffset(LocalDateTime dateTime) {
        return dateTime.atZone(ZoneId.systemDefault()).toOffsetDateTime();
    }

    private List<String> toSkills(String line) {
        SkillTag[] tags = SkillTag.values();
        List<String> skills = new ArrayList<>();
        for (String part : line.split(" ")) {
            if (part.isEmpty()) continue;
            int number = toInt(part);
            if (number < 1 || number > tags.length) {
                throw new IllegalArgumentException("Нужны номера из списка через пробел. Например: 1 4");
            }
            skills.add(tags[number - 1].name());
        }
        return taskService.validateSkills(skills);
    }

    private int toInt(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String skillTitles(List<String> skills) {
        List<String> titles = new ArrayList<>();
        for (String skill : skills) {
            titles.add(SkillTag.valueOf(skill).displayName());
        }
        return String.join(", ", titles);
    }

    private String statusTitle(TaskListing.Status status) {
        return switch (status) {
            case OPEN -> "Открыто";
            case REOPENED -> "Открыто снова";
            case IN_PROGRESS -> "В работе";
            case IN_REVIEW -> "На проверке";
            case REWORK -> "На доработке";
            case DISPUTED -> "Спор";
            case COMPLETED -> "Завершено";
            case CANCELLED -> "Отменено";
        };
    }

    private String rewardTitle(TaskListing.RewardKind rewardKind, BigDecimal price, String barterDescription) {
        if (rewardKind == TaskListing.RewardKind.FREE) return "бесплатно";
        if (rewardKind == TaskListing.RewardKind.BARTER) {
            if (barterDescription == null || barterDescription.isBlank()) return "бартер";
            return "бартер: " + barterDescription;
        }
        if (price == null) return "оплата, цена договорная";
        return "оплата " + price.intValue() + " руб.";
    }

    private static class Search {
        String word;
        String category;
        TaskListing.RewardKind reward;
    }

    private static class Draft {
        String form = FORM;
        UUID taskId;
        String title;
        String description;
        String category;
        OffsetDateTime deadline;
        TaskListing.RewardKind rewardKind;
        BigDecimal price;
        String barterDescription = "";
        String room = "";
        List<String> skills = List.of();
        BigDecimal minRating;

        Draft() {
        }

        Draft(TaskListing task) {
            TaskListing.Details details = task.details();
            form = EDIT_FORM;
            taskId = task.id();
            title = details.title();
            description = details.description();
            category = details.category();
            deadline = details.deadlineAt();
            rewardKind = details.rewardKind();
            price = details.price();
            barterDescription = details.barterDescription() == null ? "" : details.barterDescription();
            room = details.room() == null ? "" : details.room();
            skills = details.requiredSkills();
            minRating = details.minRating();
        }
    }
}
