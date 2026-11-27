# Task Manager

A task manager in plain Java 17. An LLM turns plain English, such as *"Remind me to pay rent on the 1st of every month"*, into structured tasks and breaks big tasks into subtasks. It has subtasks, safe retries (idempotency), validation with one consistent error shape, filtering, search, sorting and pagination.

It works like a REST API with no web framework: every operation is a method on `TaskApi` that returns an `ApiResponse` with a status code (200, 201, 400, 404, 422, 500, 502, 503) and a JSON-style body. The same service classes could later sit behind Spring Boot endpoints without changes.

No external libraries are used. The HTTP call uses `java.net.http.HttpClient` (Groq or Anthropic), and JSON is read by the small `SimpleJson` helper.

## Package structure

```
src/
  app/         Main (demo of every step), AppContext (wires the layers)
  api/         TaskApi (public operations), ApiResponse, ErrorResponseFactory
  service/     TaskService (business logic + Observer subject), TaskValidator, IdempotencyStore
  repository/  TaskRepository (interface), InMemoryTaskRepository (Singleton)
  model/       Task (immutable + Builder), TaskRequest, ParsedTask, Priority
  parser/      TaskParser + LlmTaskParser / RuleBasedTaskParser,
               BreakdownStrategy + LlmBreakdownStrategy / RuleBasedBreakdownStrategy,
               ParserFactory, LlmClient + AnthropicLlmClient, SimpleJson
  query/       TaskQuery (Builder), TaskFilter + filters, SortStrategy + sorts, PageResult
  event/       TaskEventListener, ConsoleLogListener, AuditTrailListener
  exception/   ApiException and its subclasses, FieldIssue
test/testing/  TestRunner, FakeLlmClient, FaultyLlmClient
```

Dependencies point inward through interfaces: `TaskApi -> TaskService -> TaskRepository / TaskParser / BreakdownStrategy`. The service never names a concrete class.

## Setup

Requirements: JDK 17 or newer. No other dependencies.

Compile and run the demo:

```bash
rm -rf out && javac -d out $(find src -name '*.java') && java -cp out app.Main
```

Compile and run the tests. They need no API key and no internet:

```bash
rm -rf out && javac -d out $(find src test -name '*.java') && java -cp out testing.TestRunner
```

In IntelliJ, mark `src` and `test` as source roots and run `app.Main` or `testing.TestRunner`.

### LLM key

The key is read with `Env.get("LLM_API_KEY")`, which checks `System.getenv` first and then a local `.env` file. `.env` is in `.gitignore`; never commit it.

```
# .env (project root)
LLM_API_KEY=your-key-here
# optional
LLM_PROVIDER=groq        # groq or anthropic; detected from the key prefix if omitted
LLM_MODEL=openai/gpt-oss-120b
```

| Provider | Key prefix | Client | Default model |
|---|---|---|---|
| Groq (free tier) | `gsk_` | `OpenAiCompatibleLlmClient` | `openai/gpt-oss-120b` |
| Anthropic | `sk-ant-` | `AnthropicLlmClient` | `claude-haiku-5-5` |

`OpenAiCompatibleLlmClient` also works with OpenRouter, OpenAI or a local Ollama by passing a different URL. Adding a provider means writing one more `LlmClient`; the parsers and service do not change.

* Key present: `Main` uses the LLM parser and breakdown strategy.
* Key missing: `Main` falls back to the rule-based ones. If an LLM parser is used anyway, operations return **503** in the error shape instead of crashing (`Main` shows this). A key the provider rejects also gives 503.

### Real run (Groq, `openai/gpt-oss-120b`)

```
createTaskFromText("Remind me to pay rent on the 1st of every month")
-> 201 {"id":5,"title":"Pay rent on the 1st","description":"Remind me to pay rent on the 1st of every month.","completed":false,"dueDate":"2026-12-01","priority":"MEDIUM","parentId":null,"recurrence":"MONTHLY"}

createTaskFromText("Call the dentist tomorrow")
-> 201 {"id":6,"title":"Call the dentist","description":"Call the dentist tomorrow.","completed":false,"dueDate":"2026-11-28","priority":"MEDIUM","parentId":null,"recurrence":null}

breakDownTask(7)   // "Plan trip": Book flights, reserve hotel and pack bags
-> 201 {"parentId":7,"subtasks":[{"id":9,"title":"Research destinations","description":"Identify travel dates, preferred airlines, and accommodation preferences based on budget and interests","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null},{"id":10,"title":"Book flights","description":"Search for and purchase airline tickets that match the travel dates and budget, confirming reservation details","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null},{"id":11,"title":"Reserve hotel","description":"Select and book suitable lodging, ensuring availability, location convenience, and required amenities","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null},{"id":12,"title":"Create itinerary","description":"Outline daily activities, transportation options, and reservation confirmations for a smooth travel experience","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null},{"id":13,"title":"Pack bags","description":"Gather clothing, toiletries, travel documents, and essentials, organizing them according to the trip’s duration and activities","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null}]}
```

