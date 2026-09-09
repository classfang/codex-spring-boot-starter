package cn.junki.codex.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import cn.junki.codex.CodexClient;
import cn.junki.codex.internal.LocalCodexClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Auto-configuration that exposes a local {@link CodexClient} when Codex CLI
 * integration is enabled.
 *
 * @author Junki
 */
@AutoConfiguration
@EnableConfigurationProperties(CodexCliProperties.class)
@ConditionalOnProperty(prefix = "codex.cli", name = "enabled", matchIfMissing = true)
public class CodexAutoConfiguration {

    /** Creates the Codex CLI auto-configuration. */
    public CodexAutoConfiguration() {
    }

    /**
     * Creates the default synchronous Codex client.
     *
     * @param properties external Codex CLI settings
     * @param objectMapper JSON parser used for CLI JSONL events
     * @return the default Codex client
     */
    @Bean
    @ConditionalOnMissingBean
    public CodexClient codexClient(CodexCliProperties properties, ObjectMapper objectMapper) {
        return new LocalCodexClient(properties, objectMapper);
    }
}
