package cn.junki.codex.autoconfigure;

import cn.junki.codex.CodexSandbox;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * External configuration for the local Codex CLI integration.
 *
 * @author Junki
 */
@ConfigurationProperties("codex.cli")
public class CodexCliProperties {
    /** Whether Codex CLI auto-configuration is enabled. */
    private boolean enabled = true;
    /** Executable name or path used to start the Codex CLI. */
    private String executable = "codex";
    /** Default working directory for CLI processes. */
    private Path workingDirectory;
    /** Maximum duration of one CLI execution. */
    private Duration timeout = Duration.ofMinutes(10);
    /** Optional model override. */
    private String model;
    /** Optional named Codex CLI profile. */
    private String profile;
    /** Default filesystem sandbox policy. */
    private CodexSandbox sandbox = CodexSandbox.WORKSPACE_WRITE;
    /** Whether sessions should not be persisted. */
    private boolean ephemeral;
    /** Whether execution outside a Git repository is allowed. */
    private boolean skipGitRepoCheck;
    /** Raw arguments appended to every Codex CLI invocation. */
    private List<String> additionalArguments = new ArrayList<>();
    /** Environment variables added to the CLI process environment. */
    private Map<String, String> environment = new LinkedHashMap<>();

    /** Creates properties initialized with the documented defaults. */
    public CodexCliProperties() {
    }

    /**
     * Returns whether integration is enabled.
     * @return whether Codex CLI auto-configuration is enabled
     */
    public boolean isEnabled() { return enabled; }
    /**
     * Sets whether integration is enabled.
     * @param enabled whether Codex CLI auto-configuration is enabled
     */
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    /**
     * Returns the configured executable.
     * @return executable name or path
     */
    public String getExecutable() { return executable; }
    /**
     * Sets the configured executable.
     * @param executable executable name or path
     */
    public void setExecutable(String executable) { this.executable = executable; }
    /**
     * Returns the default working directory.
     * @return default CLI working directory
     */
    public Path getWorkingDirectory() { return workingDirectory; }
    /**
     * Sets the default working directory.
     * @param workingDirectory default CLI working directory
     */
    public void setWorkingDirectory(Path workingDirectory) { this.workingDirectory = workingDirectory; }
    /**
     * Returns the execution timeout.
     * @return maximum duration of one CLI execution
     */
    public Duration getTimeout() { return timeout; }
    /**
     * Sets the execution timeout.
     * @param timeout maximum duration of one CLI execution
     */
    public void setTimeout(Duration timeout) { this.timeout = timeout; }
    /**
     * Returns the model override.
     * @return configured model override
     */
    public String getModel() { return model; }
    /**
     * Sets the model override.
     * @param model model override, or {@code null} to use the CLI default
     */
    public void setModel(String model) { this.model = model; }
    /**
     * Returns the CLI profile.
     * @return configured Codex CLI profile
     */
    public String getProfile() { return profile; }
    /**
     * Sets the CLI profile.
     * @param profile Codex CLI profile, or {@code null} to use the CLI default
     */
    public void setProfile(String profile) { this.profile = profile; }
    /**
     * Returns the sandbox policy.
     * @return default filesystem sandbox policy
     */
    public CodexSandbox getSandbox() { return sandbox; }
    /**
     * Sets the sandbox policy.
     * @param sandbox default filesystem sandbox policy
     */
    public void setSandbox(CodexSandbox sandbox) { this.sandbox = sandbox; }
    /**
     * Returns whether sessions are ephemeral.
     * @return whether sessions are ephemeral
     */
    public boolean isEphemeral() { return ephemeral; }
    /**
     * Sets whether sessions are ephemeral.
     * @param ephemeral whether sessions should not be persisted
     */
    public void setEphemeral(boolean ephemeral) { this.ephemeral = ephemeral; }
    /**
     * Returns whether the Git check is skipped.
     * @return whether the Git repository check is skipped
     */
    public boolean isSkipGitRepoCheck() { return skipGitRepoCheck; }
    /**
     * Sets whether the Git check is skipped.
     * @param skipGitRepoCheck whether to allow execution outside a Git repository
     */
    public void setSkipGitRepoCheck(boolean skipGitRepoCheck) { this.skipGitRepoCheck = skipGitRepoCheck; }
    /**
     * Returns global additional arguments.
     * @return arguments appended to every CLI invocation
     */
    public List<String> getAdditionalArguments() { return additionalArguments; }
    /**
     * Sets global additional arguments.
     * @param additionalArguments arguments appended to every CLI invocation
     */
    public void setAdditionalArguments(List<String> additionalArguments) { this.additionalArguments = additionalArguments; }
    /**
     * Returns additional process environment variables.
     * @return environment variables added to the CLI process
     */
    public Map<String, String> getEnvironment() { return environment; }
    /**
     * Sets additional process environment variables.
     * @param environment environment variables added to the CLI process
     */
    public void setEnvironment(Map<String, String> environment) { this.environment = environment; }
}