## API operations

| Operation | Parameters | Success | Errors |
|---|---|---|---|
| `createTask` | `TaskRequest request, String idempotencyKey` (nullable) | 201 task | 400, 422 |
| `getTask` | `int id` | 200 task | 404 |
| `updateTask` | `int id, TaskRequest request` | 200 task | 400, 404 |
| `completeTask` | `int id` | 200 task | 404 |
| `deleteTask` | `int id` (also deletes its subtasks) | 200 `{deletedIds}` | 404 |
| `listTasks` | `TaskQuery query` | 200 page | 400 |
| `createTaskFromText` | `String text, String idempotencyKey` | 201 task | 400, 422, 502, 503 |
| `createSubtask` | `int parentId, TaskRequest request` | 201 task | 400, 404 |
| `listSubtasks` | `int parentId` | 200 `{parentId, subtasks}` | 404 |
| `breakDownTask` | `int id, String idempotencyKey` | 201 `{parentId, subtasks}` | 400, 404, 422, 502, 503 |

Any unexpected exception becomes **500** in the same error shape. The full contract is in [API_CONTRACT.md](API_CONTRACT.md).

### Examples

These are real outputs from `Main` (rule-based parser, no key).

**createTask**
```java
api.createTask(new TaskRequest("Pay rent", "Transfer rent to landlord", "false", "2026-12-01", "HIGH"), null);
```
```
201 {"id":1,"title":"Pay rent","description":"Transfer rent to landlord","completed":false,"dueDate":"2026-12-01","priority":"HIGH","parentId":null,"recurrence":null}
```

**getTask (unknown id)**
```java
api.getTask(999);
```
```
404 {"error":{"code":"NOT_FOUND","message":"Task 999 not found","details":[]}}
```

**updateTask**
```java
api.updateTask(3, new TaskRequest("Read a book", "Finish chapters 4 and 5", "false", "2026-12-05", "LOW"));
```
```
200 {"id":3,"title":"Read a book","description":"Finish chapters 4 and 5","completed":false,"dueDate":"2026-12-05","priority":"LOW","parentId":null,"recurrence":null}
```

**completeTask**
```java
api.completeTask(2);
```
```
200 {"id":2,"title":"Buy groceries","description":"Milk, eggs and bread","completed":true,"dueDate":"2026-11-29","priority":"MEDIUM","parentId":null,"recurrence":null}
```

**Validation error** (every problem is reported at once)
```java
api.createTask(new TaskRequest("  ", "", "yes", "2026-02-30", "URGENT"), null);
```
```
400 {"error":{"code":"VALIDATION_ERROR","message":"Validation failed","details":[{"field":"title","issue":"must not be empty"},{"field":"description","issue":"must not be empty"},{"field":"completed","issue":"must be \"true\" or \"false\""},{"field":"dueDate","issue":"must be a real date in YYYY-MM-DD format"},{"field":"priority","issue":"must be LOW, MEDIUM, or HIGH"}]}}
```

**createTaskFromText**
```java
api.createTaskFromText("Remind me to pay rent on the 1st of every month", null);
```
```
201 {"id":5,"title":"Pay rent","description":"Remind me to pay rent on the 1st of every month","completed":false,"dueDate":"2026-12-01","priority":"MEDIUM","parentId":null,"recurrence":"MONTHLY"}
```

**createTaskFromText, no API key with the LLM parser**
```
503 {"error":{"code":"SERVICE_UNAVAILABLE","message":"LLM_API_KEY is not set","details":[]}}
```

**createTaskFromText, model returned an empty title** (from `TestRunner` with `FaultyLlmClient`)
```
502 {"error":{"code":"BAD_GATEWAY","message":"Parser returned invalid task","details":[{"field":"title","issue":"must not be empty"}]}}
```

**createSubtask**
```java
api.createSubtask(7, new TaskRequest("Renew passport", "Check expiry date", "false", null, "HIGH"));
```
```
201 {"id":8,"title":"Renew passport","description":"Check expiry date","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null}
```

**createSubtask under a subtask**
```
400 {"error":{"code":"VALIDATION_ERROR","message":"Subtasks cannot have subtasks","details":[{"field":"parentId","issue":"task 8 is already a subtask"}]}}
```

