package phystechsreda.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record EventFilter(
        String query,
        String category,
        BigDecimal maxPrice,
        OffsetDateTime from,
        OffsetDateTime to) {
    public EventFilter {
        query = (query == null) ? "" : query.strip();
        category = (category == null) ? "" : category.strip();
        if (maxPrice != null && maxPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Максимальная стоимость не может быть отрицательной.");
        }
        if (from != null && to != null && to.isBefore(from)) {
            throw new IllegalArgumentException("Конец диапазона дат раньше его начала.");
        }
    }

    public static EventFilter all() {
        return new EventFilter("", "", null, null, null);
    }
}