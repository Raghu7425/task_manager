# AI-generated test checklist (first draft, unedited)

1. Create a valid task returns 201
2. Create with empty title returns 400
3. Create with invalid priority returns 400
4. Create with invalid date (2026-02-30) returns 400
5. Get existing task returns 200
6. Get unknown task returns 404
7. Update task returns 200 and changes the title
8. Complete task returns 200 and sets completed = true
9. Delete task returns 200, then get returns 404
10. List tasks returns 200
11. Filter by priority returns only matching tasks
12. Pagination: page size 2 returns at most 2 items
13. Create task from text returns 201
14. Create subtask returns 201
15. List subtasks returns the created subtask
16. Break down a task returns 201
17. Same idempotency key twice returns the same task id
18. Error responses contain an "error" object
