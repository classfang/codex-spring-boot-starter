package cn.junki.codex.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import cn.junki.codex.CodexCliException;
import cn.junki.codex.CodexClient;
import cn.junki.codex.CodexEvent;
import cn.junki.codex.CodexEventListener;
import cn.junki.codex.CodexRequest;
import cn.junki.codex.CodexResponse;
import cn.junki.codex.CodexSandbox;
import cn.junki.codex.CodexStructuredResponse;
import cn.junki.codex.CodexTask;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Default {@link CodexClient} implementation backed by a local {@code codex exec}
 * child process.
 *
 * @author Junki
 */
public final class LocalCodexClient implements CodexClient {
    private final CodexCliProperties properties;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor;

    /**
     * Creates a local CLI client.
     *
     * @param properties default CLI configuration
     * @param objectMapper JSON parser used for CLI JSONL events
     */
    public LocalCodexClient(CodexCliProperties properties, ObjectMapper objectMapper) {
        this.properties = Objects.requireNonNull(properties);
        this.objectMapper = Objects.requireNonNull(objectMapper);
        AtomicInteger threadNumber = new AtomicInteger();
        this.executor = Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "codex-cli-" + threadNumber.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    /** {@inheritDoc} */
    @Override
    public CodexResponse execute(CodexRequest request) {
        return execute(request, event -> { });
    }

    /** {@inheritDoc} */
    @Override
    public CodexResponse execute(CodexRequest request, CodexEventListener listener) {
        return executeInternal(request, listener, process -> { });
    }

    /** {@inheritDoc} */
    @Override
    public CodexTask submit(CodexRequest request, CodexEventListener listener) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(listener, "listener must not be null");
        AtomicReference<Process> processReference = new AtomicReference<>();
        AtomicBoolean cancellationRequested = new AtomicBoolean();
        CompletableFuture<CodexResponse> future = new CompletableFuture<>();
        CodexTask task = new CodexTask(future, () -> {
            cancellationRequested.set(true);
            Process process = processReference.get();
            if (process != null) terminate(process);
        });
        executor.execute(() -> {
            if (cancellationRequested.get()) return;
            try {
                CodexResponse response = executeInternal(request, listener, process -> {
                    processReference.set(process);
                    if (cancellationRequested.get()) terminate(process);
                });
                future.complete(response);
            } catch (Throwable failure) {
                future.completeExceptionally(failure);
            }
        });
        return task;
    }

