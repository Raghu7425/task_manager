package api;

import exception.ApiException;
import model.Task;
import model.TaskRequest;
import query.TaskQuery;
import service.IdempotencyStore;
import service.TaskService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Public operations. Each one returns an ApiResponse and never throws:
 * ApiException becomes its status in the error shape, anything else becomes a 500.
 */
public class TaskApi {
    private final TaskService service;
    private final IdempotencyStore idempotency;

    public TaskApi(TaskService service, IdempotencyStore idempotency) {
        this.service = service;
        this.idempotency = idempotency;
    }

    public ApiResponse createTask(TaskRequest request, String idempotencyKey) {
        String fingerprint = "createTask|" + (request == null ? "null" : request.fingerprint());
        return handle(() -> idempotency.execute(idempotencyKey, fingerprint,
                () -> handle(() -> new ApiResponse(201, service.createTask(request).toMap()))));
    }

    public ApiResponse getTask(int id) {
        return handle(() -> new ApiResponse(200, service.getTask(id).toMap()));
    }

    public ApiResponse listTasks(TaskQuery query) {
        return handle(() -> new ApiResponse(200, service.listTasks(query).toMap()));
    }

    public ApiResponse updateTask(int id, TaskRequest request) {
        return handle(() -> new ApiResponse(200, service.updateTask(id, request).toMap()));
    }

    public ApiResponse completeTask(int id) {
        return handle(() -> new ApiResponse(200, service.completeTask(id).toMap()));
    }

    public ApiResponse deleteTask(int id) {
        return handle(() -> {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("deletedIds", new ArrayList<Object>(service.deleteTask(id)));
            return new ApiResponse(200, body);
        });
    }

    public ApiResponse createTaskFromText(String text, String idempotencyKey) {
        String fingerprint = "createTaskFromText|" + text;
        return handle(() -> idempotency.execute(idempotencyKey, fingerprint,
                () -> handle(() -> new ApiResponse(201, service.createTaskFromText(text).toMap()))));
    }

    public ApiResponse createSubtask(int parentId, TaskRequest request) {
        return handle(() -> new ApiResponse(201, service.createSubtask(parentId, request).toMap()));
    }

    public ApiResponse listSubtasks(int parentId) {
        return handle(() -> new ApiResponse(200, listBody(parentId, service.listSubtasks(parentId))));
    }

    public ApiResponse breakDownTask(int id, String idempotencyKey) {
        String fingerprint = "breakDownTask|" + id;
        return handle(() -> idempotency.execute(idempotencyKey, fingerprint,
                () -> handle(() -> new ApiResponse(201, listBody(id, service.breakDownTask(id))))));
    }

    private static Map<String, Object> listBody(int parentId, List<Task> tasks) {
        List<Object> items = new ArrayList<>();
        for (Task t : tasks) items.add(t.toMap());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("parentId", parentId);
        body.put("subtasks", items);
        return body;
    }

    /** The single place where exceptions become responses. */
    private static ApiResponse handle(Supplier<ApiResponse> action) {
        try {
            return action.get();
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return ErrorResponseFactory.internalError();
        }
    }
}
