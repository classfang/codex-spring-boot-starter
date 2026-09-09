package cn.junki.codex;

/**
 * Filesystem sandbox policies supported by {@code codex exec}.
 *
 * @author Junki
 */
public enum CodexSandbox {
    /** Allows read operations only. */
    READ_ONLY("read-only"),
    /** Allows writes within the configured workspace. */
    WORKSPACE_WRITE("workspace-write"),
    /** Allows unrestricted filesystem access. */
    DANGER_FULL_ACCESS("danger-full-access");

    private final String cliValue;

    CodexSandbox(String cliValue) { this.cliValue = cliValue; }
    /**
     * Returns the value accepted by the Codex CLI {@code --sandbox} option.
     *
     * @return CLI sandbox value
     */
    public String cliValue() { return cliValue; }
}
