package phystechsreda.model;

import java.math.BigDecimal;

public record GoodFilter(String query, String category, String condition, BigDecimal maxPrice) {
    public GoodFilter {
        query = (query == null) ? "" : query.strip();
        category = (category == null) ? "" : category.strip();
        condition = (condition == null) ? "" : condition.strip();
        if (maxPrice != null && maxPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Максимальная цена не может быть отрицательной.");
        }
    }

    public static GoodFilter all() {
        return new GoodFilter("", "", "", null);
    }
}