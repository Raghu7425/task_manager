package parser;

/**
 * Factory for parsing strategies. Callers ask for a type (or let the environment decide)
 * and receive an interface, so the service never knows which implementation it got.
 */
public final class ParserFactory {
    public static final String API_KEY_ENV = "LLM_API_KEY";

    private ParserFactory() { }

    public static boolean hasApiKey() {
        String key = System.getenv(API_KEY_ENV);
        return key != null && !key.isBlank();
    }

    /** Real client using LLM_API_KEY. If the key is missing, calls fail with 503. */
    public static LlmClient defaultClient() {
        return new AnthropicLlmClient(System.getenv(API_KEY_ENV));
    }

    public static TaskParser createParser(ParserType type, LlmClient client) {
        return switch (type) {
            case LLM -> new LlmTaskParser(client);
            case RULE_BASED -> new RuleBasedTaskParser();
        };
    }

    public static BreakdownStrategy createBreakdown(ParserType type, LlmClient client) {
        return switch (type) {
            case LLM -> new LlmBreakdownStrategy(client);
            case RULE_BASED -> new RuleBasedBreakdownStrategy();
        };
    }

    /** LLM when a key is present, rule-based otherwise. */
    public static ParserType typeFromEnvironment() {
        return hasApiKey() ? ParserType.LLM : ParserType.RULE_BASED;
    }
}
