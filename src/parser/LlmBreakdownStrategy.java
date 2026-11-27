package parser;

import exception.BadGatewayException;
import model.Task;
import model.TaskRequest;

import java.util.ArrayList;
import java.util.List;

/** Asks the model for subtasks, one per line, as title|description. */
public class LlmBreakdownStrategy implements BreakdownStrategy {
    private final LlmClient client;

    public LlmBreakdownStrategy(LlmClient client) {
        this.client = client;
    }

    public static String buildPrompt(Task task) {
        return """
                Break the following task into 2 to 6 concrete, ordered subtasks.

                Reply with ONLY the subtasks, one per line, in exactly this format:
                title|description
                Do not number the lines. Do not use the | character anywhere else.
                Do not add any other text before or after the lines.

                Task title: <<<%s>>>
                Task description: <<<%s>>>
                """.formatted(task.getTitle(), task.getDescription());
    }

    @Override
    public List<TaskRequest> breakDown(Task task) {
        String reply;
        try {
            reply = client.complete(buildPrompt(task));
        } catch (LlmException e) {
            throw new BadGatewayException("Model call failed: " + e.getMessage());
        }
        if (reply == null || reply.isBlank()) {
            throw new BadGatewayException("Model returned no subtasks");
        }
        List<TaskRequest> items = new ArrayList<>();
        for (String rawLine : reply.split("\n")) {
            String line = stripListMarker(rawLine.trim());
            // Skip blank lines and chatty lines such as "Here are the subtasks:".
            if (line.isEmpty() || line.indexOf('|') < 0) continue;
            int bar = line.indexOf('|');
            if (line.indexOf('|', bar + 1) >= 0) {
                throw new BadGatewayException("Model reply line is not title|description: " + line);
            }
            String title = line.substring(0, bar).trim();
            String description = line.substring(bar + 1).trim();
            items.add(new TaskRequest(title, description, "false", null,
                    task.getPriority() == null ? "MEDIUM" : task.getPriority().name()));
        }
        if (items.isEmpty()) throw new BadGatewayException("Model returned no subtasks");
        return items;
    }

    /** Removes list markers models add despite instructions: "1. ", "2) ", "- ", "* ", "• ". */
    static String stripListMarker(String line) {
        return line.replaceFirst("^(\\d+[.)]|[-*•])\\s+", "");
    }
}
