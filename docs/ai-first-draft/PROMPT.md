# Prompt given to the AI assistant (Step 9.1)

Assistant used: Claude (Anthropic), in Claude Code.
Input given: the Step 9 text from the brief plus the public method signatures of `TaskApi`, `TaskRequest` and `TaskQuery.Builder`. The existing tests were not shown to it.

> Generate a test checklist and a `TestRunner` class for my Java task manager. It should call my `TaskApi` methods and print PASS or FAIL for each case. Tests must pass without a real API key or internet.
>
> ```java
> ApiResponse createTask(TaskRequest request, String idempotencyKey)
> ApiResponse getTask(int id)
> ApiResponse updateTask(int id, TaskRequest request)
> ApiResponse completeTask(int id)
> ApiResponse deleteTask(int id)
> ApiResponse listTasks(TaskQuery query)
> ApiResponse createTaskFromText(String text, String idempotencyKey)
> ApiResponse createSubtask(int parentId, TaskRequest request)
> ApiResponse listSubtasks(int parentId)
> ApiResponse breakDownTask(int id, String idempotencyKey)
> new TaskRequest(title, description, completed, dueDate, priority)   // all Strings
> TaskQuery.builder().filter(...).sort(...).page(n).size(n).build()
> ApiResponse: getStatus(), getBody(), toJson()
> Wiring: TaskService(repo, parser, breakdown), TaskApi(service, IdempotencyStore.getInstance()),
>         ParserFactory.createParser/createBreakdown(type, client), ParserFactory.typeFromEnvironment(), ParserFactory.defaultClient()
> ```
