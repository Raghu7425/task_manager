# API Contract

Every operation is a method on `api.TaskApi` and returns an `ApiResponse` with an integer `status` and a JSON body. Operations never throw.

## Data types

### TaskRequest (input)

All values are strings so the server decides what is valid.

| Field | Required | Rule |
|---|---|---|
| `title` | yes | not empty or blank |
| `description` | yes | not empty or blank |
| `completed` | yes | exactly `"true"` or `"false"` |
| `dueDate` | no | a real calendar date, `YYYY-MM-DD` (leap years checked) |
| `priority` | no | `LOW`, `MEDIUM` or `HIGH` (default `MEDIUM`) |
| `recurrence` | no | `DAILY`, `WEEKLY`, `MONTHLY` or `YEARLY` |

### Task (output)

```json
{
  "id": 1,
  "title": "Pay rent",
  "description": "Transfer rent to landlord",
  "completed": false,
  "dueDate": "2026-12-01",
  "priority": "HIGH",
  "parentId": null,
  "recurrence": null
}
```

`dueDate`, `parentId` and `recurrence` may be `null`.

### Page (output of listTasks)

```json
{ "items": [Task, ...], "page": 1, "size": 10, "totalItems": 7, "totalPages": 1 }
```

A page past the last page returns `200` with `items: []`.

### Subtask list

```json
{ "parentId": 7, "subtasks": [Task, ...] }
```

## Operations

### createTask(TaskRequest request, String idempotencyKey)
Creates a top-level task.
* `201` Task
* `400 VALIDATION_ERROR` invalid fields (all issues listed)
* `422 IDEMPOTENCY_CONFLICT` key reused with a different request

### getTask(int id)
* `200` Task
* `404 NOT_FOUND`

### updateTask(int id, TaskRequest request)
Replaces title, description, completed, dueDate, priority and recurrence. `parentId` is kept.
* `200` Task
* `400 VALIDATION_ERROR`
* `404 NOT_FOUND`

### completeTask(int id)
Sets `completed` to true. Completing an already completed task returns it unchanged.
* `200` Task
* `404 NOT_FOUND`

### deleteTask(int id)
Deletes the task and all of its subtasks.
* `200` `{ "deletedIds": [8, 9, 7] }`
* `404 NOT_FOUND`

### listTasks(TaskQuery query)
Applies every filter (AND), then sorts, then pages. Defaults: sort by id, page 1, size 10.

Filters: `CompletedFilter`, `PriorityFilter`, `TextSearchFilter` (case-insensitive, title and description), `DueBeforeFilter`, `TopLevelOnlyFilter`.
Sorts: `SortById`, `SortByDueDate` (no date last), `SortByPriority` (HIGH first), `SortByTitle`, `DescendingSort(any)`.

* `200` Page
* `400 VALIDATION_ERROR` `page < 1`, or `size` outside 1..100

### createTaskFromText(String text, String idempotencyKey)
Sends the text and today's date to the configured `TaskParser`. The result is validated with the same rules as `TaskRequest`.
* `201` Task
* `400 VALIDATION_ERROR` text is null or blank
* `422 IDEMPOTENCY_CONFLICT`
* `502 BAD_GATEWAY` the model failed, timed out, replied with something unreadable, or its values failed validation (details list the bad fields). Nothing is saved.
* `503 SERVICE_UNAVAILABLE` `LLM_API_KEY` is not set

### createSubtask(int parentId, TaskRequest request)
* `201` Task with `parentId` set
* `400 VALIDATION_ERROR` invalid fields, or the parent is itself a subtask
* `404 NOT_FOUND` parent does not exist

### listSubtasks(int parentId)
* `200` Subtask list
* `404 NOT_FOUND`

### breakDownTask(int id, String idempotencyKey)
Asks the configured `BreakdownStrategy` for subtasks. Every item is validated first; either all are saved or none.
* `201` Subtask list (only the new subtasks)
* `400 VALIDATION_ERROR` the task is itself a subtask
* `404 NOT_FOUND`
* `422 IDEMPOTENCY_CONFLICT`
* `502 BAD_GATEWAY` model failed, or any item is invalid (details use `subtasks[i].field`)
* `503 SERVICE_UNAVAILABLE`

## Idempotency

`createTask`, `createTaskFromText` and `breakDownTask` accept an optional key (`null` means no protection).

| Situation | Result |
|---|---|
| New key | Runs the operation. Stores the response only if it is 2xx. |
| Same key, same request | Returns the stored response. Nothing is created; the parser is not called. |
| Same key, different request (or different operation) | `422 IDEMPOTENCY_CONFLICT` |
| Same key after a failed request | Runs again, so the client can fix the input and retry. |

The fingerprint is the operation name plus every request field joined into one string.

## Error response

Every error, from every operation, has exactly this shape. `code` and `message` are always strings; `details` is always a list (possibly empty).

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Validation failed",
    "details": [{ "field": "title", "issue": "must not be empty" }]
  }
}
```

| Status | Code | Exception | When |
|---|---|---|---|
| 400 | `VALIDATION_ERROR` | `ValidationException` | Invalid input, bad paging, subtask of a subtask |
| 404 | `NOT_FOUND` | `NotFoundException` | Unknown task id |
| 422 | `IDEMPOTENCY_CONFLICT` | `ConflictException` | Idempotency key reused with a different request |
| 500 | `INTERNAL_ERROR` | any other exception | Unexpected failure; no internals are exposed |
| 502 | `BAD_GATEWAY` | `BadGatewayException` | LLM call failed or timed out, or its output was invalid |
| 503 | `SERVICE_UNAVAILABLE` | `ServiceUnavailableException` | `LLM_API_KEY` missing |
