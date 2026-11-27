package event;

import model.Task;

/** Observer: notified after TaskService changes a task. */
public interface TaskEventListener {
    String CREATED = "CREATED";
    String UPDATED = "UPDATED";
    String COMPLETED = "COMPLETED";
    String DELETED = "DELETED";

    void onEvent(String eventType, Task task);
}
