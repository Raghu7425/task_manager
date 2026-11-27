package query;

import model.Task;

/** Excludes subtasks. */
public class TopLevelOnlyFilter implements TaskFilter {
    @Override
    public boolean matches(Task task) { return !task.isSubtask(); }
}
