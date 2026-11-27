package service;

import api.ApiResponse;
import exception.ConflictException;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Singleton that remembers successful responses per idempotency key.
 * All methods are synchronized, so two threads retrying the same key cannot both create a task.
 */
public final class IdempotencyStore {
    private static final IdempotencyStore INSTANCE = new IdempotencyStore();

    private final Map<String, StoredRecord> records = new HashMap<>();

    private IdempotencyStore() { }

    public static IdempotencyStore getInstance() {
        return INSTANCE;
    }

    /**
     * Runs the action at most once per key.
     * - key is null: always run.
     * - key seen with the same fingerprint: return the stored response, do not run the action.
     * - key seen with a different fingerprint: throw ConflictException (422).
     * - otherwise run, and store the response only if it was successful (2xx).
     */
    public synchronized ApiResponse execute(String key, String fingerprint, Supplier<ApiResponse> action) {
        if (key == null) return action.get();
        StoredRecord existing = records.get(key);
        if (existing != null) {
            if (existing.fingerprint.equals(fingerprint)) return existing.response;
            throw new ConflictException("Idempotency key '" + key + "' was already used with a different request");
        }
        ApiResponse response = action.get();
        if (response.getStatus() >= 200 && response.getStatus() < 300) {
            records.put(key, new StoredRecord(fingerprint, response));
        }
        return response;
    }

    public synchronized int size() {
        return records.size();
    }

    public synchronized void clear() {
        records.clear();
    }

    private static final class StoredRecord {
        private final String fingerprint;
        private final ApiResponse response;

        private StoredRecord(String fingerprint, ApiResponse response) {
            this.fingerprint = fingerprint;
            this.response = response;
        }
    }
}
