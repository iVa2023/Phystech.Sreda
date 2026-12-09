package phystechsreda.service.moderation;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import phystechsreda.model.auth.User;
import phystechsreda.model.events.EventListing;
import phystechsreda.model.goods.Marketplace.Item;
import phystechsreda.model.moderation.Complaint;
import phystechsreda.model.moderation.ListingKind;
import phystechsreda.model.moderation.ModeratedListing;
import phystechsreda.model.tasks.TaskListing;
import phystechsreda.repository.auth.UserRepository;
import phystechsreda.repository.common.ListingRepository;
import phystechsreda.repository.goods.MarketplaceRepository;
import phystechsreda.repository.moderation.ComplaintRepository;
import phystechsreda.service.goods.GoodsService;
import phystechsreda.service.notifications.NotificationService;

public class DefaultModerationService implements ModerationService {
    private static final int MAX_REASON_LENGTH = 500;

    private final ComplaintRepository complaints;
    private final UserRepository users;
    private final ListingRepository<TaskListing, TaskListing.Details> tasks;
    private final ListingRepository<EventListing, EventListing.Details> events;
    private final MarketplaceRepository marketplace;
    private final NotificationService notifications;

    public DefaultModerationService(ComplaintRepository complaints, UserRepository users,
                                    ListingRepository<TaskListing, TaskListing.Details> tasks,
                                    ListingRepository<EventListing, EventListing.Details> events,
                                    MarketplaceRepository marketplace, NotificationService notifications) {
        if (complaints == null || users == null || tasks == null || events == null || notifications == null) {
            throw new IllegalArgumentException("Dependencies cannot be null");
        }
        this.complaints = complaints;
        this.users = users;
        this.tasks = tasks;
        this.events = events;
        this.marketplace = marketplace;
        this.notifications = notifications;
    }

    @Override
    public void complain(UUID authorId, ListingKind kind, UUID listingId, String reason) {
        String text = checkReason(reason, "Опишите, что не так с объявлением.");
        ModeratedListing listing = findListing(kind, listingId);
        if (listing.authorId().equals(authorId)) {
            throw new IllegalStateException("Нельзя пожаловаться на своё объявление.");
        }
        for (Complaint complaint : complaints.findOpen()) {
            if (complaint.listingId().equals(listingId) && complaint.authorId().equals(authorId)) {
                throw new IllegalStateException("Вы уже пожаловались на это объявление. Модератор скоро её рассмотрит.");
            }
        }
        complaints.save(new Complaint(UUID.randomUUID(), kind, listingId, authorId, text, OffsetDateTime.now()));
    }

    @Override
    public List<Complaint> findOpenComplaints(UUID moderatorId) {
        requireModerator(moderatorId);
        return complaints.findOpen();
    }

    @Override
    public ModeratedListing findListing(ListingKind kind, UUID listingId) {
        if (kind == ListingKind.TASK) {
            TaskListing task = tasks.findById(listingId)
                    .orElseThrow(() -> new IllegalArgumentException("Задание не найдено."));
            return new ModeratedListing(kind, listingId, task.details().title(), task.details().description(),
                    task.customerId(), task.hiddenReason());
        }
        if (kind == ListingKind.EVENT) {
            EventListing event = events.findById(listingId)
                    .orElseThrow(() -> new IllegalArgumentException("Событие не найдено."));
            return new ModeratedListing(kind, listingId, event.details().title(), event.details().description(),
                    event.organizerId(), event.hiddenReason());
        }
        requireMarketplace();
        return marketplace.transact(market -> {
            Item item = market.items.get(listingId);
            if (item == null) {
                throw new IllegalArgumentException("Вещь не найдена.");
            }
            return toListing(item);
        });
    }

    @Override
    public void hide(UUID moderatorId, ListingKind kind, UUID listingId, String reason) {
        requireModerator(moderatorId);
        String text = checkReason(reason, "Укажите причину: её увидит автор объявления.");
        ModeratedListing listing = findListing(kind, listingId);
        if (listing.hiddenReason() != null) {
            throw new IllegalStateException("Объявление уже скрыто.");
        }
        if (kind == ListingKind.TASK) tasks.hide(listingId, text);
        if (kind == ListingKind.EVENT) events.hide(listingId, text);
        if (kind == ListingKind.GOOD) moderateItem(moderatorId, listingId, true, text);
        notifications.notify(listing.authorId(), name(listing) + ": модератор скрыл объявление. Причина: " + text);
        closeComplaints(moderatorId, listingId, "Объявление скрыто: " + text);
    }

