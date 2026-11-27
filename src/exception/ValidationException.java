package exception;

import java.util.List;

/** 400: one or more fields are invalid. Collects every issue so the client sees them all at once. */
public class ValidationException extends ApiException {
    public ValidationException(List<FieldIssue> issues) {
        super(400, "VALIDATION_ERROR", "Validation failed", issues);
    }

    public ValidationException(String message, List<FieldIssue> issues) {
        super(400, "VALIDATION_ERROR", message, issues);
    }
}
