package testing;

import api.ApiResponse;
import api.TaskApi;
import event.AuditTrailListener;
import event.TaskEventListener;
import model.Priority;
import model.TaskRequest;
import parser.AnthropicLlmClient;
import parser.LlmClient;
import parser.LlmTaskParser;
import parser.ParserType;
import query.CompletedFilter;
import query.DescendingSort;
import query.PriorityFilter;
import query.SortByDueDate;
import query.SortByPriority;
import query.TaskQuery;
import query.TextSearchFilter;
import repository.InMemoryTaskRepository;
import service.IdempotencyStore;
import service.TaskService;
import app.AppContext;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Plain-Java test runner. Needs no API key and no internet: every LLM is a fake. */
public class TestRunner {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 27);
    private static final InMemoryTaskRepository REPO = InMemoryTaskRepository.getInstance();
    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        Runnable[] groups = {
            TestRunner::crud,
            TestRunner::validation,
            TestRunner::errorShape,
            TestRunner::aiCreation,
            TestRunner::badModelOutput,
            TestRunner::missingKey,
            TestRunner::ruleBasedParser,
            TestRunner::subtasks,
            TestRunner::breakdown,
            TestRunner::idempotency,
            TestRunner::query,
            TestRunner::observer
        };
        String[] names = {"crud", "validation", "errorShape", "aiCreation", "badModelOutput", "missingKey", "ruleBasedParser", "subtasks", "breakdown", "idempotency", "query", "observer"};
        for (int i = 0; i < groups.length; i++) {
            try {
                groups[i].run();
            } catch (Exception e) {
                // A crash is a failure, but it must not stop the remaining groups.
                check(names[i] + " crashed: " + e, false);
            }
        }
        System.out.println();
        System.out.println("Passed: " + passed + ", Failed: " + failed);
        if (failed > 0) System.exit(1);
    }

    // ---------- helpers ----------

    private static TaskApi freshApi(ParserType type, LlmClient client) {
        return AppContext.api(freshService(type, client));
    }

    private static TaskService freshService(ParserType type, LlmClient client) {
        REPO.clear();
        IdempotencyStore.getInstance().clear();
        return AppContext.service(REPO, type, client, () -> TODAY);
    }

    private static TaskRequest req(String title, String desc, String completed, String due, String prio) {
        return new TaskRequest(title, desc, completed, due, prio);
    }

    private static TaskRequest valid(String title) {
        return req(title, "desc of " + title, "false", null, "MEDIUM");
    }

    private static void check(String name, boolean condition) {
        if (condition) { passed++; System.out.println("PASS  " + name); }
        else { failed++; System.out.println("FAIL  " + name); }
    }

    private static void checkStatus(String name, ApiResponse r, int expected) {
        boolean ok = r.getStatus() == expected;
        check(name + " (expected " + expected + ")", ok);
        if (!ok) System.out.println("      got " + r);
    }

    private static Map<?, ?> body(ApiResponse r) { return (Map<?, ?>) r.getBody(); }

    private static Map<?, ?> error(ApiResponse r) { return (Map<?, ?>) body(r).get("error"); }

    private static List<?> details(ApiResponse r) { return (List<?>) error(r).get("details"); }

    private static boolean hasIssueFor(ApiResponse r, String field) {
        for (Object d : details(r)) if (field.equals(((Map<?, ?>) d).get("field"))) return true;
        return false;
    }

    private static int id(ApiResponse r) { return ((Number) body(r).get("id")).intValue(); }

    private static List<?> items(ApiResponse r) { return (List<?>) body(r).get("items"); }

    // ---------- tests ----------

    private static void crud() {
        System.out.println("\n-- CRUD --");
        TaskApi api = freshApi(ParserType.RULE_BASED, null);
        ApiResponse created = api.createTask(req("A", "a", "false", "2026-12-01", "HIGH"), null);
        checkStatus("create valid task", created, 201);
        check("created task gets id 1", id(created) == 1);
        checkStatus("get existing task", api.getTask(1), 200);
        checkStatus("get unknown id", api.getTask(42), 404);
        checkStatus("get negative id", api.getTask(-1), 404);
        ApiResponse updated = api.updateTask(1, req("A2", "a2", "false", null, "LOW"));
        checkStatus("update task", updated, 200);
        check("update changes title", "A2".equals(body(updated).get("title")));
        checkStatus("update unknown id", api.updateTask(99, valid("x")), 404);
        checkStatus("update with invalid body", api.updateTask(1, req("", "a", "false", null, "LOW")), 400);
        ApiResponse done = api.completeTask(1);
        checkStatus("complete task", done, 200);
        check("complete sets completed=true", Boolean.TRUE.equals(body(done).get("completed")));
        checkStatus("complete unknown id", api.completeTask(99), 404);
        checkStatus("delete task", api.deleteTask(1), 200);
        checkStatus("get deleted task", api.getTask(1), 404);
        checkStatus("delete unknown id", api.deleteTask(1), 404);
        checkStatus("create with null request", api.createTask(null, null), 400);
    }

    private static void validation() {
        System.out.println("\n-- Validation --");
        TaskApi api = freshApi(ParserType.RULE_BASED, null);
        checkStatus("empty title", api.createTask(req("", "d", "false", null, "LOW"), null), 400);
        checkStatus("blank title", api.createTask(req("   ", "d", "false", null, "LOW"), null), 400);
        checkStatus("null title", api.createTask(req(null, "d", "false", null, "LOW"), null), 400);
        checkStatus("blank description", api.createTask(req("t", " ", "false", null, "LOW"), null), 400);
        checkStatus("completed = yes", api.createTask(req("t", "d", "yes", null, "LOW"), null), 400);
        checkStatus("completed = TRUE (case)", api.createTask(req("t", "d", "TRUE", null, "LOW"), null), 400);
        checkStatus("completed = null", api.createTask(req("t", "d", null, null, "LOW"), null), 400);
        checkStatus("2026-02-30 rejected", api.createTask(req("t", "d", "false", "2026-02-30", "LOW"), null), 400);
        checkStatus("2026-02-29 rejected (not leap)", api.createTask(req("t", "d", "false", "2026-02-29", "LOW"), null), 400);
        checkStatus("2028-02-29 accepted (leap)", api.createTask(req("t", "d", "false", "2028-02-29", "LOW"), null), 201);
        checkStatus("2000-02-29 accepted (400 rule)", api.createTask(req("t", "d", "false", "2000-02-29", "LOW"), null), 201);
        checkStatus("2100-02-29 rejected (100 rule)", api.createTask(req("t", "d", "false", "2100-02-29", "LOW"), null), 400);
        checkStatus("2026-04-31 rejected", api.createTask(req("t", "d", "false", "2026-04-31", "LOW"), null), 400);
        checkStatus("month 13 rejected", api.createTask(req("t", "d", "false", "2026-13-01", "LOW"), null), 400);
        checkStatus("wrong format 2026/01/01", api.createTask(req("t", "d", "false", "2026/01/01", "LOW"), null), 400);
        checkStatus("short format 2026-1-1", api.createTask(req("t", "d", "false", "2026-1-1", "LOW"), null), 400);
        checkStatus("priority URGENT", api.createTask(req("t", "d", "false", null, "URGENT"), null), 400);
        checkStatus("priority lowercase", api.createTask(req("t", "d", "false", null, "high"), null), 400);
        ApiResponse noPrio = api.createTask(req("t", "d", "false", null, null), null);
        checkStatus("missing priority defaults", noPrio, 201);
        check("default priority is MEDIUM", "MEDIUM".equals(body(noPrio).get("priority")));
        ApiResponse many = api.createTask(req("", "", "maybe", "2026-02-30", "X"), null);
        checkStatus("many invalid fields", many, 400);
        check("all five issues reported", details(many).size() == 5);
    }

    private static void errorShape() {
        System.out.println("\n-- Error shape --");
        TaskApi api = freshApi(ParserType.RULE_BASED, null);
        for (ApiResponse r : List.of(api.getTask(5), api.createTask(req("", "d", "false", null, "LOW"), null))) {
            Map<?, ?> b = body(r);
            Map<?, ?> e = error(r);
            check("status " + r.getStatus() + ": only 'error' at top level", b.size() == 1 && b.containsKey("error"));
            check("status " + r.getStatus() + ": code and message are strings",
                    e.get("code") instanceof String && e.get("message") instanceof String);
            check("status " + r.getStatus() + ": details is a list", e.get("details") instanceof List);
        }
        check("toJson matches documented shape",
                api.getTask(5).toJson().equals("{\"error\":{\"code\":\"NOT_FOUND\",\"message\":\"Task 5 not found\",\"details\":[]}}"));
    }

    private static void aiCreation() {
        System.out.println("\n-- AI creation with FakeLlmClient --");
        FakeLlmClient fake = new FakeLlmClient(
                "```json\n{\"title\":\"Pay rent\",\"description\":\"Pay the monthly rent\",\"dueDate\":\"2026-12-01\",\"recurrence\":\"MONTHLY\"}\n```");
        TaskApi api = freshApi(ParserType.LLM, fake);
        ApiResponse r = api.createTaskFromText("Remind me to pay rent on the 1st of every month", null);
        checkStatus("LLM text creates task", r, 201);
        check("title from model", "Pay rent".equals(body(r).get("title")));
        check("recurrence from model", "MONTHLY".equals(body(r).get("recurrence")));
        check("prompt contains today's date", fake.getLastPrompt().contains("2026-11-27"));
        check("prompt contains the user text", fake.getLastPrompt().contains("pay rent on the 1st"));
        checkStatus("empty text is 400", api.createTaskFromText("", null), 400);
        checkStatus("null text is 400", api.createTaskFromText(null, null), 400);
        check("prompt asks for JSON only", LlmTaskParser.buildPrompt("x", "2026-01-01").contains("ONLY one JSON object"));
    }

    private static void badModelOutput() {
        System.out.println("\n-- Bad model output (FaultyLlmClient) --");
        for (FaultyLlmClient.Mode mode : List.of(FaultyLlmClient.Mode.EMPTY_TITLE, FaultyLlmClient.Mode.IMPOSSIBLE_DATE,
                FaultyLlmClient.Mode.MALFORMED, FaultyLlmClient.Mode.WRONG_TYPE, FaultyLlmClient.Mode.TIMEOUT)) {
            TaskApi api = freshApi(ParserType.LLM, new FaultyLlmClient(mode));
            ApiResponse r = api.createTaskFromText("Pay rent", "k-" + mode);
            checkStatus(mode + " gives 502", r, 502);
            check(mode + " saves nothing", REPO.findAll().isEmpty());
            check(mode + " not stored for idempotency", IdempotencyStore.getInstance().size() == 0);
        }
        TaskApi api = freshApi(ParserType.LLM, new FaultyLlmClient(FaultyLlmClient.Mode.EMPTY_TITLE));
        check("502 details name the bad field", hasIssueFor(api.createTaskFromText("x", null), "title"));
        api = freshApi(ParserType.LLM, new FakeLlmClient(null));
        checkStatus("null reply gives 502", api.createTaskFromText("x", null), 502);
        api = freshApi(ParserType.LLM, new FakeLlmClient("{\"title\":\"T\",\"description\":\"D\",\"recurrence\":\"HOURLY\"}"));
        checkStatus("unknown recurrence gives 502", api.createTaskFromText("x", null), 502);
        api = freshApi(ParserType.LLM, new FakeLlmClient("Sure!\n{\"title\":\"Pay\",\"description\":\"Pay rent\",\"dueDate\":null,\"recurrence\":\"monthly\",\"priority\":\"high\"}"));
        ApiResponse lower = api.createTaskFromText("pay rent monthly, urgent", null);
        checkStatus("lowercase recurrence/priority accepted", lower, 201);
        check("recurrence normalised to MONTHLY", "MONTHLY".equals(body(lower).get("recurrence")));
        check("priority taken from model", "HIGH".equals(body(lower).get("priority")));
        api = freshApi(ParserType.LLM, new FakeLlmClient("{\"title\":\"T\",\"description\":\"D\",\"priority\":\"CRITICAL\"}"));
        checkStatus("unknown priority gives 502", api.createTaskFromText("x", null), 502);
    }

    private static void missingKey() {
        System.out.println("\n-- Missing API key --");
        TaskApi api = freshApi(ParserType.LLM, new AnthropicLlmClient(null));
        ApiResponse r = api.createTaskFromText("Call mom", null);
        checkStatus("no key gives 503", r, 503);
        check("503 uses error shape", "SERVICE_UNAVAILABLE".equals(error(r).get("code")));
        checkStatus("no key breakdown gives 503", api.breakDownTask(id(api.createTask(valid("P"), null)), null), 503);
    }

    private static void ruleBasedParser() {
        System.out.println("\n-- Rule-based parser --");
        TaskApi api = freshApi(ParserType.RULE_BASED, null);
        ApiResponse rent = api.createTaskFromText("Remind me to pay rent on the 1st of every month", null);
        checkStatus("rent text", rent, 201);
        check("rent due 2026-12-01", "2026-12-01".equals(body(rent).get("dueDate")));
        check("rent MONTHLY", "MONTHLY".equals(body(rent).get("recurrence")));
        check("rent title cleaned", "Pay rent".equals(body(rent).get("title")));
        ApiResponse tmr = api.createTaskFromText("Call the dentist tomorrow", null);
        check("tomorrow resolves to 2026-11-28", "2026-11-28".equals(body(tmr).get("dueDate")));
        ApiResponse fri = api.createTaskFromText("Submit report next friday", null);
        check("next friday resolves to 2026-12-04", "2026-12-04".equals(body(fri).get("dueDate")));
        checkStatus("text with only a date word gives 502 (empty title)", api.createTaskFromText("tomorrow", null), 502);
    }

    private static void subtasks() {
        System.out.println("\n-- Subtasks --");
        TaskApi api = freshApi(ParserType.RULE_BASED, null);
        int parent = id(api.createTask(valid("Parent"), null));
        ApiResponse sub = api.createSubtask(parent, valid("Child"));
        checkStatus("create subtask", sub, 201);
        check("subtask has parentId", Integer.valueOf(parent).equals(((Number) body(sub).get("parentId")).intValue()));
        checkStatus("subtask of unknown parent", api.createSubtask(999, valid("x")), 404);
        checkStatus("invalid subtask body", api.createSubtask(parent, req("", "d", "false", null, "LOW")), 400);
        checkStatus("subtask of a subtask", api.createSubtask(id(sub), valid("Grandchild")), 400);
        ApiResponse list = api.listSubtasks(parent);
        checkStatus("list subtasks", list, 200);
        check("one subtask listed", ((List<?>) body(list).get("subtasks")).size() == 1);
        checkStatus("list subtasks of unknown", api.listSubtasks(999), 404);
        api.createSubtask(parent, valid("Child 2"));
        int other = id(api.createTask(valid("Other"), null));
        api.deleteTask(parent);
        check("deleting parent removes subtasks", REPO.findAll().size() == 1 && REPO.findAll().get(0).getId() == other);
    }

    private static void breakdown() {
        System.out.println("\n-- Breakdown --");
        FakeLlmClient fake = new FakeLlmClient("Book flights|Compare prices\n\nReserve hotel|Near the beach\nPack|Clothes and charger\n");
        TaskApi api = freshApi(ParserType.LLM, fake);
        int parent = id(api.createTask(valid("Trip"), null));
        ApiResponse r = api.breakDownTask(parent, null);
        checkStatus("LLM breakdown", r, 201);
        check("three subtasks saved", REPO.findAll().size() == 4);
        checkStatus("breakdown unknown id", api.breakDownTask(999, null), 404);
        int childId = ((Number) ((Map<?, ?>) ((List<?>) body(r).get("subtasks")).get(0)).get("id")).intValue();
        checkStatus("breakdown a subtask", api.breakDownTask(childId, null), 400);

        for (FaultyLlmClient.Mode mode : List.of(FaultyLlmClient.Mode.BAD_BREAKDOWN_LINE,
                FaultyLlmClient.Mode.EMPTY_BREAKDOWN_TITLE, FaultyLlmClient.Mode.TIMEOUT)) {
            api = freshApi(ParserType.LLM, new FaultyLlmClient(mode));
            int p = id(api.createTask(valid("Trip"), null));
            checkStatus("breakdown " + mode + " gives 502", api.breakDownTask(p, null), 502);
            check("breakdown " + mode + " saves none", REPO.findAll().size() == 1);
        }
        api = freshApi(ParserType.LLM, new FakeLlmClient("Here are the subtasks:\n1. Book flights|Compare prices\n2) Book hotel|Near beach\n- Pack|Clothes\n* Go|Leave home"));
        ApiResponse messy = api.breakDownTask(id(api.createTask(valid("T"), null)), null);
        checkStatus("preamble and list markers tolerated", messy, 201);
        List<?> subs = (List<?>) body(messy).get("subtasks");
        check("four subtasks from messy reply", subs.size() == 4);
        check("numbering stripped from title", "Book flights".equals(((Map<?, ?>) subs.get(0)).get("title")));
        check("bullet stripped from title", "Pack".equals(((Map<?, ?>) subs.get(2)).get("title")));
        api = freshApi(ParserType.LLM, new FakeLlmClient("Sorry, I cannot help with that."));
        checkStatus("reply with no subtask lines gives 502", api.breakDownTask(id(api.createTask(valid("T"), null)), null), 502);
        api = freshApi(ParserType.LLM, new FakeLlmClient("   "));
        checkStatus("blank breakdown reply gives 502", api.breakDownTask(id(api.createTask(valid("T"), null)), null), 502);

        api = freshApi(ParserType.RULE_BASED, null);
        int p = id(api.createTask(req("Trip", "Book flights, reserve hotel and pack", "false", null, "HIGH"), null));
        ApiResponse rb = api.breakDownTask(p, null);
        check("rule-based breakdown makes 3 subtasks", ((List<?>) body(rb).get("subtasks")).size() == 3);
    }

    private static void idempotency() {
        System.out.println("\n-- Idempotency --");
        TaskApi api = freshApi(ParserType.RULE_BASED, null);
        ApiResponse first = api.createTask(valid("Gym"), "key-1");
        ApiResponse second = api.createTask(valid("Gym"), "key-1");
        checkStatus("retry returns stored response", second, 201);
        check("retry returns same id", id(first) == id(second));
        check("only one task exists", REPO.findAll().size() == 1);
        checkStatus("same key, different body", api.createTask(valid("Swim"), "key-1"), 422);
        checkStatus("same key, different operation", api.createTaskFromText("Gym tomorrow", "key-1"), 422);
        api.createTask(valid("Gym"), null);
        api.createTask(valid("Gym"), null);
        check("null key never deduplicates", REPO.findAll().size() == 3);
        checkStatus("failed request with key", api.createTask(req("", "d", "false", null, "LOW"), "key-2"), 400);
        checkStatus("fixed retry with same key succeeds", api.createTask(valid("Fixed"), "key-2"), 201);

        FakeLlmClient fake = new FakeLlmClient("{\"title\":\"T\",\"description\":\"D\",\"dueDate\":null,\"recurrence\":null}");
        api = freshApi(ParserType.LLM, fake);
        api.createTaskFromText("do it", "text-key");
        api.createTaskFromText("do it", "text-key");
        check("repeated key calls fake once", fake.getCalls() == 1);
        check("repeated key saves one task", REPO.findAll().size() == 1);

        FakeLlmClient bd = new FakeLlmClient("A|a\nB|b");
        api = freshApi(ParserType.LLM, bd);
        int p = id(api.createTask(valid("P"), null));
        api.breakDownTask(p, "bd-key");
        api.breakDownTask(p, "bd-key");
        check("repeated breakdown key calls model once", bd.getCalls() == 1);
        check("repeated breakdown saves subtasks once", REPO.findAll().size() == 3);

        FaultyLlmClient faulty = new FaultyLlmClient(FaultyLlmClient.Mode.TIMEOUT);
        api = freshApi(ParserType.LLM, faulty);
        api.createTaskFromText("x", "retry-key");
        api.createTaskFromText("x", "retry-key");
        check("failed model call is retried (not cached)", faulty.getCalls() == 2);
    }

    private static void query() {
        System.out.println("\n-- Query --");
        TaskApi api = freshApi(ParserType.RULE_BASED, null);
        api.createTask(req("Alpha report", "write", "false", "2026-12-10", "LOW"), null);
        api.createTask(req("Beta report", "write", "true", "2026-12-01", "HIGH"), null);
        api.createTask(req("Gamma", "report draft", "false", "2026-12-05", "HIGH"), null);
        api.createTask(req("Delta", "unrelated", "false", null, "MEDIUM"), null);
        api.createTask(req("Epsilon report", "write", "false", null, "HIGH"), null);

        ApiResponse r = api.listTasks(TaskQuery.builder()
                .filter(new CompletedFilter(false)).filter(new TextSearchFilter("REPORT"))
                .sort(new SortByDueDate()).page(1).size(2).build());
        checkStatus("combined query", r, 200);
        check("combined total = 3", ((Number) body(r).get("totalItems")).intValue() == 3);
        check("combined page has 2 items", items(r).size() == 2);
        check("sorted by due date: Gamma first", "Gamma".equals(((Map<?, ?>) items(r).get(0)).get("title")));
        ApiResponse p2 = api.listTasks(TaskQuery.builder()
                .filter(new CompletedFilter(false)).filter(new TextSearchFilter("report"))
                .sort(new SortByDueDate()).page(2).size(2).build());
        check("page 2 has the dateless one last", items(p2).size() == 1
                && "Epsilon report".equals(((Map<?, ?>) items(p2).get(0)).get("title")));
        ApiResponse beyond = api.listTasks(TaskQuery.builder().page(50).size(2).build());
        checkStatus("page beyond last", beyond, 200);
        check("page beyond last is empty", items(beyond).isEmpty());
        checkStatus("page 0", api.listTasks(TaskQuery.builder().page(0).build()), 400);
        checkStatus("size 0", api.listTasks(TaskQuery.builder().size(0).build()), 400);
        ApiResponse high = api.listTasks(TaskQuery.builder().filter(new PriorityFilter(Priority.HIGH))
                .sort(new DescendingSort(new SortByDueDate())).build());
        check("priority filter count", items(high).size() == 3);
        ApiResponse byPrio = api.listTasks(TaskQuery.builder().sort(new SortByPriority()).build());
        check("priority sort puts LOW last", "LOW".equals(((Map<?, ?>) items(byPrio).get(4)).get("priority")));
        ApiResponse empty = api.listTasks(TaskQuery.builder().filter(new TextSearchFilter("zzz")).build());
        check("no matches gives totalPages 0", ((Number) body(empty).get("totalPages")).intValue() == 0);
    }

    private static void observer() {
        System.out.println("\n-- Observer --");
        TaskService service = freshService(ParserType.RULE_BASED, null);
        TaskApi api = AppContext.api(service);
        AuditTrailListener audit = new AuditTrailListener();
        AuditTrailListener removed = new AuditTrailListener();
        service.addListener(audit);
        service.addListener(removed);
        int id = id(api.createTask(valid("A"), null));
        api.updateTask(id, valid("A2"));
        api.completeTask(id);
        service.removeListener(removed);
        api.deleteTask(id);
        check("created counted", audit.count(TaskEventListener.CREATED) == 1);
        check("updated counted", audit.count(TaskEventListener.UPDATED) == 1);
        check("completed counted", audit.count(TaskEventListener.COMPLETED) == 1);
        check("deleted counted", audit.count(TaskEventListener.DELETED) == 1);
        check("removed listener got no delete", removed.count(TaskEventListener.DELETED) == 0);
        api.createTask(req("", "", "false", null, "LOW"), null);
        check("failed create fires no event", audit.count(TaskEventListener.CREATED) == 1);
    }
}
