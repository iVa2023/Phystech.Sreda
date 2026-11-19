package phystechsreda.model;

public record TaskFilter(String query, String category, TaskListing.RewardKind rewardKind) {
    public TaskFilter {
        query = (query == null) ? "" : query.strip();
        category = (category == null) ? "" : category.strip();
    }

    public static TaskFilter all() {
        return new TaskFilter("", "", null);
    }
}