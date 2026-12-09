package phystechsreda.repository.common;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

public abstract class InMemoryListingRepository<T, D> implements ListingRepository<T, D> {
    protected final Map<UUID, T> entries = new HashMap<>();
    private final Comparator<T> newestFirst = Comparator
            .comparing(this::createdAtOf)
            .thenComparing(this::idOf)
            .reversed();

    @Override
    public synchronized T create(UUID authorId, D details) {
        Objects.requireNonNull(authorId, "authorId is null");
        Objects.requireNonNull(details, "details is null");
        T created = newEntry(UUID.randomUUID(), authorId, details, OffsetDateTime.now());
        entries.put(idOf(created), created);
        return created;
    }

    @Override
    public synchronized Optional<T> findById(UUID id) {
        Objects.requireNonNull(id, "id is null");
        return Optional.ofNullable(entries.get(id));
    }

    @Override
    public synchronized List<T> findByAuthor(UUID authorId) {
        Objects.requireNonNull(authorId, "authorId is null");
        return entries.values().stream()
                .filter(entry -> authorOf(entry).equals(authorId))
                .sorted(newestFirst)
                .toList();
    }

    @Override
    public synchronized List<T> findVisible(int limit, int offset) {
        if (limit <= 0 || offset < 0) {
            throw new IllegalArgumentException("limit must be positive and offset non-negative");
        }
        return entries.values().stream()
                .filter(this::isVisible)
                .sorted(newestFirst)
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public synchronized Optional<T> update(UUID id, UUID authorId, D details) {
        Objects.requireNonNull(id, "id is null");
        Objects.requireNonNull(authorId, "authorId is null");
        Objects.requireNonNull(details, "details is null");
        T existing = entries.get(id);
        if (existing == null || !authorOf(existing).equals(authorId) || !isEditable(existing)) {
            return Optional.empty();
        }
        T updated = withDetails(existing, details);
        entries.put(id, updated);
        return Optional.of(updated);
    }

    @Override
    public synchronized boolean withdraw(UUID id, UUID authorId) {
        return transition(id, authorId, this::isEditable, this::withdrawn);
    }

    @Override
    public synchronized List<T> findHidden() {
        return entries.values().stream()
                .filter(entry -> hiddenReasonOf(entry) != null)
                .sorted(newestFirst)
                .toList();
    }

    @Override
    public synchronized boolean hide(UUID id, String reason) {
        Objects.requireNonNull(reason, "reason is null");
        return changeHiddenReason(id, reason);
    }

    @Override
    public synchronized boolean restore(UUID id) {
        return changeHiddenReason(id, null);
    }

    private boolean changeHiddenReason(UUID id, String reason) {
        Objects.requireNonNull(id, "id is null");
        T existing = entries.get(id);
        if (existing == null) {
            return false;
        }
        entries.put(id, withHiddenReason(existing, reason));
        return true;
    }

    protected synchronized boolean transition(
            UUID id, UUID authorId, Predicate<T> allowed, UnaryOperator<T> mapper) {
        Objects.requireNonNull(id, "id is null");
        Objects.requireNonNull(authorId, "authorId is null");
        T existing = entries.get(id);
        if (existing == null || !authorOf(existing).equals(authorId) || !allowed.test(existing)) {
            return false;
        }
        entries.put(id, mapper.apply(existing));
        return true;
    }

    protected abstract UUID idOf(T entry);

    protected abstract UUID authorOf(T entry);

    protected abstract OffsetDateTime createdAtOf(T entry);

    protected abstract boolean isVisible(T entry);

    protected abstract boolean isEditable(T entry);

    protected abstract T newEntry(UUID id, UUID authorId, D details, OffsetDateTime createdAt);

    protected abstract T withDetails(T existing, D details);

    protected abstract T withdrawn(T existing);

    protected abstract String hiddenReasonOf(T entry);

    protected abstract T withHiddenReason(T existing, String reason);
}