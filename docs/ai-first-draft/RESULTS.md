# Running and critiquing the AI first draft

Files: [PROMPT.md](PROMPT.md) (what was asked), [CHECKLIST.md](CHECKLIST.md) and
[`test/firstdraft/FirstDraftTestRunner.java`](../../test/firstdraft/FirstDraftTestRunner.java) (what came back, unedited).

## 1. First run

```
java -cp out firstdraft.FirstDraftTestRunner
Passed: 18  Failed: 0
```

Everything green. That looked good but proved little, so the draft was checked in two more ways.

## 2. Run with an invalid key

```
LLM_API_KEY=gsk_invalid java -cp out firstdraft.FirstDraftTestRunner
FAIL: 13. create from text returns 201
FAIL: 16. break down returns 201
Passed: 16  Failed: 2
```

The draft wires in the **real** LLM client through `ParserFactory.defaultClient()`. With a key in `.env`
it silently calls Groq over the internet; with a bad key or no network it fails. That breaks the brief's
rule that tests must pass without a key or internet.

## 3. Planted bugs (mutation testing)

One bug at a time was put into a copy of the code, then both runners were run.

| Planted bug | AI first draft | Final `TestRunner` |
|---|---|---|
| B. Deleting a parent leaves its subtasks behind | missed (18/18 pass) | caught |
| C. Leap-year check broken, `2026-02-29` accepted | missed | caught |
| D. Bad model output saved instead of 502 | missed | caught |
| E. Same key + different request returns old response, no 422 | missed | caught |
| F. Pagination always returns an empty page | caught (1 fail) | caught |
| G. Subtask of a subtask allowed | missed | caught |
| H. Error `message` is `null` instead of a string | missed | caught |
| I. Failed responses stored, so a fixed retry with the same key gets the old 400 | missed | caught |

**The draft caught 1 of 8 planted bugs. The final runner caught 8 of 8.**

## 4. Something the critique found in my own final runner

Under bugs D and F the final `TestRunner` threw an exception (`NullPointerException`,
`IndexOutOfBoundsException`) and stopped, so later groups never ran. Fixed: each test group now runs in
`try/catch`, and a crash is reported as `FAIL <group> crashed: ...` while the rest continue.
