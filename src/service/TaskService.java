package service;

import event.TaskEventListener;
import exception.BadGatewayException;
import exception.FieldIssue;
import exception.NotFoundException;
import exception.ValidationException;
import model.ParsedTask;
import model.Task;
import model.TaskRequest;
import parser.BreakdownStrategy;
import parser.TaskParser;
import query.PageResult;
import query.TaskFilter;
import query.TaskQuery;
import repository.TaskRepository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * Business logic. Depends only on interfaces (TaskRepository, TaskParser, BreakdownStrategy),
 * which are passed in through the constructor. Also the Observer subject for task events.
 */
public class TaskService {
    private final TaskRepository repository;
    private final TaskParser parser;
    private final BreakdownStrategy breakdownStrategy;
    private final Supplier<LocalDate> today;
    private final TaskValidator validator = new TaskValidator();
    private final List<TaskEventListener> listeners = new CopyOnWriteArrayList<>();

    public TaskService(TaskRepository repository, TaskParser parser, BreakdownStrategy breakdownStrategy) {
        this(repository, parser, breakdownStrategy, LocalDate::now);
    }

    public TaskService(TaskRepository repository, TaskParser parser, BreakdownStrategy breakdownStrategy,
                       Supplier<LocalDate> today) {
        this.repository = repository;
        this.parser = parser;
        this.breakdownStrategy = breakdownStrategy;
        this.today = today;
    }

    // ---- Observer ----

    public void addListener(TaskEventListener listener) { listeners.add(listener); }

    public void removeListener(TaskEventListener listener) { listeners.remove(listener); }

    private void notifyListeners(String eventType, Task task) {
        for (TaskEventListener l : listeners) l.onEvent(eventType, task);
    }

    // ---- CRUD ----

    public Task createTask(TaskRequest request) {
        Task saved = repository.save(validator.validate(request).build());
        notifyListeners(TaskEventListener.CREATED, saved);
        return saved;
    }

    public Task getTask(int id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException(id));
    }

    /** Replaces the editable fields. parentId is kept. */
    public Task updateTask(int id, TaskRequest request) {
        Task existing = getTask(id);
        Task updated = validator.validate(request).id(id).parentId(existing.getParentId()).build();
        repository.save(updated);
        notifyListeners(TaskEventListener.UPDATED, updated);
        if (!existing.isCompleted() && updated.isCompleted()) {
            notifyListeners(TaskEventListener.COMPLETED, updated);
        }
        return updated;
    }

    public Task completeTask(int id) {
        Task existing = getTask(id);
        if (existing.isCompleted()) return existing;
        Task done = Task.builder(existing.getTitle(), existing.getDescription(), true)
                .id(id).dueDate(existing.getDueDate()).priority(existing.getPriority())
                .parentId(existing.getParentId()).recurrence(existing.getRecurrence()).build();
        repository.save(done);
        notifyListeners(TaskEventListener.COMPLETED, done);
        return done;
    }

    /** Deletes the task and, if it is a parent, all its subtasks. Returns every deleted id. */
    public List<Integer> deleteTask(int id) {
        Task task = getTask(id);
        List<Integer> deleted = new ArrayList<>();
        for (Task sub : findSubtasks(id)) {
            repository.delete(sub.getId());
            deleted.add(sub.getId());
            notifyListeners(TaskEventListener.DELETED, sub);
        }
        repository.delete(id);
        deleted.add(id);
        notifyListeners(TaskEventListener.DELETED, task);
        return deleted;
    }

    // ---- Query ----

    public PageResult listTasks(TaskQuery query) {
        List<FieldIssue> issues = new ArrayList<>();
        if (query.getPage() < 1) issues.add(new FieldIssue("page", "must be 1 or greater"));
        if (query.getSize() < 1 || query.getSize() > 100) issues.add(new FieldIssue("size", "must be between 1 and 100"));
        if (!issues.isEmpty()) throw new ValidationException(issues);

        List<Task> matching = new ArrayList<>();
        for (Task t : repository.findAll()) {
            boolean ok = true;
            for (TaskFilter f : query.getFilters()) {
                if (!f.matches(t)) { ok = false; break; }
            }
            if (ok) matching.add(t);
        }
        matching.sort(query.getSort().comparator());

        int from = (query.getPage() - 1) * query.getSize();
        List<Task> pageItems = from >= matching.size()
                ? List.of()
                : matching.subList(from, Math.min(from + query.getSize(), matching.size()));
        return new PageResult(pageItems, query.getPage(), query.getSize(), matching.size());
    }

    // ---- AI task creation ----

    public Task createTaskFromText(String text) {
        if (text == null || text.isBlank()) {
            throw new ValidationException(List.of(new FieldIssue("text", "must not be empty")));
        }
        ParsedTask parsed = parser.parse(text, today.get().toString());
        Task.Builder builder;
        try {
            builder = validator.validate(parsed.toTaskRequest());
        } catch (ValidationException e) {
            // Never trust the model: invalid output is the upstream's fault, so 502, and nothing is saved.
            throw new BadGatewayException("Parser returned invalid task", e.getDetails());
        }
        Task saved = repository.save(builder.build());
        notifyListeners(TaskEventListener.CREATED, saved);
        return saved;
    }

    // ---- Subtasks ----

    public Task createSubtask(int parentId, TaskRequest request) {
        Task parent = getTask(parentId);
        rejectIfSubtask(parent);
        Task saved = repository.save(validator.validate(request).parentId(parentId).build());
        notifyListeners(TaskEventListener.CREATED, saved);
        return saved;
    }

    public List<Task> listSubtasks(int parentId) {
        getTask(parentId);
        return findSubtasks(parentId);
    }

    /** Validates every proposed subtask first; saves all of them or none. */
    public List<Task> breakDownTask(int id) {
        Task parent = getTask(id);
        rejectIfSubtask(parent);
        List<TaskRequest> proposals = breakdownStrategy.breakDown(parent);
        if (proposals == null || proposals.isEmpty()) {
            throw new BadGatewayException("Breakdown produced no subtasks");
        }
        List<Task.Builder> valid = new ArrayList<>();
        List<FieldIssue> issues = new ArrayList<>();
        for (int i = 0; i < proposals.size(); i++) {
            try {
                valid.add(validator.validate(proposals.get(i)).parentId(id));
            } catch (ValidationException e) {
                for (FieldIssue issue : e.getDetails()) {
                    issues.add(new FieldIssue("subtasks[" + i + "]." + issue.getField(), issue.getIssue()));
                }
            }
        }
        if (!issues.isEmpty()) throw new BadGatewayException("Breakdown returned invalid subtasks", issues);

        List<Task> saved = new ArrayList<>();
        for (Task.Builder b : valid) {
            Task t = repository.save(b.build());
            saved.add(t);
            notifyListeners(TaskEventListener.CREATED, t);
        }
        return saved;
    }

    private List<Task> findSubtasks(int parentId) {
        List<Task> result = new ArrayList<>();
        for (Task t : repository.findAll()) {
            if (t.getParentId() != null && t.getParentId() == parentId) result.add(t);
        }
        return result;
    }

    private static void rejectIfSubtask(Task task) {
        if (task.isSubtask()) {
            throw new ValidationException("Subtasks cannot have subtasks",
                    List.of(new FieldIssue("parentId", "task " + task.getId() + " is already a subtask")));
        }
    }
}