**breakDownTask** (task 7: "Book flights, reserve hotel and pack bags")
```java
api.breakDownTask(7, "breakdown-7");
```
```
201 {"parentId":7,"subtasks":[{"id":9,"title":"Book flights","description":"Part of: Plan trip","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null},{"id":10,"title":"Reserve hotel","description":"Part of: Plan trip","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null},{"id":11,"title":"Pack bags","description":"Part of: Plan trip","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null}]}
```

**listSubtasks**
```java
api.listSubtasks(7);
```
```
200 {"parentId":7,"subtasks":[{"id":8,"title":"Renew passport","description":"Check expiry date","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null},{"id":9,"title":"Book flights","description":"Part of: Plan trip","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null},{"id":10,"title":"Reserve hotel","description":"Part of: Plan trip","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null},{"id":11,"title":"Pack bags","description":"Part of: Plan trip","completed":false,"dueDate":null,"priority":"HIGH","parentId":7,"recurrence":null}]}
```

**deleteTask** (parent with subtasks)
```java
api.deleteTask(7);
```
```
200 {"deletedIds":[8,9,10,11,7]}
```

**Idempotent retry and conflict**
```java
TaskRequest gym = new TaskRequest("Gym", "Leg day", "false", "2026-11-30", "MEDIUM");
api.createTask(gym, "abc");   // first call
api.createTask(gym, "abc");   // retry: same response, no new task
api.createTask(new TaskRequest("Gym", "Arm day", "false", "2026-11-30", "MEDIUM"), "abc");   // different body
```
```
201 {"id":12,"title":"Gym","description":"Leg day","completed":false,"dueDate":"2026-11-30","priority":"MEDIUM","parentId":null,"recurrence":null}
201 {"id":12,"title":"Gym","description":"Leg day","completed":false,"dueDate":"2026-11-30","priority":"MEDIUM","parentId":null,"recurrence":null}
422 {"error":{"code":"IDEMPOTENCY_CONFLICT","message":"Idempotency key 'abc' was already used with a different request","details":[]}}
```

**listTasks** (filter, search, sort and page together)
```java
api.listTasks(TaskQuery.builder()
        .filter(new CompletedFilter(false))
        .filter(new TextSearchFilter("a"))
        .sort(new SortByDueDate())
        .page(1).size(3).build());
```
```
200 {"items":[{"id":6,"title":"Call the dentist","description":"Call the dentist tomorrow","completed":false,"dueDate":"2026-11-28","priority":"MEDIUM","parentId":null,"recurrence":null},{"id":12,"title":"Gym","description":"Leg day","completed":false,"dueDate":"2026-11-30","priority":"MEDIUM","parentId":null,"recurrence":null},{"id":1,"title":"Pay rent","description":"Transfer rent to landlord","completed":false,"dueDate":"2026-12-01","priority":"HIGH","parentId":null,"recurrence":null}],"page":1,"size":3,"totalItems":7,"totalPages":3}
```

## Design patterns

| Pattern | Where |
|---|---|
| **Builder** | `Task.Builder` (immutable task; title, description, completed required), `TaskQuery.Builder` (all fields optional) |
| **Singleton** | `InMemoryTaskRepository.getInstance()`, `IdempotencyStore.getInstance()` (both synchronized) |
| **Factory** | `ParserFactory` (picks parser and breakdown strategy), `ErrorResponseFactory.from(ApiException)` (builds the one error shape) |
| **Strategy** | `TaskParser`, `BreakdownStrategy`, `TaskFilter`, `SortStrategy`, `LlmClient` |
| **Observer** | `TaskService` is the subject; `TaskEventListener` with `ConsoleLogListener` and `AuditTrailListener` |
| Decorator (bonus) | `DescendingSort` wraps any `SortStrategy` |

SOLID: each class has one job (validation in `TaskValidator`, JSON in `ApiResponse`, storage in the repository). New filters and sorts are new classes, so nothing existing is edited (Open/Closed). `TaskService` receives interfaces through its constructor (Dependency Inversion).

## Plugging in a parser

`TaskParser` is the extension point for natural-language input:

```java
public interface TaskParser {
    ParsedTask parse(String text, String today);   // today is YYYY-MM-DD
}
```

Contract for implementations:

* Return a `ParsedTask` with `title`, `description`, `dueDate` (YYYY-MM-DD or null) and `recurrence` (`DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY` or null).
* You do not need to validate. The service runs the result through the same validator as user input; anything invalid becomes 502 and nothing is saved.
* Throw `BadGatewayException` when your source fails or its reply cannot be read, and `ServiceUnavailableException` when it cannot run at all (for example, missing credentials).
* Add a value to `ParserType` and a case in `ParserFactory.createParser`. `TaskService` does not change.