    @Override
    public void restore(UUID moderatorId, ListingKind kind, UUID listingId) {
        requireModerator(moderatorId);
        ModeratedListing listing = findListing(kind, listingId);
        if (listing.hiddenReason() == null) {
            throw new IllegalStateException("Объявление не скрыто.");
        }
        if (kind == ListingKind.TASK) tasks.restore(listingId);
        if (kind == ListingKind.EVENT) events.restore(listingId);
        if (kind == ListingKind.GOOD) moderateItem(moderatorId, listingId, false, "Объявление снова в каталоге.");
        notifications.notify(listing.authorId(), name(listing) + ": модератор вернул объявление в каталог");
    }

    @Override
    public void closeComplaints(UUID moderatorId, UUID listingId, String resolution) {
        requireModerator(moderatorId);
        List<Complaint> open = new ArrayList<>();
        for (Complaint complaint : complaints.findOpen()) {
            if (complaint.listingId().equals(listingId)) open.add(complaint);
        }
        if (open.isEmpty()) return;
        String name = name(findListing(open.getFirst().kind(), listingId));
        complaints.resolve(listingId, moderatorId, resolution);
        for (Complaint complaint : open) {
            notifications.notify(complaint.authorId(), name + ": ваша жалоба рассмотрена. " + resolution);
        }
    }

    @Override
    public List<ModeratedListing> findHidden(UUID moderatorId) {
        requireModerator(moderatorId);
        List<ModeratedListing> hidden = new ArrayList<>();
        for (TaskListing task : tasks.findHidden()) {
            hidden.add(new ModeratedListing(ListingKind.TASK, task.id(), task.details().title(),
                    task.details().description(), task.customerId(), task.hiddenReason()));
        }
        for (EventListing event : events.findHidden()) {
            hidden.add(new ModeratedListing(ListingKind.EVENT, event.id(), event.details().title(),
                    event.details().description(), event.organizerId(), event.hiddenReason()));
        }
        if (marketplace != null) {
            hidden.addAll(marketplace.transact(market -> {
                List<ModeratedListing> items = new ArrayList<>();
                for (Item item : market.items.values()) {
                    if (item.moderatorHidden && !item.removed) items.add(toListing(item));
                }
                return items;
            }));
        }
        return hidden;
    }

    @Override
    public User findUser(UUID moderatorId, String email) {
        requireModerator(moderatorId);
        String normalized = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        return users.findByEmail(normalized)
                .orElseThrow(() -> new IllegalArgumentException("Пользователь с такой почтой не найден."))
                .user();
    }

    @Override
    public User findUser(UUID userId) {
        return users.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Пользователь не найден."))
                .user();
    }

    @Override
    public void block(UUID moderatorId, UUID userId, String reason) {
        requireModerator(moderatorId);
        String text = checkReason(reason, "Укажите причину блокировки.");
        User target = findUser(userId);
        if (target.id().equals(moderatorId)) {
            throw new IllegalStateException("Нельзя заблокировать самого себя.");
        }
        if (target.moderator()) {
            throw new IllegalStateException("Нельзя заблокировать модератора.");
        }
        if (target.blocked()) {
            throw new IllegalStateException("Пользователь уже заблокирован.");
        }
        users.block(userId, moderatorId, text);
    }

    @Override
    public void unblock(UUID moderatorId, UUID userId) {
        requireModerator(moderatorId);
        if (!findUser(userId).blocked()) {
            throw new IllegalStateException("Пользователь не заблокирован.");
        }
        users.unblock(userId);
        notifications.notify(userId, "Модератор разблокировал ваш аккаунт");
    }

    private void moderateItem(UUID moderatorId, UUID itemId, boolean hide, String reason) {
        requireMarketplace();
        marketplace.transact(market -> {
            new GoodsService(market, moderatorId, true, true, true, Clock.systemDefaultZone())
                    .moderate(itemId, hide, reason);
            return null;
        });
    }

    private String name(ModeratedListing listing) {
        return listing.kind().title() + " «" + listing.title() + "»";
    }

    private ModeratedListing toListing(Item item) {
        String reason = null;
        if (item.moderatorHidden) {
            reason = item.hiddenReason == null ? "без причины" : item.hiddenReason;
        }
        return new ModeratedListing(ListingKind.GOOD, item.id, item.card.title(), item.card.description(),
                item.owner, reason);
    }

    private void requireModerator(UUID userId) {
        if (userId == null || users.findById(userId).isEmpty() || !findUser(userId).moderator()) {
            throw new IllegalStateException("Действие доступно только модератору.");
        }
    }

    private void requireMarketplace() {
        if (marketplace == null) {
            throw new IllegalStateException("Барахолка недоступна: нужна запущенная база данных.");
        }
    }

    private String checkReason(String reason, String emptyMessage) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException(emptyMessage);
        }
        if (reason.strip().length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("Слишком длинно: до " + MAX_REASON_LENGTH + " символов.");
        }
        return reason.strip();
    }
}
