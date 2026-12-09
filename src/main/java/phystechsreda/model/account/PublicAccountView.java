package phystechsreda.model.account;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public record PublicAccountView(
        AccountProfile profile,
        Optional<ContactInfo> visibleContactInfo,
        String compositeRatingDisplay,
        Map<ReviewRole, String> roleRatingsDisplay,
        Map<ReviewRole, List<Review>> reviewsByRole) {

    public static String formatAverage(List<Review> reviews) {
        if (reviews == null || reviews.isEmpty()) {
            return "Нет оценок";
        }
        double avg = reviews.stream().mapToInt(Review::rating).average().orElse(0.0);
        return String.format(Locale.US, "%.2f из 5, оценок: %d", avg, reviews.size());
    }
}