package model;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** Immutable task. Create instances only through {@link Task.Builder}. */
public final class Task {
    private final int id;
    private final String title;
    private final String description;
    private final boolean completed;
    private final LocalDate dueDate;
    private final Priority priority;
    private final Integer parentId;
    private final String recurrence;

    private Task(Builder b) {
        this.id = b.id;
        this.title = b.title;
        this.description = b.description;
        this.completed = b.completed;
        this.dueDate = b.dueDate;
        this.priority = b.priority;
        this.parentId = b.parentId;
        this.recurrence = b.recurrence;
    }

    public static Builder builder(String title, String description, boolean completed) {
        return new Builder(title, description, completed);
    }

    /** Copies this task into a new builder so a changed copy can be made. */
    public Builder toBuilder() {
        return new Builder(title, description, completed)
                .id(id).dueDate(dueDate).priority(priority).parentId(parentId).recurrence(recurrence);
    }

    public int getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public boolean isCompleted() { return completed; }
    public LocalDate getDueDate() { return dueDate; }
    public Priority getPriority() { return priority; }
    public Integer getParentId() { return parentId; }
    public String getRecurrence() { return recurrence; }
    public boolean isSubtask() { return parentId != null; }

    /** JSON-friendly view used by ApiResponse. */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("title", title);
        m.put("description", description);
        m.put("completed", completed);
        m.put("dueDate", dueDate == null ? null : dueDate.toString());
        m.put("priority", priority == null ? null : priority.name());
        m.put("parentId", parentId);
        m.put("recurrence", recurrence);
        return m;
    }

    @Override
    public String toString() {
        return "Task#" + id + "(" + title + (parentId != null ? ", parent=" + parentId : "") + ")";
    }

    public static final class Builder {
        private int id;
        private final String title;
        private final String description;
        private final boolean completed;
        private LocalDate dueDate;
        private Priority priority = Priority.MEDIUM;
        private Integer parentId;
        private String recurrence;

        private Builder(String title, String description, boolean completed) {
            this.title = title;
            this.description = description;
            this.completed = completed;
        }

        public Builder id(int id) { this.id = id; return this; }
        public Builder dueDate(LocalDate dueDate) { this.dueDate = dueDate; return this; }
        public Builder priority(Priority priority) { this.priority = priority; return this; }
        public Builder parentId(Integer parentId) { this.parentId = parentId; return this; }
        public Builder recurrence(String recurrence) { this.recurrence = recurrence; return this; }

        public Task build() {
            if (title == null || title.isBlank()) throw new IllegalStateException("title is required");
            if (description == null || description.isBlank()) throw new IllegalStateException("description is required");
            return new Task(this);
        }
    }
}
