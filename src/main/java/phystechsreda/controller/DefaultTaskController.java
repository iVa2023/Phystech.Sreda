package phystechsreda.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import phystechsreda.model.SkillTag;
import phystechsreda.model.TaskCategory;
import phystechsreda.model.TaskListing;
import phystechsreda.model.User;
import phystechsreda.service.TaskService;

public class DefaultTaskController implements TaskController {
    private static final String FORM = "Задания / Новое задание — ";
    private static final DateTimeFormatter INPUT_FORMAT = DateTimeFormatter.ofPattern("d.M.yyyy H:mm");
    private static final DateTimeFormatter OUTPUT_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final TaskService taskService;
    private final Section catalog;
    private final Screen screen;

    public DefaultTaskController(TaskService taskService, Section catalog, Screen screen) {
        if (taskService == null) throw new NullPointerException("Принят null в качестве сервиса заданий!");
        if (catalog == null) throw new NullPointerException("Принят null в качестве каталога заданий!");
        if (screen == null) throw new NullPointerException("Принят null в качестве экрана!");
        this.taskService = taskService;
        this.catalog = catalog;
        this.screen = screen;
    }

    @Override
    public void open(User user) {
        while (true) {
            screen.open("Задания");
            int choice = screen.menu("Назад",
                    "Опубликовать задание",
                    "Мои задания",
                    "Каталог заданий: поиск, изменение, снятие");
            if (choice == 0) return;
            try {
                if (choice == 1) publish(user);
                if (choice == 2) showMyTasks(user);
                if (choice == 3) catalog.open(user);
            } catch (IllegalStateException e) {
                screen.notice(e.getMessage());
            }
        }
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
        while (true) {
            screen.open(FORM + "проверка");
            screen.line("Проверьте задание. Чтобы изменить строку, введите её номер.");
            screen.line("");
            screen.row("1  Название", draft.title);
            screen.row("2  Описание", draft.description);
            screen.row("3  Категория", draft.category);
            screen.row("4  Срок", "до " + draft.deadline.format(OUTPUT_FORMAT));
            screen.row("5  Вознаграждение", rewardTitle(draft.rewardKind, draft.price, draft.barterDescription));
            screen.row("6  Комната", draft.room.isEmpty() ? "не указана" : draft.room);
            screen.row("7  Нужные навыки", draft.skills.isEmpty() ? "подойдёт любой исполнитель" : skillTitles(draft.skills));
            screen.row("8  Рейтинг исполнителя", draft.minRating == null ? "подойдёт любой" : "не ниже " + draft.minRating);
            screen.line("");
            screen.line("  9  Опубликовать задание");
            screen.line("  0  Выйти без публикации");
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
                        taskService.publish(user, toDetails(draft));
                        screen.notice("Готово: задание «" + draft.title + "» опубликовано.");
                        return;
                    } catch (IllegalArgumentException e) {
                        screen.notice(e.getMessage());
                    }
                }
                default -> {
                    screen.notice("Задание не опубликовано.");
                    return;
                }
            }
        }
    }

    private boolean askTitle(Draft draft, String step) {
        screen.open(FORM + step);
        screen.line("Как назвать задание?");
        screen.line("Коротко и по делу. Например: Помочь с лабораторной по Java");
        String title = screen.ask(null, taskService::validateTitle);
        if (title == null) return false;
        draft.title = title;
        return true;
    }

    private boolean askDescription(Draft draft, String step) {
        screen.open(FORM + step);
        screen.line("Что нужно сделать?");
        screen.line("Опишите подробнее: что именно, где, сколько времени займёт.");
        String description = screen.ask(null, taskService::validateDescription);
        if (description == null) return false;
        draft.description = description;
        return true;
    }

    private boolean askCategory(Draft draft, String step) {
        screen.open(FORM + step);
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
            screen.open(FORM + step);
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
            screen.open(FORM + step);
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
            screen.open(FORM + step);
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
                screen.open(FORM + step);
                screen.line("Сколько платите, в рублях?");
                screen.line("Например: 300");
                price = screen.ask(null, line -> taskService.validatePrice(BigDecimal.valueOf(toInt(line))));
                if (price == null) continue;
            }
            if (choice == 3) {
                screen.open(FORM + step);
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
        screen.open(FORM + "изменение");
        screen.line("В какой комнате нужна помощь?");
        screen.line("Например: 6-412");
        String room = screen.ask("не указывать", line -> line);
        if (room != null) draft.room = room;
    }

    private void askSkills(Draft draft) {
        screen.open(FORM + "изменение");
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
        screen.open(FORM + "изменение");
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
        List<TaskListing> tasks = taskService.findByCustomer(user.id());
        screen.open("Задания / Мои задания");
        if (tasks.isEmpty()) {
            screen.line("У вас пока нет заданий.");
        }
        for (TaskListing task : tasks) {
            TaskListing.Details details = task.details();
            String deadline = details.deadlineAt().atZoneSameInstant(ZoneId.systemDefault()).format(OUTPUT_FORMAT);
            screen.line(details.title());
            screen.line("  " + statusTitle(task.status()) + " | " + details.category() + " | "
                    + rewardTitle(details.rewardKind(), details.price(), details.barterDescription())
                    + " | до " + deadline);
            screen.line("  ID: " + task.id());
        }
        screen.pause();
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

    private static class Draft {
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
    }
}
