package parser;

import exception.BadGatewayException;
import model.ParsedTask;

import java.util.Map;

/** TaskParser backed by an LLM. */
public class LlmTaskParser implements TaskParser {
    private final LlmClient client;

    public LlmTaskParser(LlmClient client) {
        this.client = client;
    }

    /** The prompt is public and static so the README can show it and tests can inspect it. */
    public static String buildPrompt(String text, String today) {
        return """
                You convert a user's request into a task for a to-do app.
                Today's date is %s. Resolve relative dates such as "tomorrow" or "next Friday" from it.

                Reply with ONLY one JSON object, no markdown, no explanation, with exactly these keys:
                {"title": string, "description": string, "dueDate": string or null, "recurrence": string or null}

                Rules:
                - title: short imperative phrase, at most 60 characters, never empty.
                - description: one sentence restating the request, never empty.
                - dueDate: the first due date in YYYY-MM-DD format, or null if no date is implied.
                - recurrence: one of "DAILY", "WEEKLY", "MONTHLY", "YEARLY", or null if it does not repeat.

                Request: <<<%s>>>
                """.formatted(today, text);
    }

    @Override
    public ParsedTask parse(String text, String today) {
        String reply;
        try {
            reply = client.complete(buildPrompt(text, today));
        } catch (LlmException e) {
            throw new BadGatewayException("Model call failed: " + e.getMessage());
        }
        Map<String, Object> json;
        try {
            json = SimpleJson.parseObject(extractJsonObject(reply));
        } catch (IllegalArgumentException e) {
            throw new BadGatewayException("Model reply was not valid JSON");
        }
        return new ParsedTask(
                stringField(json, "title"),
                stringField(json, "description"),
                stringField(json, "dueDate"),
                stringField(json, "recurrence"));
    }

    /** Models sometimes wrap JSON in ``` fences or add a sentence; keep only the outer object. */
    static String extractJsonObject(String reply) {
        if (reply == null) throw new IllegalArgumentException("empty reply");
        int start = reply.indexOf('{');
        int end = reply.lastIndexOf('}');
        if (start < 0 || end < start) throw new IllegalArgumentException("no JSON object");
        return reply.substring(start, end + 1);
    }

    private static String stringField(Map<String, Object> json, String key) {
        Object value = json.get(key);
        if (value == null) return null;
        if (!(value instanceof String s)) {
            throw new BadGatewayException("Model returned wrong type for '" + key + "'");
        }
        return s;
    }
}
