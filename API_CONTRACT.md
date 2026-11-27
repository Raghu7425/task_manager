# API Contract

This file explains how to talk to the task manager: what each operation needs, what it gives back, and what happens when something goes wrong.

There is no web server. Every operation is a normal Java method on `TaskApi`. Each one returns an `ApiResponse`, which has two parts:

- a **status code** (like 200 or 404), the same numbers a real web API would use
- a **body**, which looks like JSON

None of these methods throw exceptions at you. If something fails, you get an error response back instead.

---

## What a task looks like

### Sending a task in (`TaskRequest`)

Every field is a plain String, even `completed`. That's on purpose: the app checks the values itself and tells you exactly what's wrong.

| Field | Do I have to send it? | What's allowed |
|---|---|---|
| `title` | Yes | Any text, but not empty or just spaces |
| `description` | Yes | Any text, but not empty or just spaces |
| `completed` | Yes | Exactly `"true"` or `"false"` (lowercase) |
| `dueDate` | No | A real date written as `YYYY-MM-DD`. `2026-02-30` is rejected, and leap years are checked |
| `priority` | No | `LOW`, `MEDIUM` or `HIGH`. If you leave it out, you get `MEDIUM` |
| `recurrence` | No | `DAILY`, `WEEKLY`, `MONTHLY` or `YEARLY` |

### Getting a task back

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

`dueDate`, `parentId` and `recurrence` can be `null`. `parentId` is only filled in when the task is a subtask.

---

## The operations

### Create a task: `createTask(request, idempotencyKey)`

