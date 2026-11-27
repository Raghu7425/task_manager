package query;

import model.Task;

/** One filter condition. Add a new filter by writing a new class; nothing else changes. */
public interface TaskFilter {
    boolean matches(Task task);
}
