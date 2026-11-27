package query;

import model.Task;

import java.util.Comparator;

/** Creation order (ids are assigned in order). */
public class SortById implements SortStrategy {
    @Override
    public Comparator<Task> comparator() { return Comparator.comparingInt(Task::getId); }
}
