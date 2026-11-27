package event;

import model.Task;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Keeps a count of each event type and a log of entries. */
public class AuditTrailListener implements TaskEventListener {
    private final Map<String, Integer> counts = new LinkedHashMap<>();
    private final List<String> entries = new ArrayList<>();

    @Override
    public synchronized void onEvent(String eventType, Task task) {
        counts.merge(eventType, 1, Integer::sum);
        entries.add(eventType + ":" + task.getId());
    }

    public synchronized int count(String eventType) {
        return counts.getOrDefault(eventType, 0);
    }

    public synchronized Map<String, Integer> getCounts() {
        return new LinkedHashMap<>(counts);
    }

    public synchronized List<String> getEntries() {
        return new ArrayList<>(entries);
    }
}
