package cn.junki.codex;

/**
 * A completed Codex response together with its deserialized final output.
 * @param response complete raw response
 * @param value deserialized final output
 * @param <T> structured response value type
 */
public record CodexStructuredResponse<T>(CodexResponse response, T value) {
}
