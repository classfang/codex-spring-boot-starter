package cn.junki.codex.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import cn.junki.codex.CodexCliException;
import cn.junki.codex.CodexEvent;
import cn.junki.codex.CodexRequest;
import cn.junki.codex.CodexResponse;
import cn.junki.codex.CodexStructuredResponse;
import cn.junki.codex.CodexTask;
import cn.junki.codex.autoconfigure.CodexCliProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalCodexClientTest {
    @TempDir
    Path tempDir;

    @Test
    void executesCliAndParsesFinalResponse() throws IOException {
        Path arguments = tempDir.resolve("arguments.txt");
        Path prompt = tempDir.resolve("prompt.txt");
        Path cli = script("""
                #!/bin/sh
                printf '%%s\\n' "$@" > '%s'
                cat > '%s'
                printf '%%s\\n' \
                  '{"type":"thread.started","thread_id":"thread-123"}' \
                  '{"type":"item.completed","item":{"type":"agent_message","text":"task complete"}}' \
                  '{"type":"turn.completed","usage":{"input_tokens":12,"cached_input_tokens":3,"output_tokens":7}}'
                """.formatted(arguments, prompt));

        CodexCliProperties properties = new CodexCliProperties();
        properties.setExecutable(cli.toString());
        properties.setWorkingDirectory(tempDir);
        properties.setModel("gpt-test");
        LocalCodexClient client = new LocalCodexClient(properties, new ObjectMapper());

        CodexResponse response = client.execute(CodexRequest.builder("do the task")
                .ephemeral(true)
                .build());

        assertThat(response.output()).isEqualTo("task complete");
        assertThat(response.threadId()).isEqualTo("thread-123");
        assertThat(response.usage().inputTokens()).isEqualTo(12);
        assertThat(response.events()).hasSize(3);
        assertThat(Files.readString(prompt)).isEqualTo("do the task");
        assertThat(Files.readAllLines(arguments)).containsExactly(
                "exec", "--json", "--color", "never", "--model", "gpt-test",
                "--sandbox", "workspace-write", "--ephemeral", "-");
    }

    @Test
    void includesStderrWhenCliFails() throws IOException {
        Path cli = script("""
                #!/bin/sh
                echo 'authentication required' >&2
                exit 17
                """);
        CodexCliProperties properties = new CodexCliProperties();
        properties.setExecutable(cli.toString());

        assertThatThrownBy(() -> new LocalCodexClient(properties, new ObjectMapper()).execute("run"))
                .isInstanceOfSatisfying(CodexCliException.class, exception -> {
                    assertThat(exception.getExitCode()).isEqualTo(17);
                    assertThat(exception.getStandardError()).contains("authentication required");
                });
    }

    @Test
    void terminatesCliAfterTimeout() throws IOException {
        Path cli = script("""
                #!/bin/sh
                sleep 10
                """);
        CodexCliProperties properties = new CodexCliProperties();
        properties.setExecutable(cli.toString());

        assertThatThrownBy(() -> new LocalCodexClient(properties, new ObjectMapper())
                .execute(CodexRequest.builder("run").timeout(Duration.ofMillis(100)).build()))
                .isInstanceOf(CodexCliException.class)
                .hasMessageContaining("timed out");
    }

    @Test
    void streamsTypedEventsWhileExecuting() throws IOException {
        Path cli = script("""
                #!/bin/sh
                cat >/dev/null
                printf '%%s\n' \\
                  '{"type":"thread.started","thread_id":"thread-stream"}' \\
                  '{"type":"item.started","item":{"type":"command_execution"}}' \\
                  '{"type":"item.completed","item":{"type":"agent_message","text":"streamed"}}' \\
                  '{"type":"turn.completed","usage":{"input_tokens":4,"cached_input_tokens":1,"output_tokens":2}}'
                """.formatted());
        CodexCliProperties properties = new CodexCliProperties();
        properties.setExecutable(cli.toString());
        List<CodexEvent> events = new ArrayList<>();

        CodexResponse response = new LocalCodexClient(properties, new ObjectMapper())
                .execute(CodexRequest.builder("run").build(), events::add);

        assertThat(response.output()).isEqualTo("streamed");
        assertThat(events).hasSize(4);
        assertThat(events.get(0)).isInstanceOf(CodexEvent.ThreadStarted.class);
        assertThat(events.get(1)).isInstanceOf(CodexEvent.ItemStarted.class);
        assertThat(events.get(2)).isInstanceOf(CodexEvent.ItemCompleted.class);
        assertThat(events.get(3)).isInstanceOf(CodexEvent.TurnCompleted.class);
    }

    @Test
    void executesTaskAsynchronously() throws Exception {
        Path cli = script("""
                #!/bin/sh
                cat >/dev/null
                printf '%%s\n' \\
                  '{"type":"item.completed","item":{"type":"agent_message","text":"async complete"}}'
                """.formatted());
        CodexCliProperties properties = new CodexCliProperties();
        properties.setExecutable(cli.toString());
        LocalCodexClient client = new LocalCodexClient(properties, new ObjectMapper());

        CodexTask task = client.submit("run asynchronously");

        assertThat(task.id()).isNotBlank();
        assertThat(task.future().get(2, TimeUnit.SECONDS).output()).isEqualTo("async complete");
        client.close();
    }

    @Test
    void cancelsAsynchronousTaskAndTerminatesProcess() throws Exception {
        Path started = tempDir.resolve("started");
        Path cli = script("""
                #!/bin/sh
                echo started > '%s'
                cat >/dev/null
                sleep 10
                """.formatted(started));
        CodexCliProperties properties = new CodexCliProperties();
        properties.setExecutable(cli.toString());
        LocalCodexClient client = new LocalCodexClient(properties, new ObjectMapper());
        CodexTask task = client.submit("cancel me");
        for (int i = 0; i < 100 && !Files.exists(started); i++) Thread.sleep(10);

        assertThat(task.cancel()).isTrue();
        assertThat(task.future()).isCancelled();
        assertThat(task.isCancellationRequested()).isTrue();
        client.close();
    }

    @Test
    void resumesExistingThread() throws IOException {
        Path arguments = tempDir.resolve("resume-arguments.txt");
        Path cli = script("""
                #!/bin/sh
                printf '%%s\n' "$@" > '%s'
                cat >/dev/null
                printf '%%s\n' \\
                  '{"type":"thread.started","thread_id":"thread-123"}' \\
                  '{"type":"item.completed","item":{"type":"agent_message","text":"continued"}}'
                """.formatted(arguments));
        CodexCliProperties properties = new CodexCliProperties();
        properties.setExecutable(cli.toString());

        CodexResponse response = new LocalCodexClient(properties, new ObjectMapper())
                .resume("thread-123", "continue");

        assertThat(response.output()).isEqualTo("continued");
        assertThat(Files.readAllLines(arguments)).containsExactly(
                "exec", "resume", "--json", "thread-123", "-");
    }

    @Test
    void deserializesSchemaConstrainedResponse() throws IOException {
        Path schema = tempDir.resolve("result.schema.json");
        Files.writeString(schema, "{\"type\":\"object\"}");
        Path arguments = tempDir.resolve("schema-arguments.txt");
        Path cli = script("""
                #!/bin/sh
                printf '%%s\n' "$@" > '%s'
                cat >/dev/null
                printf '%%s\n' \\
                  '{"type":"item.completed","item":{"type":"agent_message","text":"{\\\"answer\\\":42}"}}'
                """.formatted(arguments));
        CodexCliProperties properties = new CodexCliProperties();
        properties.setExecutable(cli.toString());
        CodexRequest request = CodexRequest.builder("answer")
                .outputSchema(schema)
                .build();

        CodexStructuredResponse<StructuredResult> response =
                new LocalCodexClient(properties, new ObjectMapper()).execute(request, StructuredResult.class);

        assertThat(response.value().answer()).isEqualTo(42);
        assertThat(Files.readAllLines(arguments)).containsSubsequence(
                "--output-schema", schema.toAbsolutePath().toString(), "-");
    }

    private record StructuredResult(int answer) { }

    private Path script(String content) throws IOException {
        Path file = tempDir.resolve("codex-" + System.nanoTime());
        Files.writeString(file, content);
        Files.setPosixFilePermissions(file, Set.of(
                java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                java.nio.file.attribute.PosixFilePermission.OWNER_WRITE,
                java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE));
        return file;
    }
}
