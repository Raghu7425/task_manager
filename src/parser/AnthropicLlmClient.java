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

/** Calls the Anthropic Messages API with the JDK HttpClient. The key comes from LLM_API_KEY. */
public class AnthropicLlmClient implements LlmClient {
    private static final String URL = "https://api.anthropic.com/v1/messages";
    private static final String DEFAULT_MODEL = "claude-haiku-5-5";

    private final String apiKey;
    private final String model;
    private final HttpClient http;

    public AnthropicLlmClient(String apiKey) {
        this(apiKey, System.getenv().getOrDefault("LLM_MODEL", DEFAULT_MODEL));
    }

    public AnthropicLlmClient(String apiKey, String model) {
        this.apiKey = apiKey;
        this.model = model;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override
    public String complete(String prompt) throws LlmException {
        if (apiKey == null || apiKey.isBlank()) {
            throw new ServiceUnavailableException("LLM_API_KEY is not set");
        }
        String body = "{\"model\":" + quote(model) + ",\"max_tokens\":1024,"
                + "\"messages\":[{\"role\":\"user\",\"content\":" + quote(prompt) + "}]}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(URL))
                .timeout(Duration.ofSeconds(30))
                .header("content-type", "application/json")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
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

    /** Reads content[0].text from the Messages API response. */
    private static String extractText(String json) throws LlmException {
        try {
            Map<String, Object> root = SimpleJson.parseObject(json);
            List<?> content = (List<?>) root.get("content");
            for (Object block : content) {
                Map<?, ?> b = (Map<?, ?>) block;
                if ("text".equals(b.get("type"))) return (String) b.get("text");
            }
            throw new LlmException("Model reply had no text");
        } catch (RuntimeException e) {
            throw new LlmException("Could not read model reply", e);
        }
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}
