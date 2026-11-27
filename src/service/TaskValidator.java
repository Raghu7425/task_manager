package service;

import exception.FieldIssue;
import exception.ValidationException;
import model.Priority;
import model.Task;
import model.TaskRequest;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Checks every rule on a TaskRequest and reports all failures together. */
public class TaskValidator {
    private static final Set<String> RECURRENCES = Set.of("DAILY", "WEEKLY", "MONTHLY", "YEARLY");

    /** Returns a builder for a valid task (no id yet), or throws ValidationException listing every issue. */
    public Task.Builder validate(TaskRequest request) {
        List<FieldIssue> issues = new ArrayList<>();
        if (request == null) {
            issues.add(new FieldIssue("request", "must not be null"));
            throw new ValidationException(issues);
        }
        if (isBlank(request.getTitle())) issues.add(new FieldIssue("title", "must not be empty"));
        if (isBlank(request.getDescription())) issues.add(new FieldIssue("description", "must not be empty"));

        String completed = request.getCompleted();
        if (!"true".equals(completed) && !"false".equals(completed)) {
            issues.add(new FieldIssue("completed", "must be \"true\" or \"false\""));
        }

        LocalDate dueDate = null;
        if (request.getDueDate() != null && !request.getDueDate().isEmpty()) {
            dueDate = parseDate(request.getDueDate());
            if (dueDate == null) issues.add(new FieldIssue("dueDate", "must be a real date in YYYY-MM-DD format"));
        }

        Priority priority = Priority.MEDIUM;
        if (request.getPriority() != null) {
            priority = Priority.fromString(request.getPriority());
            if (priority == null) issues.add(new FieldIssue("priority", "must be LOW, MEDIUM, or HIGH"));
        }

        String recurrence = request.getRecurrence();
        if (recurrence != null && !RECURRENCES.contains(recurrence)) {
            issues.add(new FieldIssue("recurrence", "must be DAILY, WEEKLY, MONTHLY, or YEARLY"));
        }

        if (!issues.isEmpty()) throw new ValidationException(issues);

        return Task.builder(request.getTitle().trim(), request.getDescription().trim(), "true".equals(completed))
                .dueDate(dueDate)
                .priority(priority)
                .recurrence(recurrence);
    }

    /** Strict YYYY-MM-DD check done by hand, including leap years. Returns null if invalid. */
    static LocalDate parseDate(String text) {
        if (text.length() != 10 || text.charAt(4) != '-' || text.charAt(7) != '-') return null;
        for (int i = 0; i < 10; i++) {
            if (i != 4 && i != 7 && !Character.isDigit(text.charAt(i))) return null;
        }
        int year = Integer.parseInt(text.substring(0, 4));
        int month = Integer.parseInt(text.substring(5, 7));
        int day = Integer.parseInt(text.substring(8, 10));
        if (year < 1 || month < 1 || month > 12 || day < 1) return null;
        if (day > daysInMonth(year, month)) return null;
        return LocalDate.of(year, month, day);
    }

    static int daysInMonth(int year, int month) {
        switch (month) {
            case 2:
                return isLeapYear(year) ? 29 : 28;
            case 4: case 6: case 9: case 11:
                return 30;
            default:
                return 31;
        }
    }

    static boolean isLeapYear(int year) {
        return (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
