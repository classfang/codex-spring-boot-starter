package cn.junki.codex;

/**
 * Synchronous client for executing tasks with a locally installed Codex CLI.
 *
 * @author Junki
 */
public interface CodexClient {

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
}
