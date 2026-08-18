<p align="center">
  <img src="docs/images/codex-spring-logo.png" alt="Codex and Spring Boot combined logo" width="560">
</p>

# codex-spring-boot-starter

Invoke a locally installed and authenticated Codex CLI through Spring Boot's standard auto-configuration mechanism, wait for the task to complete, and retrieve the final response.

## Requirements

- Java 17+
- Spring Boot 3.x
- The `codex` CLI is installed locally and authenticated (run `codex --version` to verify the installation)

## Installation

```xml
<dependency>
    <groupId>cn.junki</groupId>
    <artifactId>codex-spring-boot-starter</artifactId>
    <version>0.1.0</version>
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

## Example Application

The standalone [`example`](example) application imports the published `0.1.0`
artifact and demonstrates normal constructor injection of the auto-configured
`CodexClient` in a Spring service:

```bash
cd example
mvn spring-boot:run
```

Submit a task after the application starts:

```bash
curl --request POST http://localhost:8080/codex/execute \
  --header 'Content-Type: application/json' \
  --data '{"prompt":"How is the weather in Beijing today?"}'
```

The example is deliberately not declared as a Maven submodule, so it is not
built, packaged, signed, or uploaded when the starter is released.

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
