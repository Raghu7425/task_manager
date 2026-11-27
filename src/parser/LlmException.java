package parser;

/** Checked exception: the model call failed, timed out, or returned an unreadable reply. */
public class LlmException extends Exception {
    public LlmException(String message) { super(message); }
    public LlmException(String message, Throwable cause) { super(message, cause); }
}
