package cn.junki.codex.autoconfigure;

import cn.junki.codex.CodexClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class CodexAutoConfigurationTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(JacksonAutoConfiguration.class)
            .withConfiguration(org.springframework.boot.autoconfigure.AutoConfigurations.of(CodexAutoConfiguration.class));

    @Test
    void createsClientByDefaultAndBindsProperties() {
        contextRunner.withPropertyValues("codex.cli.timeout=30s", "codex.cli.model=test-model")
                .run(context -> {
                    assertThat(context).hasSingleBean(CodexClient.class);
                    assertThat(context.getBean(CodexCliProperties.class).getTimeout()).hasSeconds(30);
                    assertThat(context.getBean(CodexCliProperties.class).getModel()).isEqualTo("test-model");
                });
    }

    @Test
    void canBeDisabled() {
        contextRunner.withPropertyValues("codex.cli.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(CodexClient.class));
    }
}
