package phystechsreda.model.notifications;

import java.time.OffsetDateTime;
import java.util.UUID;

public record Notification(UUID id, UUID userId, String text, OffsetDateTime createdAt, boolean read) {
}
