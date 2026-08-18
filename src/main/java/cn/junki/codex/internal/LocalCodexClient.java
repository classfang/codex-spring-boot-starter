package cn.junki.codex.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import cn.junki.codex.CodexCliException;
import cn.junki.codex.CodexClient;
import cn.junki.codex.CodexRequest;
import cn.junki.codex.CodexResponse;
import cn.junki.codex.CodexSandbox;
import cn.junki.codex.CodexUsage;
import cn.junki.codex.autoconfigure.CodexCliProperties;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * Default {@link CodexClient} implementation backed by a local {@code codex exec}
 * child process.
 *
 * @author Junki
 */
public final class LocalCodexClient implements CodexClient {
    private final CodexCliProperties properties;
    private final ObjectMapper objectMapper;

    /**
     * Creates a local CLI client.
     *
     * @param properties default CLI configuration
     * @param objectMapper JSON parser used for CLI JSONL events
     */
    public LocalCodexClient(CodexCliProperties properties, ObjectMapper objectMapper) {
        this.properties = Objects.requireNonNull(properties);
        this.objectMapper = Objects.requireNonNull(objectMapper);
    }

    /** {@inheritDoc} */
    @Override
    public CodexResponse execute(CodexRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        Path workingDirectory = firstNonNull(request.getWorkingDirectory(), properties.getWorkingDirectory());
        validateWorkingDirectory(workingDirectory);
        Duration timeout = firstNonNull(request.getTimeout(), properties.getTimeout());
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive");
        }

        ProcessBuilder builder = new ProcessBuilder(buildCommand(request));
        if (workingDirectory != null) builder.directory(workingDirectory.toFile());
        builder.environment().putAll(properties.getEnvironment());

        Instant started = Instant.now();
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            throw new CodexCliException("Failed to start Codex CLI executable: " + properties.getExecutable(), e);
        }

        CompletableFuture<List<String>> stdout;
        CompletableFuture<String> stderr;
        stdout = readLines(process.getInputStream());
        stderr = readText(process.getErrorStream());
        try {
            try (Writer writer = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8)) {
                writer.write(request.getPrompt());
            }
        } catch (IOException e) {
            terminate(process);
            throw new CodexCliException("Failed to send the task to Codex CLI", e);
        }
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                terminate(process);
                throw new CodexCliException("Codex CLI timed out after " + timeout, null, getQuietly(stderr));
            }
            List<String> outputLines = stdout.get();
            String errorText = stderr.get();
            if (process.exitValue() != 0) {
                throw new CodexCliException(
                        "Codex CLI exited with code " + process.exitValue() + suffix(errorText),
                        process.exitValue(), errorText);
            }
            return parse(outputLines, Duration.between(started, Instant.now()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            terminate(process);
            throw new CodexCliException("Interrupted while waiting for Codex CLI", e);
        } catch (ExecutionException e) {
            terminate(process);
            throw new CodexCliException("Failed to read Codex CLI output", e.getCause());
        }
    }

    private List<String> buildCommand(CodexRequest request) {
        List<String> command = new ArrayList<>();
        command.add(requireText(properties.getExecutable(), "codex.cli.executable"));
        command.add("exec");
        command.add("--json");
        command.add("--color");
        command.add("never");
        addOption(command, "--model", firstText(request.getModel(), properties.getModel()));
        addOption(command, "--profile", firstText(request.getProfile(), properties.getProfile()));
        CodexSandbox sandbox = firstNonNull(request.getSandbox(), properties.getSandbox());
        if (sandbox != null) addOption(command, "--sandbox", sandbox.cliValue());
        if (firstNonNull(request.getEphemeral(), properties.isEphemeral())) command.add("--ephemeral");
        if (firstNonNull(request.getSkipGitRepoCheck(), properties.isSkipGitRepoCheck())) {
            command.add("--skip-git-repo-check");
        }
        command.addAll(properties.getAdditionalArguments());
        command.addAll(request.getAdditionalArguments());
        command.add("-");
        return command;
    }

    private CodexResponse parse(List<String> lines, Duration duration) {
        List<JsonNode> events = new ArrayList<>();
        String threadId = null;
        String output = null;
        CodexUsage usage = null;
        for (String line : lines) {
            if (line.isBlank()) continue;
            JsonNode event;
            try {
                event = objectMapper.readTree(line);
            } catch (IOException e) {
                throw new CodexCliException("Codex CLI returned invalid JSONL: " + line, e);
            }
            events.add(event);
            if ("thread.started".equals(text(event, "type"))) threadId = text(event, "thread_id");
            if ("item.completed".equals(text(event, "type"))) {
                JsonNode item = event.path("item");
                if ("agent_message".equals(text(item, "type"))) output = text(item, "text");
            }
            if ("turn.completed".equals(text(event, "type"))) {
                JsonNode value = event.path("usage");
                if (value.isObject()) {
                    usage = new CodexUsage(value.path("input_tokens").asLong(),
                            value.path("cached_input_tokens").asLong(), value.path("output_tokens").asLong());
                }
            }
        }
        if (output == null) {
            throw new CodexCliException("Codex CLI completed without an agent response", 0, null);
        }
        return new CodexResponse(output, threadId, usage, duration, events);
    }

    private static CompletableFuture<List<String>> readLines(InputStream stream) {
        return CompletableFuture.supplyAsync(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                return reader.lines().toList();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static CompletableFuture<String> readText(InputStream stream) {
        return CompletableFuture.supplyAsync(() -> {
            try (stream) {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static void terminate(Process process) {
        List<ProcessHandle> descendants = process.descendants().toList();
        descendants.forEach(ProcessHandle::destroy);
        process.destroy();
        try {
            if (!process.waitFor(2, TimeUnit.SECONDS)) {
                descendants.forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            descendants.forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
    }

    private static void validateWorkingDirectory(Path directory) {
        if (directory != null && !Files.isDirectory(directory)) {
            throw new IllegalArgumentException("working directory does not exist or is not a directory: " + directory);
        }
    }

    private static String getQuietly(CompletableFuture<String> future) {
        try { return future.get(3, TimeUnit.SECONDS); } catch (Exception ignored) { return ""; }
    }

    private static String suffix(String stderr) {
        return stderr == null || stderr.isBlank() ? "" : ": " + stderr.strip();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " must not be blank");
        return value;
    }

    private static String firstText(String preferred, String fallback) {
        return preferred != null && !preferred.isBlank() ? preferred : fallback;
    }

    private static void addOption(List<String> command, String option, String value) {
        if (value != null && !value.isBlank()) {
            command.add(option);
            command.add(value);
        }
    }

    private static <T> T firstNonNull(T preferred, T fallback) {
        return preferred != null ? preferred : fallback;
    }
}
