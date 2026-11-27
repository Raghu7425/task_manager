package parser;

/**
 * Sends one prompt to a language model and returns its text reply.
 * Implementations: AnthropicLlmClient (real), FakeLlmClient / FaultyLlmClient (tests).
 */
public interface LlmClient {
    String complete(String prompt) throws LlmException;
}
