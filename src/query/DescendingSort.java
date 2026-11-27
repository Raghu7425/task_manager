package query;

import model.Task;

import java.util.Comparator;

/** Wraps any SortStrategy and reverses it. */
public class DescendingSort implements SortStrategy {
    private final SortStrategy inner;

    public DescendingSort(SortStrategy inner) { this.inner = inner; }

    @Override
    public Comparator<Task> comparator() { return inner.comparator().reversed(); }
}