Makes a new task. The `idempotencyKey` is optional (pass `null` if you don't need it). See [Safe retries](#safe-retries) below.

- **201**: the task was created. You get the new task back.
- **400**: something in the request is invalid. Every problem is listed at once, so you can fix them all in one go.
- **422**: you reused an idempotency key with a different request.

### Get one task: `getTask(id)`

- **200**: here's the task.
- **404**: no task has that id.

### Update a task: `updateTask(id, request)`

Replaces the task's title, description, completed, due date, priority and recurrence with what you send. If the task is a subtask, it stays attached to its parent.

- **200**: here's the updated task.
- **400**: the new values are invalid.
- **404**: no task has that id.

### Mark a task done: `completeTask(id)`

Sets `completed` to true. If the task is already done, nothing changes and you just get it back.

- **200**: here's the task.
- **404**: no task has that id.

### Delete a task: `deleteTask(id)`

Deletes the task. **If it has subtasks, they are deleted too.** The response tells you every id that was removed.

- **200**: `{ "deletedIds": [8, 9, 7] }`
- **404**: no task has that id.

### List and search tasks: `listTasks(query)`

You describe what you want with a `TaskQuery`. It works in this order:

1. **Filter**: keep only the tasks that match *all* the filters you added.
2. **Sort**: put them in order.
3. **Page**: return one page of results.

If you don't set anything, you get page 1, 10 tasks per page, sorted by id (oldest first).

**Filters you can use**

| Filter | What it keeps |
|---|---|
| `CompletedFilter(true/false)` | Done or not-done tasks |
| `PriorityFilter(HIGH)` | Tasks with that priority |
| `TextSearchFilter("rent")` | Tasks with that word in the title or description (case doesn't matter) |
| `DueBeforeFilter(date)` | Tasks due on or before that date |
| `TopLevelOnlyFilter()` | Leaves out subtasks |

**Sort orders you can use**

| Sort | Order |
|---|---|
| `SortById` | Oldest first (default) |
| `SortByDueDate` | Soonest first. Tasks with no date go last |
| `SortByPriority` | HIGH, then MEDIUM, then LOW |
| `SortByTitle` | A to Z |
| `DescendingSort(anySort)` | Flips any of the above |

**What you get back**

```json
{ "items": [ ...tasks... ], "page": 1, "size": 10, "totalItems": 7, "totalPages": 1 }
```

- **200**: here's the page. Asking for a page past the end isn't an error. You just get an empty `items` list.
- **400**: `page` is less than 1, or `size` isn't between 1 and 100.

### Create a task from plain English: `createTaskFromText(text, idempotencyKey)`

You write something like *"Remind me to pay rent on the 1st of every month"*. The app sends it to the AI model along with today's date, so phrases like "tomorrow" or "next Friday" can be worked out.

**The app never trusts the model blindly.** Whatever comes back goes through exactly the same checks as a task you typed in yourself. If the model gets something wrong, like an empty title or a date that doesn't exist, nothing is saved.

- **201**: the task was created.
- **400**: the text you sent was empty.
- **422**: you reused an idempotency key with a different request.
- **502**: the AI let us down. It failed, took too long, replied with something unreadable, or gave values that didn't pass the checks. The `details` list says which fields were bad. Nothing is saved.
- **503**: the AI can't be used right now, usually because `LLM_API_KEY` isn't set or the provider rejected it.

### Add a subtask: `createSubtask(parentId, request)`

Creates a task that belongs to another task. Subtasks only go one level deep: a subtask can't have its own subtasks.

- **201**: the subtask was created, with `parentId` filled in.
- **400**: the values are invalid, or the parent is already a subtask.
- **404**: the parent task doesn't exist.

### See a task's subtasks: `listSubtasks(parentId)`

- **200**: `{ "parentId": 7, "subtasks": [ ...tasks... ] }`
- **404**: the parent task doesn't exist.

### Break a big task into steps: `breakDownTask(id, idempotencyKey)`

Asks the AI (or the offline splitter) to turn one task into smaller subtasks. Every suggested subtask is checked first. **Either all of them are saved, or none are.** You'll never end up with half a breakdown.

- **201**: `{ "parentId": 7, "subtasks": [ ...only the new subtasks... ] }`
- **400**: the task is already a subtask, so it can't be broken down further.
- **404**: no task has that id.
- **422**: you reused an idempotency key with a different request.
- **502**: the AI failed, or at least one suggested subtask was invalid. The `details` list says which one, for example `subtasks[1].title`. Nothing is saved.
- **503**: the AI can't be used right now.

---

## Safe retries

Networks drop and people double-click. If a "create" request is sent twice, you don't want two tasks.

`createTask`, `createTaskFromText` and `breakDownTask` take an optional **idempotency key**. It's any string you choose, like `"order-42"`. Send the same key when you retry the same request.

| What happens | What you get |
|---|---|
| First time using this key | The operation runs normally. If it succeeds, the response is remembered. |
| Same key, same request | You get the remembered response. Nothing new is created, and the AI isn't called again. |
| Same key, **different** request | **422**. The key is already taken by something else. |
| Same key, but the first try failed | It runs again. Failures aren't remembered, so you can fix your input and retry with the same key. |
| No key (`null`) | No protection. Every call creates something new. |

To tell whether two requests are "the same", the app joins the operation name and every field value into one string and compares them.

---

## When something goes wrong

Every error, from every operation, looks exactly like this:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Validation failed",
    "details": [{ "field": "title", "issue": "must not be empty" }]
  }
}
```

- `code` is a short, fixed label your code can check.
- `message` is a sentence for humans.
- `details` lists each problem field. It's an empty list `[]` when there's nothing field-specific to say.

`code` and `message` are always strings, and `details` is always a list, so you never have to guess the shape.

### All the error codes

| Status | Code | What it means |
|---|---|---|
| 400 | `VALIDATION_ERROR` | You sent something invalid: a bad field, a bad page number, or a subtask under a subtask. |
| 404 | `NOT_FOUND` | There's no task with that id. |
| 422 | `IDEMPOTENCY_CONFLICT` | That idempotency key was already used for a different request. |
| 500 | `INTERNAL_ERROR` | Something unexpected broke inside the app. No internal details are shown. |
| 502 | `BAD_GATEWAY` | The AI model failed, timed out, or gave an answer that didn't pass the checks. |
| 503 | `SERVICE_UNAVAILABLE` | The AI can't be reached, usually because `LLM_API_KEY` is missing or wrong. |

A simple way to remember them: **4xx means the request needs fixing**, **500 means the app broke**, and **502/503 mean the AI is the problem**.
