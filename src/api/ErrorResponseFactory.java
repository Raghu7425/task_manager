package api;

import exception.ApiException;
import exception.FieldIssue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds the one error shape used by every failing operation. */
public final class ErrorResponseFactory {
    private ErrorResponseFactory() { }

    public static ApiResponse from(ApiException e) {
        return build(e.getStatus(), e.getCode(), e.getMessage(), e.getDetails());
    }

    /** For unexpected exceptions: a 500 in the same shape, without leaking internals. */
    public static ApiResponse internalError() {
        return build(500, "INTERNAL_ERROR", "Unexpected server error", List.of());
    }

    private static ApiResponse build(int status, String code, String message, List<FieldIssue> issues) {
        List<Object> details = new ArrayList<>();
        for (FieldIssue issue : issues) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("field", issue.getField());
            d.put("issue", issue.getIssue());
            details.add(d);
        }
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", String.valueOf(code));
        error.put("message", String.valueOf(message));
        error.put("details", details);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", error);
        return new ApiResponse(status, body);
    }
}
