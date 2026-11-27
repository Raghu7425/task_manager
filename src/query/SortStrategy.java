package query;

import model.Task;

import java.util.Comparator;

/** One sort order. Add a new sort by writing a new class; nothing else changes. */
public interface SortStrategy {
    Comparator<Task> comparator();
}
