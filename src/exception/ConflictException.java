package exception;

/** 422: the idempotency key was already used with a different request. */
public class ConflictException extends ApiException {
    public ConflictException(String message) {
        super(422, "IDEMPOTENCY_CONFLICT", message);
    }
}
