package query;

import model.Task;

import java.util.Comparator;

/** Earliest due date first; tasks without a due date go last. Ties broken by id. */
public class SortByDueDate implements SortStrategy {
    @Override
    public Comparator<Task> comparator() {
        return Comparator.comparing(Task::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingInt(Task::getId);
    }
}
