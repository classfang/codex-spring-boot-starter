package cn.junki.codex;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.List;

/**
 * Result of a completed Codex CLI task.
 *
 * @param output final agent response text
 * @param threadId Codex thread identifier, if emitted by the CLI
 * @param usage token usage, if emitted by the CLI
 * @param duration elapsed process execution time
 * @param events immutable list of raw JSONL events emitted by the CLI
 * @author Junki
 */
public record CodexResponse(
        String output,
        String threadId,
        CodexUsage usage,
        Duration duration,
        List<JsonNode> events) {

    /** Creates a response and defensively copies its raw event list. */
    public CodexResponse {
        events = List.copyOf(events);
    }
}
