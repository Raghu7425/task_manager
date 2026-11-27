package exception;

/** 503: the LLM cannot be used, for example because LLM_API_KEY is not set. */
public class ServiceUnavailableException extends ApiException {
    public ServiceUnavailableException(String message) {
        super(503, "SERVICE_UNAVAILABLE", message);
    }
}
