package phystechsreda.controller.moderation;

import java.time.ZoneId;
import java.util.List;
import phystechsreda.controller.common.Dates;
import phystechsreda.controller.common.Screen;
import phystechsreda.controller.common.Section;
import phystechsreda.controller.goods.GoodsController;
import phystechsreda.model.auth.User;
import phystechsreda.model.moderation.Complaint;
import phystechsreda.model.moderation.ModeratedListing;
import phystechsreda.service.moderation.ModerationService;

public class ModerationController implements Section {
    private static final String TITLE = "Модерация";

    private final ModerationService moderation;
    private final GoodsController goods;
    private final TaskDisputesController taskDisputes;
    private final Screen screen;

    public ModerationController(ModerationService moderation, GoodsController goods,
                                TaskDisputesController taskDisputes, Screen screen) {
        if (moderation == null) throw new NullPointerException("Принят null в качестве сервиса модерации!");
        if (screen == null) throw new NullPointerException("Принят null в качестве экрана!");
        this.moderation = moderation;
        this.goods = goods;
        this.taskDisputes = taskDisputes;
        this.screen = screen;
    }

    @Override
    public void open(User user) {
        while (true) {
            screen.open(TITLE);
            int choice = screen.menu("Назад", "Жалобы", "Скрытые объявления", "Пользователи", "Споры в барахолке",
                    "Споры по заданиям");
            if (choice == 0) return;
            try {
                if (choice == 1) showComplaints(user);
                if (choice == 2) showHidden(user);
                if (choice == 3) findUser(user);
                if (choice == 4) showGoodsDisputes(user);
                if (choice == 5) taskDisputes.open(user);
            } catch (IllegalArgumentException | IllegalStateException e) {
                screen.notice(e.getMessage());
            }
        }
    }

    private void showComplaints(User moderator) {
        while (true) {
            List<Complaint> complaints = moderation.findOpenComplaints(moderator.id());
            screen.open(TITLE + " / Жалобы");
            if (complaints.isEmpty()) {
                screen.line("Новых жалоб нет.");
                screen.pause();
                return;
            }
            String[] titles = new String[complaints.size()];
            for (int i = 0; i < titles.length; i++) {
                Complaint complaint = complaints.get(i);
                titles[i] = listingTitle(complaint) + " — " + complaint.reason();
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            showComplaint(moderator, complaints.get(choice - 1));
        }
    }

    private void showComplaint(User moderator, Complaint complaint) {
        ModeratedListing listing = moderation.findListing(complaint.kind(), complaint.listingId());
        User author = moderation.findUser(listing.authorId());
        User complainant = moderation.findUser(complaint.authorId());
        screen.open(TITLE + " / Жалоба");
        screen.row("Объявление", listing.kind().title() + " «" + listing.title() + "»");
        screen.row("Описание", listing.description());
        screen.row("Автор", author.name() + ", " + author.email());
        screen.row("Жалоба", complaint.reason());
        screen.row("Пожаловался", complainant.name() + ", " + complainant.email());
        screen.row("Когда", Dates.show(complaint.createdAt().atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()));
        if (listing.hiddenReason() != null) {
            screen.row("Сейчас", "скрыто: " + listing.hiddenReason());
        }
        screen.line("");
        int choice = screen.menu("Назад", "Скрыть объявление", "Заблокировать автора", "Отклонить жалобу");
        if (choice == 0) return;
        if (choice == 3) {
            moderation.closeComplaints(moderator.id(), listing.id(), "Жалоба отклонена");
            screen.notice("Жалоба отклонена.");
            return;
        }
        String reason = askReason(choice == 1 ? "Почему объявление нужно скрыть? Причину увидит автор."
                : "За что блокируете автора? Причину он увидит при входе.");
        if (reason == null) return;
        if (choice == 1) {
            moderation.hide(moderator.id(), listing.kind(), listing.id(), reason);
            screen.notice("Объявление скрыто, жалобы на него закрыты.");
        } else {
            moderation.block(moderator.id(), author.id(), reason);
            moderation.closeComplaints(moderator.id(), listing.id(), "Автор заблокирован: " + reason);
            screen.notice("Автор заблокирован, его объявления пропали из каталогов.");
        }
    }

    private void showHidden(User moderator) {
        while (true) {
            List<ModeratedListing> hidden = moderation.findHidden(moderator.id());
            screen.open(TITLE + " / Скрытые объявления");
            if (hidden.isEmpty()) {
                screen.line("Скрытых объявлений нет.");
                screen.pause();
                return;
            }
            String[] titles = new String[hidden.size()];
            for (int i = 0; i < titles.length; i++) {
                ModeratedListing listing = hidden.get(i);
                titles[i] = listing.kind().title() + " «" + listing.title() + "» — " + listing.hiddenReason();
            }
            int choice = screen.menu("Назад", titles);
            if (choice == 0) return;
            ModeratedListing listing = hidden.get(choice - 1);
            User author = moderation.findUser(listing.authorId());
            screen.open(TITLE + " / Скрытое объявление");
            screen.row("Объявление", listing.kind().title() + " «" + listing.title() + "»");
            screen.row("Описание", listing.description());
            screen.row("Автор", author.name() + ", " + author.email());
            screen.row("Причина", listing.hiddenReason());
            screen.line("");
            if (screen.menu("Назад", "Вернуть в каталог") == 1) {
                moderation.restore(moderator.id(), listing.kind(), listing.id());
                screen.notice("Объявление снова в каталоге.");
            }
        }
    }

    private void findUser(User moderator) {
        screen.open(TITLE + " / Пользователи");
        screen.line("Введите почту пользователя.");
        screen.line("Например: user03@phystech.edu");
        String email = screen.ask(null, line -> line);
        if (email == null) return;
        User target = moderation.findUser(moderator.id(), email);
        while (true) {
            screen.open(TITLE + " / " + target.name());
            screen.row("Почта", target.email());
            screen.row("Телефон", target.phone());
            screen.row("Роль", target.moderator() ? "модератор" : "пользователь");
            screen.row("Статус", target.blocked() ? "заблокирован: " + target.blockReason() : "активен");
            screen.line("");
            int choice = screen.menu("Назад", target.blocked() ? "Разблокировать" : "Заблокировать");
            if (choice == 0) return;
            if (target.blocked()) {
                moderation.unblock(moderator.id(), target.id());
                screen.notice("Пользователь разблокирован.");
            } else {
                String reason = askReason("За что блокируете пользователя? Причину он увидит при входе.");
                if (reason == null) continue;
                moderation.block(moderator.id(), target.id(), reason);
                screen.notice("Пользователь заблокирован.");
            }
            target = moderation.findUser(target.id());
        }
    }

    private void showGoodsDisputes(User moderator) {
        if (goods == null) {
            screen.notice("Барахолка недоступна: нужна запущенная и обновлённая база данных.");
            return;
        }
        goods.disputes(moderator);
    }

    private String listingTitle(Complaint complaint) {
        try {
            ModeratedListing listing = moderation.findListing(complaint.kind(), complaint.listingId());
            return complaint.kind().title() + " «" + listing.title() + "»";
        } catch (IllegalArgumentException | IllegalStateException e) {
            return complaint.kind().title() + " (не найдено)";
        }
    }

    private String askReason(String question) {
        screen.open(TITLE);
        screen.line(question);
        screen.line("Например: запрещённая вещь или обман");
        return screen.ask(null, line -> {
            if (line.isEmpty()) throw new IllegalArgumentException("Причина не может быть пустой.");
            return line;
        });
    }
}
