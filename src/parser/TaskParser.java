package parser;

import model.ParsedTask;

/**
 * Strategy for turning plain English into a ParsedTask.
 * Implementations must throw BadGatewayException when the source fails or replies with
 * unreadable output, and may throw ServiceUnavailableException when they cannot run at all.
 * The returned values are NOT trusted; the service validates them.
 */
public interface TaskParser {
    ParsedTask parse(String text, String today);
}
