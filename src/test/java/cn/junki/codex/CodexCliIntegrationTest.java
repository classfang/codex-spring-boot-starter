package cn.junki.codex;

import cn.junki.codex.autoconfigure.CodexCliProperties;
import cn.junki.codex.internal.LocalCodexClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Calls the real, locally installed Codex CLI. Enable explicitly because it
 * requires a working Codex installation, authentication, and network access.
 */
@EnabledIfSystemProperty(named = "codex.integration-test", matches = "true")
class CodexCliIntegrationTest {

    @Test
    void asksForTodaysWeatherInBeijing() {
        CodexCliProperties properties = new CodexCliProperties();
        properties.setWorkingDirectory(Path.of(".").toAbsolutePath().normalize());
        LocalCodexClient client = new LocalCodexClient(properties, new ObjectMapper());

        CodexResponse response = client.execute(CodexRequest
                .builder("How's the weather in Beijing today?")
                .timeout(Duration.ofMinutes(5))
                .sandbox(CodexSandbox.READ_ONLY)
                .ephemeral(true)
                .build());
        assertThat(response.output()).isNotBlank();
        assertThat(response.threadId()).isNotBlank();
    }
}
