package phystechsreda.controller.moderation;

import java.util.UUID;
import phystechsreda.controller.common.Screen;
import phystechsreda.model.auth.User;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.service.moderation.ModerationService;

public class ModerationActions {
    private final ModerationService moderation;
    private final Screen screen;

    public ModerationActions(ModerationService moderation, Screen screen) {
        if (moderation == null) throw new NullPointerException("Принят null в качестве сервиса модерации!");
        if (screen == null) throw new NullPointerException("Принят null в качестве экрана!");
        this.moderation = moderation;
        this.screen = screen;
    }

    public String title(User user) {
        return user.moderator() ? "Скрыть объявление" : "Пожаловаться";
    }

    public void perform(User user, ListingKind kind, UUID listingId, String screenTitle) {
        screen.open(screenTitle);
        if (user.moderator()) {
            screen.line("Почему объявление нужно скрыть? Причину увидит автор.");
        } else {
            screen.line("Что не так с объявлением? Жалобу рассмотрит модератор.");
        }
        screen.line("Например: запрещённая вещь или обман");
        String reason = screen.ask(null, line -> line);
        if (reason == null) return;
        try {
            if (user.moderator()) {
                moderation.hide(user.id(), kind, listingId, reason);
                screen.notice("Объявление скрыто из каталога.");
            } else {
                moderation.complain(user.id(), kind, listingId, reason);
                screen.notice("Жалоба отправлена модератору.");
            }
        } catch (IllegalArgumentException | IllegalStateException e) {
            screen.notice(e.getMessage());
        }
    }
}
