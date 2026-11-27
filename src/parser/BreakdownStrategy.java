package parser;

import model.Task;
import model.TaskRequest;

import java.util.List;

/**
 * Strategy that proposes subtasks for a task. Items are untrusted; the service validates them all
 * before saving any. Throw BadGatewayException when the source fails.
 */
public interface BreakdownStrategy {
    List<TaskRequest> breakDown(Task task);
}
