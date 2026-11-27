package query;

import model.Task;

import java.time.LocalDate;

/** Tasks with a due date on or before the given date. Tasks without a due date are excluded. */
public class DueBeforeFilter implements TaskFilter {
    private final LocalDate date;

    public DueBeforeFilter(LocalDate date) { this.date = date; }

    @Override
    public boolean matches(Task task) {
        return task.getDueDate() != null && !task.getDueDate().isAfter(date);
    }
}
