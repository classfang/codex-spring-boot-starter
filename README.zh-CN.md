<p align="center">
  <img src="docs/images/codex-spring-logo.png" alt="Codex 与 Spring Boot 组合标志" width="560">
</p>

<p align="center">
  <a href="README.md">English</a> | <strong>简体中文</strong>
</p>

# codex-spring-boot-starter

通过 Spring Boot 自动配置集成本地 Codex CLI，支持同步与异步执行、流式事件、任务取消、会话恢复和结构化输出。

## 环境要求

- Java 17+
- Spring Boot 3.x
- 本地已安装并登录 `codex` CLI（可运行 `codex --version` 验证安装）

## 安装

```xml
<dependency>
    <groupId>cn.junki</groupId>
    <artifactId>codex-spring-boot-starter</artifactId>
    <version>0.2.0</version>
</dependency>
```

## 快速开始

Starter 会自动注册一个 `CodexClient` Bean：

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

`execute` 是同步方法。它通过标准输入将任务发送给 `codex exec --json`，等待进程执行完成并返回智能体的最终响应。`CodexResponse` 还包含线程 ID、Token 用量、执行耗时和原始 JSONL 事件。

## 异步执行与取消

当任务不应阻塞调用线程时，可以使用 `submit`。返回的任务对象提供一个 `CompletableFuture`，取消任务时会终止 CLI 进程及其子进程：

```java
CodexTask task = codexClient.submit("运行测试并修复所有失败项");

task.future().thenAccept(response -> System.out.println(response.output()));

// 不再需要执行结果时：
task.cancel();
```

## 流式事件

同步和异步执行都可以在 CLI 产生事件后立即接收类型化 JSONL 事件：

```java
CodexResponse response = codexClient.execute(
        CodexRequest.builder("重构该服务").build(),
        event -> {
            if (event instanceof CodexEvent.ItemCompleted completed) {
                System.out.println(completed.item());
            }
        });
```

已知事件类型包括 `ThreadStarted`、`ItemStarted`、`ItemCompleted` 和 `TurnCompleted`。对于新增或尚未识别的 CLI 事件类型，客户端会将其保留为 `CodexEvent.Other`，其中包含原始 JSON 数据。

## 恢复线程

可以使用之前响应中返回的线程 ID 继续已持久化的 Codex 线程：

```java
CodexResponse first = codexClient.execute("检查失败的测试");
CodexResponse next = codexClient.resume(
        first.threadId(),
        "现在实现你刚才提出的修复方案");
```

需要设置请求级参数时，也可以使用 `CodexRequest.builder(prompt).threadId(threadId)` 获得相同效果。

## 结构化输出

提供一个可被 `codex exec --output-schema` 接受的 JSON Schema，然后让客户端将最终响应反序列化为 Java 类型：

```java
record Analysis(String summary, List<String> findings) {}

CodexRequest request = CodexRequest.builder("分析这个项目")
        .outputSchema(Path.of("analysis.schema.json"))
        .build();

CodexStructuredResponse<Analysis> result =
        codexClient.execute(request, Analysis.class);

Analysis analysis = result.value();
CodexResponse rawResponse = result.response();
```

## 配置

```yaml
codex:
  cli:
    enabled: true
    executable: codex
    working-directory: /path/to/project
    timeout: 10m
    model: gpt-5.2-codex        # 可选；默认使用 CLI 配置
    profile: work              # 可选
    sandbox: workspace-write   # read-only / workspace-write / danger-full-access
    ephemeral: false
    skip-git-repo-check: false
    additional-arguments: []
    environment: {}
```

也可以针对单个任务覆盖常用配置：

```java
CodexResponse response = codexClient.execute(CodexRequest.builder("修复测试并解释原因")
        .workingDirectory(Path.of("/path/to/project"))
        .timeout(Duration.ofMinutes(20))
        .sandbox(CodexSandbox.WORKSPACE_WRITE)
        .ephemeral(true)
        .build());
```

如果 CLI 无法启动、返回非零退出码、执行超时或输出格式错误，客户端会抛出 `CodexCliException`。对于非零退出码，可以使用 `getExitCode()` 和 `getStandardError()` 检查失败原因。

## 构建与测试

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn clean verify
```

测试套件使用临时的模拟 CLI，因此不会提交真实 Codex 任务或消耗 API 配额。

如需运行真实 CLI 集成测试，本地 Codex CLI 必须已完成身份验证并且能够访问网络：

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) \
  mvn -Dcodex.integration-test=true \
  -Dtest=CodexCliIntegrationTest test
```

该测试会向本地 Codex CLI 提交 `How's the weather in Beijing today?`，并验证最终响应和线程 ID 均不为空。默认执行 `mvn test` 时不会运行该测试。

## 项目级 Maven 配置

项目通过 `.mvn/maven.config` 选择 `.mvn/settings.xml`，因此在本项目中运行 Maven 命令时，不会读取或修改用户主目录中的 `~/.m2/settings.xml`。

Central Portal 凭据通过环境变量传入，配置中不会保存明文 Token：

```bash
export CENTRAL_USERNAME='Central Portal Token 用户名'
export CENTRAL_PASSWORD='Central Portal Token 密码'
mvn -Prelease clean deploy
```

也可以将凭据限制在单次命令中：

```bash
CENTRAL_USERNAME='username' CENTRAL_PASSWORD='password' \
  mvn -Prelease clean deploy
```

`release` Profile 会构建主 JAR、源码 JAR 和 Javadoc JAR，使用本地 GPG 密钥签名，并将制品上传至 `https://central.sonatype.com`。Portal 验证通过后，当前配置会等待手动发布，不会自动公开制品：

```bash
# 验证发布制品，但不签名或上传
mvn -Prelease -Dgpg.skip=true clean verify

# 上传发布包
CENTRAL_USERNAME='username' CENTRAL_PASSWORD='password' \
  mvn -Prelease clean deploy
```

上传完成后，请在 Central Portal 的 Deployments 页面查看验证结果，并手动点击 **Publish**。
