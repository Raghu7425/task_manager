package parser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads settings with System.getenv first, then falls back to a local .env file
 * (KEY=value lines). The .env file is git-ignored and must never be committed.
 */
public final class Env {
    private static Map<String, String> dotEnv;

    private Env() { }

    public static String get(String name) {
        String value = System.getenv(name);
        if (value != null && !value.isBlank()) return value.trim();
        return loadDotEnv().get(name);
    }

    private static synchronized Map<String, String> loadDotEnv() {
        if (dotEnv != null) return dotEnv;
        dotEnv = new HashMap<>();
        Path file = Path.of(".env");
        if (!Files.exists(file)) return dotEnv;
        try {
            for (String raw : Files.readAllLines(file)) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#") || !line.contains("=")) continue;
                if (line.startsWith("export ")) line = line.substring(7).trim();
                int eq = line.indexOf('=');
                String key = line.substring(0, eq).trim();
                String value = line.substring(eq + 1).trim();
                if (value.length() >= 2 && (value.startsWith("\"") && value.endsWith("\"")
                        || value.startsWith("'") && value.endsWith("'"))) {
                    value = value.substring(1, value.length() - 1);
                }
                dotEnv.put(key, value);
            }
        } catch (IOException e) {
            // No readable .env: behave as if the variables are not set.
        }
        return dotEnv;
    }
}
