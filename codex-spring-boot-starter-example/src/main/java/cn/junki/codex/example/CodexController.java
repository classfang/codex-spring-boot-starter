package cn.junki.codex.example;

import cn.junki.codex.CodexClient;
import cn.junki.codex.CodexRequest;
import cn.junki.codex.CodexResponse;
import cn.junki.codex.CodexTask;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * Codex 功能演示 Controller
 */
@RestController
@RequestMapping("/api/codex")
public class CodexController {

    private final CodexClient codexClient;

    public CodexController(CodexClient codexClient) {
        this.codexClient = codexClient;
    }

    /**
     * 同步执行 Codex 任务
     *
     * @param request 请求体包含 task 字段
     * @return 执行结果
     */
    @PostMapping("/execute")
    public ResponseEntity<Map<String, Object>> execute(@RequestBody Map<String, String> request) {
        String task = request.get("task");
        if (task == null || task.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "task 字段不能为空"));
        }

        try {
            CodexResponse response = codexClient.execute(task);
            
            Map<String, Object> result = new HashMap<>();
            result.put("output", response.output());
            result.put("threadId", response.threadId());
            result.put("usage", response.usage());
            result.put("duration", response.duration());
            
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 异步提交 Codex 任务
     *
     * @param request 请求体包含 task 字段
     * @return 任务 ID
     */
    @PostMapping("/submit")
    public ResponseEntity<Map<String, Object>> submit(@RequestBody Map<String, String> request) {
        String task = request.get("task");
        if (task == null || task.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "task 字段不能为空"));
        }

        try {
            CodexTask codexTask = codexClient.submit(task);
            
            // 设置异步回调
            codexTask.future().thenAccept(response -> {
                System.out.println("任务完成: " + response.output());
            }).exceptionally(ex -> {
                System.err.println("任务执行失败: " + ex.getMessage());
                return null;
            });
            
            Map<String, Object> result = new HashMap<>();
            result.put("message", "任务已提交");
            result.put("status", "异步执行中");
            
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 使用流式事件执行任务
     *
     * @param request 请求体包含 task 字段
     * @return 执行结果
     */
    @PostMapping("/execute-with-events")
    public ResponseEntity<Map<String, Object>> executeWithEvents(@RequestBody Map<String, String> request) {
        String task = request.get("task");
        if (task == null || task.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "task 字段不能为空"));
        }

        try {
            CodexResponse response = codexClient.execute(
                    CodexRequest.builder(task).build(),
                    event -> System.out.println("事件: " + event)
            );
            
            Map<String, Object> result = new HashMap<>();
            result.put("output", response.output());
            result.put("threadId", response.threadId());
            result.put("message", "已接收并处理所有事件");
            
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 健康检查端点
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "message", "Codex Spring Boot Starter Example 运行正常"
        ));
    }
}
