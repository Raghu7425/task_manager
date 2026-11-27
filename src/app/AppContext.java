package app;

import api.TaskApi;
import parser.LlmClient;
import parser.ParserFactory;
import parser.ParserType;
import repository.TaskRepository;
import service.IdempotencyStore;
import service.TaskService;

import java.time.LocalDate;
import java.util.function.Supplier;

/** Wires the layers together. Swap the parser type or LLM client here, not in the service. */
public final class AppContext {
    private AppContext() { }

    public static TaskService service(TaskRepository repository, ParserType type, LlmClient client,
                                      Supplier<LocalDate> today) {
        return new TaskService(repository,
                ParserFactory.createParser(type, client),
                ParserFactory.createBreakdown(type, client),
                today);
    }

    public static TaskApi api(TaskService service) {
        return new TaskApi(service, IdempotencyStore.getInstance());
    }
}
