package parser;

import exception.ServiceUnavailableException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Calls any OpenAI-compatible chat completions endpoint: Groq, OpenRouter, OpenAI, or a local Ollama.
 */
public class OpenAiCompatibleLlmClient implements LlmClient {
    public static final String GROQ_URL = "https://api.groq.com/openai/v1/chat/completions";
    public static final String GROQ_MODEL = "openai/gpt-oss-120b";

    private final String url;
    private final String apiKey;
    private final String model;
    private final HttpClient http;

    public OpenAiCompatibleLlmClient(String url, String apiKey, String model) {
        this.url = url;
        this.apiKey = apiKey;
        this.model = model;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override
    public String complete(String prompt) throws LlmException {
        if (apiKey == null || apiKey.isBlank()) {
            throw new ServiceUnavailableException("LLM_API_KEY is not set");
        }
        String body = "{\"model\":" + JsonText.quote(model) + ",\"temperature\":0,"
                + "\"messages\":[{\"role\":\"user\",\"content\":" + JsonText.quote(prompt) + "}]}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 401 || response.statusCode() == 403) {
                throw new ServiceUnavailableException("LLM provider rejected the API key");
            }
            if (response.statusCode() != 200) {
                throw new LlmException("Model returned HTTP " + response.statusCode());
            }
            return extractText(response.body());
        } catch (HttpTimeoutException e) {
            throw new LlmException("Model call timed out", e);
        } catch (IOException e) {
            throw new LlmException("Model call failed: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("Model call interrupted", e);
        }
    }

    /** Reads choices[0].message.content. */
    private static String extractText(String json) throws LlmException {
        try {
            Map<String, Object> root = SimpleJson.parseObject(json);
            Map<?, ?> first = (Map<?, ?>) ((List<?>) root.get("choices")).get(0);
            Object text = ((Map<?, ?>) first.get("message")).get("content");
            if (!(text instanceof String s)) throw new LlmException("Model reply had no text");
            return s;
        } catch (RuntimeException e) {
            throw new LlmException("Could not read model reply", e);
        }
    }
}
