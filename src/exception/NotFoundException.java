package exception;

/** 404: the requested task does not exist. */
public class NotFoundException extends ApiException {
    public NotFoundException(int id) {
        super(404, "NOT_FOUND", "Task " + id + " not found");
    }
}
