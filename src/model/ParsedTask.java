package model;

/** What a TaskParser extracted from plain English. Values are untrusted until validated. */
public class ParsedTask {
    private final String title;
    private final String description;
    private final String dueDate;
    private final String recurrence;

    public ParsedTask(String title, String description, String dueDate, String recurrence) {
        this.title = title;
        this.description = description;
        this.dueDate = dueDate;
        this.recurrence = recurrence;
    }

    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getDueDate() { return dueDate; }
    public String getRecurrence() { return recurrence; }

    /** Converts to a TaskRequest so it goes through exactly the same validation as user input. */
    public TaskRequest toTaskRequest() {
        return new TaskRequest(title, description, "false", dueDate, "MEDIUM", recurrence);
    }

    @Override
    public String toString() {
        return "ParsedTask{title='" + title + "', description='" + description + "', dueDate=" + dueDate
                + ", recurrence=" + recurrence + "}";
    }
}