`BreakdownStrategy` (`List<TaskRequest> breakDown(Task task)`) follows the same rules for subtasks.

## Prompts

### Task creation (`LlmTaskParser.buildPrompt`)

```
You convert a user's request into a task for a to-do app.
Today's date is {today}. Resolve relative dates such as "tomorrow" or "next Friday" from it.

Reply with ONLY one JSON object, no markdown, no explanation, with exactly these keys:
{"title": string, "description": string, "dueDate": string or null, "recurrence": string or null, "priority": string}

Rules:
- title: short imperative phrase, at most 60 characters, never empty.
- description: one sentence restating the request, never empty.
- dueDate: the first due date in YYYY-MM-DD format, or null if no date is implied.
- recurrence: one of "DAILY", "WEEKLY", "MONTHLY", "YEARLY", or null if it does not repeat.
- priority: "HIGH" if the request says urgent, important, ASAP or similar; "LOW" if it says
  whenever, someday or no rush; otherwise "MEDIUM".

Request: <<<{text}>>>
```

Why this way:

* **Today's date** is included because the model does not know it, and "next Friday" is meaningless without it.
* **"ONLY one JSON object"** and an explicit key list keep the reply machine-readable. The parser still strips code fences and surrounding text, because models do not always obey.
* **Exact formats and a closed list for recurrence** match what the validator accepts, so a well-behaved model never produces a 502.
* **Priority from wording** so "it's urgent" becomes HIGH instead of being ignored.
* **Tolerant of case:** the parser upper-cases `recurrence` and `priority` before validation, because models often reply `"monthly"`. Anything still outside the allowed values is a 502.
* **`<<< >>>` delimiters** separate the user's text from the instructions, which makes it harder for the text to override them.

### Breakdown (`LlmBreakdownStrategy.buildPrompt`)

```
Break the following task into 2 to 6 concrete, ordered subtasks.

Reply with ONLY the subtasks, one per line, in exactly this format:
title|description
Do not number the lines. Do not use the | character anywhere else.
Do not add any other text before or after the lines.

Task title: <<<{title}>>>
Task description: <<<{description}>>>
```

Why this way:

* **`title|description` per line** can be parsed with `split` and `indexOf`, with no JSON needed.
* **2 to 6 subtasks** keeps results useful and bounded.
* **No numbering, no extra `|`, no extra text** removes the common ways a reply breaks the format.
* **Defensive parsing anyway:** lines without `|` (such as "Here are the subtasks:") are skipped, and leading `1.`, `2)`, `-`, `*` markers are stripped. A line with more than one `|`, an empty title, or a reply with no subtask lines at all makes the whole breakdown fail with 502, and nothing is saved.

## Testing: what the AI-generated tests missed

The first AI-generated checklist covered the happy path for each operation plus one validation error. Reviewing it against the brief showed these gaps, which were added to `TestRunner`:

* **Dates:** only `2026-02-30` was tested. Added non-leap `2026-02-29`, leap `2028-02-29`, the century rules (`2000-02-29` valid, `2100-02-29` invalid), `2026-04-31`, month 13, and wrong formats (`2026/01/01`, `2026-1-1`).
* **Case sensitivity:** `"TRUE"` and `"high"` were not tested; the brief says *exactly* `"true"`/`"false"` and `LOW|MEDIUM|HIGH`.
* **Multiple errors at once:** added a check that all five issues are reported in one response.
* **Error shape:** added checks that `code` and `message` are strings and that `error` is the only top-level key, for both 400 and 404.
* **Bad model output:** the AI tests used only a good fake. Added `FaultyLlmClient` modes for empty title, impossible date, malformed text, wrong JSON type (`"title": 42`), timeout, a null reply and unknown recurrence. Each must give 502 **and** leave the repository empty.
* **Idempotency:** added same key with a different body (422), same key across different operations (422), failed request not stored so the fixed retry succeeds, the fake is called only once on a repeated key, and a failed model call *is* retried.
* **Breakdown atomicity:** added a reply where one line is valid and the next is not; none may be saved.
* **Subtasks:** added subtask of a subtask, breakdown of a subtask, and unknown parent.
* **Pagination:** added a page beyond the last page (200, empty list), page 0, size 0, and empty results (`totalPages` 0).
* **Observer:** added a check that a failed create fires no event and that a removed listener gets nothing.
* **Isolation:** tests share the singleton repository, so each group now calls `clear()` first and uses a fixed "today" (2026-11-27) so date tests do not depend on the real calendar.

Result: 142 checks, all passing, with no key and no network.
