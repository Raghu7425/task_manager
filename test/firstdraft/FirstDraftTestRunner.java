package firstdraft;

// AI-generated first draft (Step 9.1). Kept unedited on purpose so the critique in README.md can refer to it.

import api.ApiResponse;
import api.TaskApi;
import model.Priority;
import model.TaskRequest;
import parser.ParserFactory;
import parser.ParserType;
import query.PriorityFilter;
import query.TaskQuery;
import repository.InMemoryTaskRepository;
import service.IdempotencyStore;
import service.TaskService;

import java.util.List;
import java.util.Map;

public class FirstDraftTestRunner {
    static int passed = 0, failed = 0;

    static void test(String name, boolean ok) {
        if (ok) { passed++; System.out.println("PASS: " + name); }
        else { failed++; System.out.println("FAIL: " + name); }
    }

    static Map<?, ?> body(ApiResponse r) { return (Map<?, ?>) r.getBody(); }

    public static void main(String[] args) {
        ParserType type = ParserFactory.typeFromEnvironment();
        TaskService service = new TaskService(InMemoryTaskRepository.getInstance(),
                ParserFactory.createParser(type, ParserFactory.defaultClient()),
                ParserFactory.createBreakdown(type, ParserFactory.defaultClient()));
        TaskApi api = new TaskApi(service, IdempotencyStore.getInstance());

        ApiResponse created = api.createTask(new TaskRequest("Buy milk", "From the store", "false", "2026-12-01", "LOW"), null);
        test("1. create valid task returns 201", created.getStatus() == 201);
        test("2. empty title returns 400", api.createTask(new TaskRequest("", "d", "false", null, "LOW"), null).getStatus() == 400);
        test("3. invalid priority returns 400", api.createTask(new TaskRequest("t", "d", "false", null, "URGENT"), null).getStatus() == 400);
        test("4. invalid date returns 400", api.createTask(new TaskRequest("t", "d", "false", "2026-02-30", "LOW"), null).getStatus() == 400);

        test("5. get existing task returns 200", api.getTask(1).getStatus() == 200);
        test("6. get unknown task returns 404", api.getTask(999).getStatus() == 404);

        ApiResponse updated = api.updateTask(1, new TaskRequest("Buy oat milk", "From the store", "false", null, "LOW"));
        test("7. update returns 200 and changes title", updated.getStatus() == 200 && "Buy oat milk".equals(body(updated).get("title")));

        ApiResponse done = api.completeTask(1);
        test("8. complete sets completed=true", done.getStatus() == 200 && Boolean.TRUE.equals(body(done).get("completed")));

        api.createTask(new TaskRequest("A", "a", "false", null, "HIGH"), null);
        api.createTask(new TaskRequest("B", "b", "false", null, "HIGH"), null);
        api.createTask(new TaskRequest("C", "c", "false", null, "LOW"), null);

        ApiResponse all = api.listTasks(TaskQuery.builder().build());
        test("10. list tasks returns 200", all.getStatus() == 200);
        ApiResponse high = api.listTasks(TaskQuery.builder().filter(new PriorityFilter(Priority.HIGH)).build());
        test("11. priority filter returns only HIGH", ((List<?>) body(high).get("items")).size() == 2);
        ApiResponse page = api.listTasks(TaskQuery.builder().page(1).size(2).build());
        test("12. page size 2 returns at most 2", ((List<?>) body(page).get("items")).size() <= 2);

        ApiResponse fromText = api.createTaskFromText("Call mom tomorrow", null);
        test("13. create from text returns 201", fromText.getStatus() == 201);

        ApiResponse sub = api.createSubtask(2, new TaskRequest("Sub", "s", "false", null, "LOW"));
        test("14. create subtask returns 201", sub.getStatus() == 201);
        ApiResponse subs = api.listSubtasks(2);
        test("15. list subtasks contains it", ((List<?>) body(subs).get("subtasks")).size() == 1);

        ApiResponse parent = api.createTask(new TaskRequest("Trip", "Book flights and pack bags", "false", null, "MEDIUM"), null);
        int parentId = ((Number) body(parent).get("id")).intValue();
        test("16. break down returns 201", api.breakDownTask(parentId, null).getStatus() == 201);

        ApiResponse k1 = api.createTask(new TaskRequest("Gym", "Leg day", "false", null, "LOW"), "key-1");
        ApiResponse k2 = api.createTask(new TaskRequest("Gym", "Leg day", "false", null, "LOW"), "key-1");
        test("17. same key returns same id", body(k1).get("id").equals(body(k2).get("id")));

        test("18. error has error object", body(api.getTask(999)).containsKey("error"));

        ApiResponse del = api.deleteTask(1);
        test("9. delete then get returns 404", del.getStatus() == 200 && api.getTask(1).getStatus() == 404);

        System.out.println("\nPassed: " + passed + "  Failed: " + failed);
    }
}
