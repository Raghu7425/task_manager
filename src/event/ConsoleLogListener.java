package event;

import model.Task;

/** Prints every event. */
public class ConsoleLogListener implements TaskEventListener {
    @Override
    public void onEvent(String eventType, Task task) {
        System.out.println("  [event] " + eventType + " " + task);
    }
}
