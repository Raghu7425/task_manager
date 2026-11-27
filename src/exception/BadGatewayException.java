package exception;

import java.util.Collections;
import java.util.List;

/** 502: the LLM failed, timed out, or returned output that did not pass validation. */
public class BadGatewayException extends ApiException {
    public BadGatewayException(String message) {
        this(message, Collections.emptyList());
    }

    public BadGatewayException(String message, List<FieldIssue> details) {
        super(502, "BAD_GATEWAY", message, details);
    }
}
