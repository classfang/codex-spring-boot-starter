package cn.junki.codex;

/**
 * Token usage reported by a completed Codex turn.
 *
 * @param inputTokens total number of input tokens
 * @param cachedInputTokens number of cached input tokens
 * @param outputTokens total number of output tokens
 * @author Junki
 */
public record CodexUsage(long inputTokens, long cachedInputTokens, long outputTokens) {
}
