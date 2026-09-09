package cn.junki.codex;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Options for one Codex execution. Non-null values override starter configuration.
 *
 * @author Junki
 */
public final class CodexRequest {
    private final String prompt;
    private final Path workingDirectory;
    private final Duration timeout;
    private final String model;
    private final String profile;
    private final CodexSandbox sandbox;
    private final Boolean ephemeral;
    private final Boolean skipGitRepoCheck;
    private final List<String> additionalArguments;
    private final String threadId;
    private final Path outputSchema;

    private CodexRequest(Builder builder) {
        this.prompt = builder.prompt;
        this.workingDirectory = builder.workingDirectory;
        this.timeout = builder.timeout;
        this.model = builder.model;
        this.profile = builder.profile;
        this.sandbox = builder.sandbox;
        this.ephemeral = builder.ephemeral;
        this.skipGitRepoCheck = builder.skipGitRepoCheck;
        this.additionalArguments = Collections.unmodifiableList(new ArrayList<>(builder.additionalArguments));
        this.threadId = builder.threadId;
        this.outputSchema = builder.outputSchema;
    }

    /**
     * Creates a request builder for the supplied task.
     *
     * @param prompt non-blank task instructions sent to Codex
     * @return a new request builder
     */
    public static Builder builder(String prompt) {
        return new Builder(prompt);
    }

    /**
     * Returns the task instructions.
     * @return task instructions sent to Codex
     */
    public String getPrompt() { return prompt; }
    /**
     * Returns the execution directory.
     * @return execution directory, or {@code null} to use the configured default
     */
    public Path getWorkingDirectory() { return workingDirectory; }
    /**
     * Returns the execution timeout.
     * @return execution timeout, or {@code null} to use the configured default
     */
    public Duration getTimeout() { return timeout; }
    /**
     * Returns the model override.
     * @return model name, or {@code null} to use the CLI default
     */
    public String getModel() { return model; }
    /**
     * Returns the CLI profile.
     * @return Codex CLI profile, or {@code null} to use the CLI default
     */
    public String getProfile() { return profile; }
    /**
     * Returns the sandbox policy.
     * @return sandbox policy, or {@code null} to use the configured default
     */
    public CodexSandbox getSandbox() { return sandbox; }
    /**
     * Returns the ephemeral-session override.
     * @return whether the session is ephemeral, or {@code null} to use the configured default
     */
    public Boolean getEphemeral() { return ephemeral; }
    /**
     * Returns the Git-check override.
     * @return whether to skip the Git repository check, or {@code null} to use the configured default
     */
    public Boolean getSkipGitRepoCheck() { return skipGitRepoCheck; }
    /**
     * Returns request-specific CLI arguments.
     * @return immutable request-specific CLI arguments
     */
    public List<String> getAdditionalArguments() { return additionalArguments; }
    /** Returns the persisted thread to resume. @return thread identifier, or {@code null} */
    public String getThreadId() { return threadId; }
    /** Returns the JSON Schema used to constrain the final response. @return schema path, or {@code null} */
    public Path getOutputSchema() { return outputSchema; }

    /**
     * Fluent builder for {@link CodexRequest}.
     *
     * @author Junki
     */
    public static final class Builder {
        private final String prompt;
        private Path workingDirectory;
        private Duration timeout;
        private String model;
        private String profile;
        private CodexSandbox sandbox;
        private Boolean ephemeral;
        private Boolean skipGitRepoCheck;
        private final List<String> additionalArguments = new ArrayList<>();
        private String threadId;
        private Path outputSchema;

        private Builder(String prompt) {
            this.prompt = Objects.requireNonNull(prompt, "prompt must not be null");
            if (prompt.isBlank()) throw new IllegalArgumentException("prompt must not be blank");
        }

        /**
         * Sets the directory in which the CLI process runs.
         *
         * @param value working directory
         * @return this builder
         */
        public Builder workingDirectory(Path value) { this.workingDirectory = value; return this; }
        /**
         * Sets the maximum task duration.
         *
         * @param value positive timeout
         * @return this builder
         */
        public Builder timeout(Duration value) { this.timeout = value; return this; }
        /**
         * Selects the Codex model.
         *
         * @param value model name
         * @return this builder
         */
        public Builder model(String value) { this.model = value; return this; }
        /**
         * Selects a named Codex CLI profile.
         *
         * @param value profile name
         * @return this builder
         */
        public Builder profile(String value) { this.profile = value; return this; }
        /**
         * Sets the sandbox policy.
         *
         * @param value sandbox policy
         * @return this builder
         */
        public Builder sandbox(CodexSandbox value) { this.sandbox = value; return this; }
        /**
         * Controls whether Codex persists the session.
         *
         * @param value {@code true} to avoid persisting the session
         * @return this builder
         */
        public Builder ephemeral(boolean value) { this.ephemeral = value; return this; }
        /**
         * Controls whether Codex accepts a working directory outside a Git repository.
         *
         * @param value {@code true} to skip the Git repository check
         * @return this builder
         */
        public Builder skipGitRepoCheck(boolean value) { this.skipGitRepoCheck = value; return this; }
        /**
         * Appends one raw argument to the Codex CLI command.
         *
         * @param value argument to append
         * @return this builder
         */
        public Builder additionalArgument(String value) {
            this.additionalArguments.add(Objects.requireNonNull(value));
            return this;
        }
        /**
         * Resumes the supplied persisted Codex thread.
         * @param value persisted thread identifier
         * @return this builder
         */
        public Builder threadId(String value) {
            if (value == null || value.isBlank()) throw new IllegalArgumentException("threadId must not be blank");
            this.threadId = value;
            return this;
        }
        /**
         * Uses a JSON Schema file to constrain the final agent response.
         * @param value JSON Schema file
         * @return this builder
         */
        public Builder outputSchema(Path value) {
            this.outputSchema = Objects.requireNonNull(value, "outputSchema must not be null");
            return this;
        }
        /**
         * Creates an immutable request.
         *
         * @return the configured request
         */
        public CodexRequest build() { return new CodexRequest(this); }
    }
}
