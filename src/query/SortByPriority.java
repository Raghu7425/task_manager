package query;

import model.Task;

import java.util.Comparator;

/** HIGH first, then MEDIUM, then LOW. Ties broken by id. */
public class SortByPriority implements SortStrategy {
    @Override
    public Comparator<Task> comparator() {
        return Comparator.comparing((Task t) -> t.getPriority().ordinal()).reversed()
                .thenComparingInt(Task::getId);
    }
}
