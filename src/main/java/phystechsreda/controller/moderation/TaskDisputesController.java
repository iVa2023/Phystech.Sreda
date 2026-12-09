package phystechsreda.controller.moderation;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import phystechsreda.controller.common.Dates;
import phystechsreda.controller.common.Screen;
import phystechsreda.model.auth.User;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.service.moderation.ModerationService;
import phystechsreda.service.tasks.TaskService;

public class TaskDisputesController {
    private static final String TITLE = "Модерация / Споры по заданиям";
    private static final String DISPUTE = "Модерация / Спор по заданию";

    private final TaskService tasks;
    private final ModerationService moderation;
    private final Screen screen;

    public TaskDisputesController(TaskService tasks, ModerationService moderation, Screen screen) {
        if (tasks == null) throw new NullPointerException("Принят null в качестве сервиса заданий!");
        if (moderation == null) throw new NullPointerException("Принят null в качестве сервиса модерации!");
        if (screen == null) throw new NullPointerException("Принят null в качестве экрана!");
        this.tasks = tasks;
        this.moderation = moderation;
        this.screen = screen;
    }

    public void open(User moderator) {
        while (true) {
            List<TaskListing> disputes = tasks.findDisputes(moderator);
            screen.open(TITLE);
            if (disputes.isEmpty()) {
                screen.line("Открытых споров нет.");
                screen.pause();
                return;
            }
            String[] titles = new String[disputes.size()];
            for (int i = 0; i < titles.length; i++) {
                TaskListing task = disputes.get(i);
                titles[i] = task.details().title() + " — открыл " + sideTitle(task) + " — " + task.dispute().reason();
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            showDispute(moderator, disputes.get(choice - 1));
        }
    }

    private void showDispute(User moderator, TaskListing task) {
        while (true) {
            screen.open(DISPUTE);
            screen.row("Задание", "«" + task.details().title() + "»");
            screen.row("Описание", task.details().description());
            screen.row("Срок", "до " + Dates.show(task.details().deadlineAt()
                    .atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()));
            screen.row("Заказчик", personTitle(task.customerId()));
            screen.row("Исполнитель", personTitle(task.assigneeId()));
            screen.row("Спор открыл", sideTitle(task));
            screen.row("Причина", task.dispute().reason());
            screen.line("");
            int choice = screen.menu("Назад", "Засчитать выполнение", "Вернуть в работу", "Отменить задание",
                    "Заблокировать заказчика", "Заблокировать исполнителя");
            if (choice == 0) return;
            try {
                if (decide(moderator, task, choice)) return;
            } catch (IllegalArgumentException | IllegalStateException e) {
                screen.notice(e.getMessage());
            }
        }
    }

    private boolean decide(User moderator, TaskListing task, int choice) {
        if (choice == 1) {
            tasks.decideDispute(moderator, task.id(), TaskListing.Status.COMPLETED, null);
            screen.notice("Выполнение засчитано, задание завершено. Участники получили уведомления.");
            return true;
        }
        if (choice == 2) {
            return returnToWork(moderator, task);
        }
        if (choice == 3) {
            tasks.decideDispute(moderator, task.id(), TaskListing.Status.CANCELLED, null);
            screen.notice("Задание отменено. Участники получили уведомления.");
            return true;
        }
        UUID target = choice == 4 ? task.customerId() : task.assigneeId();
        screen.open(DISPUTE);
        screen.line("За что блокируете пользователя? Причину он увидит при входе.");
        screen.line("Например: сорвал срок и не выходит на связь");
        String reason = screen.ask(null, line -> {
            if (line.isEmpty()) throw new IllegalArgumentException("Причина не может быть пустой.");
            return line;
        });
        if (reason == null) return false;
        moderation.block(moderator.id(), target, reason);
        screen.notice("Пользователь заблокирован. Теперь примите решение по спору.");
        return false;
    }

    private boolean returnToWork(User moderator, TaskListing task) {
        screen.open(DISPUTE);
        screen.line("Какой срок дать исполнителю?");
        screen.line("");
        int choice = screen.menu("Назад", "Оставить прежний срок", "Через три дня", "Через неделю");
        if (choice == 0) return false;
        OffsetDateTime deadline = null;
        if (choice == 2) deadline = endOfDay(3);
        if (choice == 3) deadline = endOfDay(7);
        tasks.decideDispute(moderator, task.id(), TaskListing.Status.IN_PROGRESS, deadline);
        screen.notice("Задание возвращено в работу. Участники получили уведомления.");
        return true;
    }

    private OffsetDateTime endOfDay(int days) {
        return LocalDate.now().plusDays(days).atTime(23, 59).atZone(ZoneId.systemDefault()).toOffsetDateTime();
    }

    private String sideTitle(TaskListing task) {
        return task.dispute().openedBy().equals(task.customerId()) ? "заказчик" : "исполнитель";
    }

    private String personTitle(UUID userId) {
        User user = moderation.findUser(userId);
        String title = user.name() + ", " + user.email();
        if (user.blocked()) title = title + " — заблокирован";
        return title;
    }
}
