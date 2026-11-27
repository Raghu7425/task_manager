package parser;

import model.Task;
import model.TaskRequest;

import java.util.ArrayList;
import java.util.List;

/** Offline breakdown: splits the description (or title) on commas and the word "and". */
public class RuleBasedBreakdownStrategy implements BreakdownStrategy {
    @Override
    public List<TaskRequest> breakDown(Task task) {
        String source = task.getDescription();
        List<TaskRequest> items = new ArrayList<>();
        for (String part : source.split("(?i),|\\band\\b|;")) {
            String piece = part.trim().replaceAll("[.!]+$", "");
            if (piece.isEmpty()) continue;
            String title = Character.toUpperCase(piece.charAt(0)) + piece.substring(1);
            items.add(new TaskRequest(title, "Part of: " + task.getTitle(), "false", null,
                    task.getPriority() == null ? "MEDIUM" : task.getPriority().name()));
        }
        return items;
    }
}
