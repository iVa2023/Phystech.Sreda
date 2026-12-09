package phystechsreda.model.account;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PublicAccountViewTest {

    @Test
    void averageOfNoReviewsIsNoRatings() {
        assertEquals("Нет оценок", PublicAccountView.formatAverage(List.of()));
    }

    @Test
    void averageOfNullIsNoRatings() {
        assertEquals("Нет оценок", PublicAccountView.formatAverage(null));
    }

    @Test
    void averageHasTwoDecimalsAndCount() {
        List<Review> reviews = List.of(review(4), review(5));

        assertEquals("4.50 из 5, оценок: 2", PublicAccountView.formatAverage(reviews));
    }

    @Test
    void viewKeepsAllParts() {
        AccountProfile profile = AccountProfile.createDefault(UUID.randomUUID());
        Map<ReviewRole, String> ratings = Map.of(ReviewRole.CUSTOMER, "Нет оценок");

        PublicAccountView view = new PublicAccountView(profile, Optional.empty(), "Нет оценок", ratings, Map.of());

        assertEquals(profile, view.profile());
        assertEquals(Optional.empty(), view.visibleContactInfo());
        assertEquals("Нет оценок", view.compositeRatingDisplay());
        assertEquals(ratings, view.roleRatingsDisplay());
        assertEquals(Map.of(), view.reviewsByRole());
    }

    private Review review(int rating) {
        return new Review(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                ReviewRole.PERFORMER, rating, "", null, false, false);
    }
}
