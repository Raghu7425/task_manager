package testing;

import parser.LlmClient;
import parser.LlmException;

/** Simulates a misbehaving model: bad output of several kinds, or a failed/timed-out call. */
public class FaultyLlmClient implements LlmClient {
    public enum Mode { EMPTY_TITLE, IMPOSSIBLE_DATE, MALFORMED, WRONG_TYPE, TIMEOUT, BAD_BREAKDOWN_LINE, EMPTY_BREAKDOWN_TITLE }

    private final Mode mode;
    private int calls;

    public FaultyLlmClient(Mode mode) {
        this.mode = mode;
    }

    @Override
    public String complete(String prompt) throws LlmException {
        calls++;
        return switch (mode) {
            case EMPTY_TITLE -> "{\"title\":\"\",\"description\":\"something\",\"dueDate\":null,\"recurrence\":null}";
            case IMPOSSIBLE_DATE -> "{\"title\":\"Pay\",\"description\":\"Pay it\",\"dueDate\":\"2026-02-30\",\"recurrence\":null}";
            case MALFORMED -> "Sure! Here is your task: title = Pay rent";
            case WRONG_TYPE -> "{\"title\":42,\"description\":\"x\",\"dueDate\":null,\"recurrence\":null}";
            case TIMEOUT -> throw new LlmException("Model call timed out");
            case BAD_BREAKDOWN_LINE -> "Book flights|Compare prices\nthis line has no separator";
            case EMPTY_BREAKDOWN_TITLE -> "Book flights|Compare prices\n|Missing title";
        };
    }

    public int getCalls() { return calls; }
}
