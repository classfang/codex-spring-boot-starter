package cn.junki.codex;

import com.fasterxml.jackson.databind.JsonNode;

/** A typed event emitted by {@code codex exec --json}. */
public sealed interface CodexEvent permits CodexEvent.ThreadStarted, CodexEvent.ItemStarted,
        CodexEvent.ItemCompleted, CodexEvent.TurnCompleted, CodexEvent.Other {

    /** Returns the original JSONL event. @return original event */
    JsonNode raw();

    /**
     * Signals that a Codex thread has started.
     * @param threadId persisted thread identifier
     * @param raw original event
     */
    record ThreadStarted(String threadId, JsonNode raw) implements CodexEvent { }

    /**
     * Signals that an item has started.
     * @param item item payload
     * @param raw original event
     */
    record ItemStarted(JsonNode item, JsonNode raw) implements CodexEvent { }

    /**
     * Signals that an item has completed.
     * @param item item payload
     * @param raw original event
     */
    record ItemCompleted(JsonNode item, JsonNode raw) implements CodexEvent { }

    /**
     * Signals that a turn has completed and includes token usage when available.
     * @param usage token usage, or {@code null}
     * @param raw original event
     */
    record TurnCompleted(CodexUsage usage, JsonNode raw) implements CodexEvent { }

    /**
     * Preserves event types not yet modeled by this library.
     * @param type CLI event type
     * @param raw original event
     */
    record Other(String type, JsonNode raw) implements CodexEvent { }
}
