package phystechsreda.model.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TaskCategoryTest {
    @Test
    void categoryHasRussianTitle() {
        assertEquals("Программирование", TaskCategory.PROGRAMMING.title());
    }

    @Test
    void otherCategoryIsLast() {
        TaskCategory[] categories = TaskCategory.values();
        assertEquals(TaskCategory.OTHER, categories[categories.length - 1]);
    }
}
