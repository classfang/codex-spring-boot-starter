package cn.junki.codex.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import cn.junki.codex.CodexCliException;
import cn.junki.codex.CodexRequest;
import cn.junki.codex.CodexResponse;
import cn.junki.codex.autoconfigure.CodexCliProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;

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
