package cn.junki.codex;

/**
 * Indicates that a Codex CLI process could not be started or completed successfully.
 *
 * @author Junki
 */
public class CodexCliException extends RuntimeException {
    /** CLI process exit code, when available. */
    private final Integer exitCode;
    /** Text captured from the CLI standard error stream. */
    private final String standardError;

    /**
     * Creates an exception for a completed CLI process.
     *
     * @param message human-readable failure description
     * @param exitCode process exit code, or {@code null} when unavailable
     * @param standardError text captured from the process standard error stream
     */
    public CodexCliException(String message, Integer exitCode, String standardError) {
        super(message);
        this.exitCode = exitCode;
        this.standardError = standardError;
    }

    /**
     * Creates an exception for a failure that prevented normal process handling.
     *
     * @param message human-readable failure description
     * @param cause underlying failure
     */
    public CodexCliException(String message, Throwable cause) {
        super(message, cause);
        this.exitCode = null;
        this.standardError = null;
    }

    /**
     * Returns the CLI process exit code.
     *
     * @return the exit code, or {@code null} if no exit code is available
     */
    public Integer getExitCode() { return exitCode; }

    /**
     * Returns the text captured from the CLI standard error stream.
     *
     * @return standard error text, or {@code null} if none was captured
     */
    public String getStandardError() { return standardError; }
}
