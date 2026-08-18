<p align="center">
  <img src="docs/images/codex-spring-logo.png" alt="Codex and Spring Boot combined logo" width="560">
</p>

<p align="center">
  <strong>English</strong> | <a href="README.zh-CN.md">简体中文</a>
</p>

# codex-spring-boot-starter

Integrate the locally installed Codex CLI with Spring Boot through auto-configuration, with support for synchronous and asynchronous execution, streaming events, cancellation, thread resumption, and structured output.

## Requirements

- Java 17+
- Spring Boot 3.x
- The `codex` CLI is installed locally and authenticated (run `codex --version` to verify the installation)

## Installation

```xml
<dependency>
    <groupId>cn.junki</groupId>
    <artifactId>codex-spring-boot-starter</artifactId>
    <version>0.2.0</version>
</dependency>
```

## Quick Start

The starter automatically registers a `CodexClient` bean:

```java
import cn.junki.codex.CodexClient;
import cn.junki.codex.CodexResponse;
import org.springframework.stereotype.Service;

@Service
public class CodingService {
    private final CodexClient codexClient;

    public CodingService(CodexClient codexClient) {
        this.codexClient = codexClient;
    }

    public String runTask(String task) {
        CodexResponse response = codexClient.execute(task);
        return response.output();
    }
}
```

`execute` is synchronous. It sends the task to `codex exec --json` through stdin, waits for the process to finish, and returns the final agent response. `CodexResponse` also contains the thread ID, token usage, elapsed time, and raw JSONL events.

## Asynchronous Execution and Cancellation

Use `submit` when a task should not block the calling thread. The returned task
exposes a `CompletableFuture` and can terminate the CLI process and its child
processes when cancelled:

```java
CodexTask task = codexClient.submit("Run the tests and fix any failures");

task.future().thenAccept(response -> System.out.println(response.output()));

// When the result is no longer needed:
task.cancel();
```

## Streaming Events

Both synchronous and asynchronous executions can report typed JSONL events as
soon as the CLI emits them:

```java
CodexResponse response = codexClient.execute(
        CodexRequest.builder("Refactor the service").build(),
        event -> {
            if (event instanceof CodexEvent.ItemCompleted completed) {
                System.out.println(completed.item());
            }
        });
```

Known event types are represented by `ThreadStarted`, `ItemStarted`,
`ItemCompleted`, and `TurnCompleted`. New or unrecognized CLI event types are
preserved as `CodexEvent.Other`, including their original JSON.

## Resume a Thread

Persisted Codex threads can be continued using the thread ID returned by an
earlier response:

```java
CodexResponse first = codexClient.execute("Inspect the failing tests");
CodexResponse next = codexClient.resume(
        first.threadId(),
        "Now implement the fixes you proposed");
```

The same behavior is available through
`CodexRequest.builder(prompt).threadId(threadId)` when request-level options are
needed.

## Structured Output

Provide a JSON Schema accepted by `codex exec --output-schema`, then ask the
client to deserialize the final response:

```java
record Analysis(String summary, List<String> findings) {}

CodexRequest request = CodexRequest.builder("Analyze this project")
        .outputSchema(Path.of("analysis.schema.json"))
        .build();

CodexStructuredResponse<Analysis> result =
        codexClient.execute(request, Analysis.class);

Analysis analysis = result.value();
CodexResponse rawResponse = result.response();
```

## Configuration

```yaml
codex:
  cli:
    enabled: true
    executable: codex
    working-directory: /path/to/project
    timeout: 10m
    model: gpt-5.2-codex        # Optional; uses the CLI configuration by default
    profile: work              # Optional
    sandbox: workspace-write   # read-only / workspace-write / danger-full-access
    ephemeral: false
    skip-git-repo-check: false
    additional-arguments: []
    environment: {}
```

Common options can also be overridden for an individual task:

```java
CodexResponse response = codexClient.execute(CodexRequest.builder("Fix the tests and explain the cause")
        .workingDirectory(Path.of("/path/to/project"))
        .timeout(Duration.ofMinutes(20))
        .sandbox(CodexSandbox.WORKSPACE_WRITE)
        .ephemeral(true)
        .build());
```

A `CodexCliException` is thrown if the CLI cannot be started, returns a non-zero exit code, times out, or produces malformed output. For non-zero exits, use `getExitCode()` and `getStandardError()` to inspect the failure.

## Build and Test

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn clean verify
```

The test suite uses a temporary fake CLI, so it does not submit real Codex tasks or consume API quota.

To run the real CLI integration test, the local Codex CLI must be authenticated and have network access:

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) \
  mvn -Dcodex.integration-test=true \
  -Dtest=CodexCliIntegrationTest test
```

This test submits `How's the weather in Beijing today?` to the local Codex CLI and verifies that both the final response and thread ID are non-empty. It is not included in the default `mvn test` run.

## Project-Level Maven Configuration

The project selects `.mvn/settings.xml` through `.mvn/maven.config`. Maven commands run in this project therefore do not read or modify `~/.m2/settings.xml` in the user's home directory.

Central Portal credentials are provided through environment variables, so no plaintext tokens are stored in the configuration:

```bash
export CENTRAL_USERNAME='Central Portal token username'
export CENTRAL_PASSWORD='Central Portal token password'
mvn -Prelease clean deploy
```

The credentials can also be scoped to a single command:

```bash
CENTRAL_USERNAME='username' CENTRAL_PASSWORD='password' \
  mvn -Prelease clean deploy
```

The `release` profile builds the main, source, and Javadoc JARs, signs them with the local GPG key, and uploads the bundle to `https://central.sonatype.com`. After Portal validation succeeds, the current configuration waits for manual publication instead of releasing automatically:

```bash
# Validate release artifacts without signing or uploading
mvn -Prelease -Dgpg.skip=true clean verify

# Upload the release bundle
CENTRAL_USERNAME='username' CENTRAL_PASSWORD='password' \
  mvn -Prelease clean deploy
```

After the upload completes, review the validation result on the Central Portal Deployments page and click **Publish** manually.