    /** {@inheritDoc} */
    @Override
    public <T> CodexStructuredResponse<T> execute(CodexRequest request, Class<T> responseType) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(responseType, "responseType must not be null");
        if (request.getOutputSchema() == null) {
            throw new IllegalArgumentException("outputSchema is required for a structured response");
        }
        CodexResponse response = execute(request);
        try {
            return new CodexStructuredResponse<>(response, objectMapper.readValue(response.output(), responseType));
        } catch (IOException e) {
            throw new CodexCliException("Codex CLI returned a final response that could not be deserialized", e);
        }
    }

    /** {@inheritDoc} */
    @Override
    public void close() {
        executor.shutdownNow();
    }

    private CodexResponse executeInternal(CodexRequest request, CodexEventListener listener,
                                          java.util.function.Consumer<Process> processStarted) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(listener, "listener must not be null");
        Path workingDirectory = firstNonNull(request.getWorkingDirectory(), properties.getWorkingDirectory());
        validateWorkingDirectory(workingDirectory);
        validateOutputSchema(request.getOutputSchema());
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
            processStarted.accept(process);
        } catch (IOException e) {
            throw new CodexCliException("Failed to start Codex CLI executable: " + properties.getExecutable(), e);
        }

        CompletableFuture<ParsedOutput> stdout;
        CompletableFuture<String> stderr;
        stdout = readOutput(process.getInputStream(), listener);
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
            ParsedOutput output = stdout.get();
            String errorText = stderr.get();
            if (process.exitValue() != 0) {
                throw new CodexCliException(
                        "Codex CLI exited with code " + process.exitValue() + suffix(errorText),
                        process.exitValue(), errorText);
            }
            return output.toResponse(Duration.between(started, Instant.now()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            terminate(process);
            throw new CodexCliException("Interrupted while waiting for Codex CLI", e);
        } catch (ExecutionException e) {
            terminate(process);
            if (e.getCause() instanceof CodexCliException cliException) throw cliException;
            throw new CodexCliException("Failed to read Codex CLI output", e.getCause());
        }
    }

    private List<String> buildCommand(CodexRequest request) {
        List<String> command = new ArrayList<>();
        command.add(requireText(properties.getExecutable(), "codex.cli.executable"));
        command.add("exec");
        boolean resume = request.getThreadId() != null;
        if (resume) command.add("resume");
        command.add("--json");
        if (!resume) {
            command.add("--color");
            command.add("never");
        }
        addOption(command, "--model", firstText(request.getModel(), properties.getModel()));
        if (!resume) {
            addOption(command, "--profile", firstText(request.getProfile(), properties.getProfile()));
            CodexSandbox sandbox = firstNonNull(request.getSandbox(), properties.getSandbox());
            if (sandbox != null) addOption(command, "--sandbox", sandbox.cliValue());
        }
        if (firstNonNull(request.getEphemeral(), properties.isEphemeral())) command.add("--ephemeral");
        if (firstNonNull(request.getSkipGitRepoCheck(), properties.isSkipGitRepoCheck())) {
            command.add("--skip-git-repo-check");
        }
        command.addAll(properties.getAdditionalArguments());
        command.addAll(request.getAdditionalArguments());
        if (request.getOutputSchema() != null) {
            addOption(command, "--output-schema", request.getOutputSchema().toAbsolutePath().toString());
        }
        if (resume) command.add(request.getThreadId());
        command.add("-");
        return command;
    }

    private CompletableFuture<ParsedOutput> readOutput(InputStream stream, CodexEventListener listener) {
        return CompletableFuture.supplyAsync(() -> {
            ParsedOutput output = new ParsedOutput();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank()) continue;
                    JsonNode raw;
                    try {
                        raw = objectMapper.readTree(line);
                    } catch (IOException e) {
                        throw new CodexCliException("Codex CLI returned invalid JSONL: " + line, e);
                    }
                    output.accept(raw);
                    listener.onEvent(toEvent(raw));
                }
                return output;
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }, executor);
    }

    private CompletableFuture<String> readText(InputStream stream) {
        return CompletableFuture.supplyAsync(() -> {
            try (stream) {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }, executor);
    }

    private static CodexEvent toEvent(JsonNode raw) {
        String type = text(raw, "type");
        return switch (type == null ? "" : type) {
            case "thread.started" -> new CodexEvent.ThreadStarted(text(raw, "thread_id"), raw);
            case "item.started" -> new CodexEvent.ItemStarted(raw.path("item"), raw);
            case "item.completed" -> new CodexEvent.ItemCompleted(raw.path("item"), raw);
            case "turn.completed" -> new CodexEvent.TurnCompleted(parseUsage(raw.path("usage")), raw);
            default -> new CodexEvent.Other(type, raw);
        };
    }

    private static CodexUsage parseUsage(JsonNode value) {
        if (!value.isObject()) return null;
        return new CodexUsage(value.path("input_tokens").asLong(),
                value.path("cached_input_tokens").asLong(), value.path("output_tokens").asLong());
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

    private static void validateOutputSchema(Path schema) {
        if (schema != null && !Files.isRegularFile(schema)) {
            throw new IllegalArgumentException("output schema does not exist or is not a file: " + schema);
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

    private static final class ParsedOutput {
        private final List<JsonNode> events = new ArrayList<>();
        private String threadId;
        private String output;
        private CodexUsage usage;

        private void accept(JsonNode event) {
            events.add(event);
            if ("thread.started".equals(text(event, "type"))) threadId = text(event, "thread_id");
            if ("item.completed".equals(text(event, "type"))) {
                JsonNode item = event.path("item");
                if ("agent_message".equals(text(item, "type"))) output = text(item, "text");
            }
            if ("turn.completed".equals(text(event, "type"))) usage = parseUsage(event.path("usage"));
        }

        private CodexResponse toResponse(Duration duration) {
            if (output == null) {
                throw new CodexCliException("Codex CLI completed without an agent response", 0, null);
            }
            return new CodexResponse(output, threadId, usage, duration, events);
        }
    }
}
