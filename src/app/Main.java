package app;

import api.ApiResponse;
import api.TaskApi;
import event.AuditTrailListener;
import event.ConsoleLogListener;
import model.Priority;
import model.Task;
import model.TaskRequest;
import parser.AnthropicLlmClient;
import parser.ParserFactory;
import parser.ParserType;
import query.CompletedFilter;
import query.PriorityFilter;
import query.SortByDueDate;
import query.TaskQuery;
import query.TextSearchFilter;
import repository.InMemoryTaskRepository;
import service.IdempotencyStore;
import service.TaskService;

import java.time.LocalDate;

public class Main {
    private static final InMemoryTaskRepository REPO = InMemoryTaskRepository.getInstance();

    public static void main(String[] args) {
        System.out.println("Task Manager started");

        ParserType type = ParserFactory.typeFromEnvironment();
        System.out.println("Parser: " + type + (type == ParserType.RULE_BASED ? " (LLM_API_KEY not set)" : ""));
        TaskService service = AppContext.service(REPO, type, ParserFactory.defaultClient(), LocalDate::now);
        TaskApi api = AppContext.api(service);

        ConsoleLogListener console = new ConsoleLogListener();
        AuditTrailListener audit = new AuditTrailListener();
        service.addListener(console);
        service.addListener(audit);

        section("Step 2: CRUD");
        print("createTask", api.createTask(new TaskRequest("Pay rent", "Transfer rent to landlord",
                "false", "2026-12-01", "HIGH"), null));
        print("createTask", api.createTask(new TaskRequest("Buy groceries", "Milk, eggs and bread",
                "false", "2026-11-29", "MEDIUM"), null));
        print("createTask", api.createTask(new TaskRequest("Read a book", "Finish chapter 4",
                "false", null, "LOW"), null));
        print("getTask(1)", api.getTask(1));
        print("updateTask(3)", api.updateTask(3, new TaskRequest("Read a book", "Finish chapters 4 and 5",
                "false", "2026-12-05", "LOW")));
        print("completeTask(2)", api.completeTask(2));

        section("Step 3: Validation and errors");
        print("createTask (many invalid fields)", api.createTask(new TaskRequest("  ", "",
                "yes", "2026-02-30", "URGENT"), null));
        print("createTask (leap day 2028-02-29 is valid)", api.createTask(new TaskRequest("Leap day task",
                "Valid leap day", "false", "2028-02-29", "LOW"), null));
        print("getTask(999)", api.getTask(999));

        section("Step 4: AI task creation (" + type + ")");
        print("createTaskFromText", api.createTaskFromText(
                "Remind me to pay rent on the 1st of every month", null));
        print("createTaskFromText", api.createTaskFromText("Call the dentist tomorrow", null));
        print("createTaskFromText (empty text)", api.createTaskFromText("   ", null));
        TaskApi noKeyApi = AppContext.api(AppContext.service(REPO, ParserType.LLM,
                new AnthropicLlmClient(null), LocalDate::now));
        print("createTaskFromText with LLM parser and no key", noKeyApi.createTaskFromText("Call mom", null));

        section("Step 5: Subtasks and breakdown");
        ApiResponse plan = api.createTask(new TaskRequest("Plan trip", "Book flights, reserve hotel and pack bags",
                "false", "2026-12-20", "HIGH"), null);
        print("createTask", plan);
        int planId = idOf(plan);
        print("createSubtask", api.createSubtask(planId, new TaskRequest("Renew passport",
                "Check expiry date", "false", null, "HIGH")));
        print("breakDownTask", api.breakDownTask(planId, "breakdown-" + planId));
        print("listSubtasks", api.listSubtasks(planId));
        int firstSubtaskId = planId + 1;
        print("createSubtask under a subtask", api.createSubtask(firstSubtaskId,
                new TaskRequest("Too deep", "Not allowed", "false", null, "LOW")));
        print("breakDownTask on a subtask", api.breakDownTask(firstSubtaskId, null));
        printRepository("Before deleting parent " + planId);
        print("deleteTask(" + planId + ")", api.deleteTask(planId));
        printRepository("After deleting parent " + planId);

        section("Step 6: Idempotency");
        TaskRequest gym = new TaskRequest("Gym", "Leg day", "false", "2026-11-30", "MEDIUM");
        print("createTask key=abc", api.createTask(gym, "abc"));
        print("createTask key=abc (retry)", api.createTask(gym, "abc"));
        print("createTask key=abc (different body)", api.createTask(
                new TaskRequest("Gym", "Arm day", "false", "2026-11-30", "MEDIUM"), "abc"));
        print("createTask key=bad (invalid, not stored)", api.createTask(
                new TaskRequest("", "x", "false", null, "LOW"), "bad"));
        print("createTask key=bad (fixed retry)", api.createTask(
                new TaskRequest("Fixed", "Now valid", "false", null, "LOW"), "bad"));
        long gyms = REPO.findAll().stream().filter(t -> t.getTitle().equals("Gym")).count();
        System.out.println("Tasks titled 'Gym' in repository: " + gyms);

        section("Step 7: Filtering, search, sorting, pagination");
        TaskQuery q = TaskQuery.builder()
                .filter(new CompletedFilter(false))
                .filter(new TextSearchFilter("a"))
                .sort(new SortByDueDate())
                .page(1).size(3).build();
        print("listTasks(incomplete, search 'a', by due date, page 1 size 3)", api.listTasks(q));
        print("listTasks(page 2)", api.listTasks(TaskQuery.builder().filter(new CompletedFilter(false))
                .filter(new TextSearchFilter("a")).sort(new SortByDueDate()).page(2).size(3).build()));
        print("listTasks(HIGH)", api.listTasks(TaskQuery.builder().filter(new PriorityFilter(Priority.HIGH)).build()));
        print("listTasks(page 99)", api.listTasks(TaskQuery.builder().page(99).build()));
        print("listTasks(page 0)", api.listTasks(TaskQuery.builder().page(0).build()));

        section("Step 8: Observer");
        System.out.println("Audit counts so far: " + audit.getCounts());
        service.removeListener(console);
        System.out.println("ConsoleLogListener removed; the next create prints no [event] line:");
        print("createTask", api.createTask(new TaskRequest("Quiet task", "No console event",
                "false", null, "LOW"), null));
        System.out.println("Audit counts now: " + audit.getCounts());
        System.out.println("Idempotency keys stored: " + IdempotencyStore.getInstance().size());
    }

    private static void section(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }

    private static void print(String label, ApiResponse response) {
        System.out.println(label + " -> " + response);
    }

    private static void printRepository(String label) {
        System.out.println(label + ":");
        for (Task t : REPO.findAll()) System.out.println("  " + t);
    }

    private static int idOf(ApiResponse response) {
        return ((Number) ((java.util.Map<?, ?>) response.getBody()).get("id")).intValue();
    }
}
