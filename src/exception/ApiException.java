package exception;

import java.util.Collections;
import java.util.List;

/** Base for every error the API knows how to report. */
public class ApiException extends RuntimeException {
    private final int status;
    private final String code;
    private final List<FieldIssue> details;

    public ApiException(int status, String code, String message) {
        this(status, code, message, Collections.emptyList());
    }

    public ApiException(int status, String code, String message, List<FieldIssue> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = List.copyOf(details);
    }

    public int getStatus() { return status; }
    public String getCode() { return code; }
    public List<FieldIssue> getDetails() { return details; }
}
