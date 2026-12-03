package phystechsreda.model.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TaskListingTest {
    private TaskListing.Details details(List<String> skills) {
        return new TaskListing.Details("Помочь с Java", "Разобрать лабораторную", "Программирование",
                OffsetDateTime.now().plusDays(1), null, skills, null, TaskListing.RewardKind.FREE, null, null);
    }

    @Test
    void detailsKeepOwnCopyOfSkills() {
        List<String> skills = new ArrayList<>(List.of("JAVA"));
        TaskListing.Details details = details(skills);
        skills.add("PYTHON");
        assertEquals(List.of("JAVA"), details.requiredSkills());
    }

    @Test
    void skillsCannotBeChanged() {
        TaskListing.Details details = details(List.of("JAVA"));
        assertThrows(UnsupportedOperationException.class, () -> details.requiredSkills().add("PYTHON"));
    }

    @Test
    void skillsListIsRequired() {
        assertThrows(NullPointerException.class, () -> details(null));
    }

    @Test
    void newTaskHasNoAssignee() {
        UUID customer = UUID.randomUUID();
        TaskListing task = new TaskListing(UUID.randomUUID(), customer, null, details(List.of()),
                TaskListing.Status.OPEN, OffsetDateTime.now(), null);
        assertEquals(customer, task.customerId());
        assertNull(task.assigneeId());
    }
}
