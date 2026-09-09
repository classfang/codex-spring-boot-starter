package cn.junki.codex;

/**
 * Client for executing synchronous or asynchronous tasks with a locally installed Codex CLI.
 *
 * @author Junki
 */
public interface CodexClient extends AutoCloseable {

    /**
     * Executes a task using the configured defaults.
     *
     * @param prompt task instructions sent to Codex
     * @return the completed Codex response
     * @throws CodexCliException if the CLI cannot complete the task
     */
    default CodexResponse execute(String prompt) {
        return execute(CodexRequest.builder(prompt).build());
    }

    /**
     * Executes a task using request-specific options where supplied.
     *
     * @param request task instructions and execution options
     * @return the completed Codex response
     * @throws CodexCliException if the CLI cannot complete the task
     */
    CodexResponse execute(CodexRequest request);

    /**
     * Executes a task and reports JSONL events as they are emitted by the CLI.
     *
     * @param request task instructions and execution options
     * @param listener event listener invoked on the output reader thread
     * @return the completed Codex response
     */
    CodexResponse execute(CodexRequest request, CodexEventListener listener);

    /**
     * Starts a task asynchronously using the configured defaults.
     *
     * @param prompt task instructions sent to Codex
     * @return a cancellable task handle
     */
    default CodexTask submit(String prompt) {
        return submit(CodexRequest.builder(prompt).build());
    }

    /**
     * Starts a task asynchronously.
     * @param request task instructions and execution options
     * @return a cancellable task handle
     */
    default CodexTask submit(CodexRequest request) {
        return submit(request, event -> { });
    }

    /**
     * Starts a task asynchronously and streams its events to a listener.
     * @param request task instructions and execution options
     * @param listener event listener invoked on an output reader thread
     * @return a cancellable task handle
     */
    CodexTask submit(CodexRequest request, CodexEventListener listener);

    /**
     * Resumes a persisted Codex thread and sends it another prompt.
     * @param threadId persisted thread identifier
     * @param prompt additional task instructions
     * @return the completed Codex response
     */
    default CodexResponse resume(String threadId, String prompt) {
        return execute(CodexRequest.builder(prompt).threadId(threadId).build());
    }

    /**
     * Executes a task and deserializes its schema-constrained final response.
     * @param request task request containing an output schema
     * @param responseType Java type of the final response
     * @param <T> structured response value type
     * @return the raw and deserialized responses
     */
    <T> CodexStructuredResponse<T> execute(CodexRequest request, Class<T> responseType);

    /** Releases resources owned by the client. */
    @Override
    default void close() {
    }
}
