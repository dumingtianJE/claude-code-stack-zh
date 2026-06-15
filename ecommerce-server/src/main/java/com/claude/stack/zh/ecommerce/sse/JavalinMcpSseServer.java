package com.claude.stack.zh.ecommerce.sse;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.sse.SseClient;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * 轻量级 MCP SSE 服务器 — 基于 Javalin。
 *
 * <p>实现 MCP JSON-RPC 协议，通过 HTTP SSE 传输，支持 Docker 容器间通信。
 * <ul>
 *   <li>GET /sse  — SSE 长连接（server→client）</li>
 *   <li>POST /mcp/message — JSON-RPC 请求入口（client→server）</li>
 * </ul>
 */
public class JavalinMcpSseServer {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final String serverName;
    private final String serverVersion;
    private final List<Map<String, Object>> toolSchemas = new ArrayList<>();
    private final Map<String, Function<Map<String, Object>, String>> toolHandlers = new LinkedHashMap<>();
    private final Map<String, SseClient> sessions = new ConcurrentHashMap<>();
    private Javalin app;

    public JavalinMcpSseServer(String serverName, String serverVersion) {
        this.serverName = serverName;
        this.serverVersion = serverVersion;
    }

    /**
     * 注册一个工具。
     *
     * @param name        工具名
     * @param description 工具描述
     * @param inputSchema JSON Schema 字符串
     * @param handler     参数 Map → 结果文本
     */
    public void addTool(String name, String description, String inputSchema,
                        Function<Map<String, Object>, String> handler) {
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("name", name);
        tool.put("description", description);
        try {
            tool.put("inputSchema", JSON.readValue(inputSchema, Map.class));
        } catch (Exception e) {
            tool.put("inputSchema", Map.of("type", "object", "properties", Map.of()));
        }
        toolSchemas.add(tool);
        toolHandlers.put(name, handler);
    }

    /**
     * 启动 SSE 服务器。
     *
     * @param port 监听端口
     */
    public void start(int port) {
        app = Javalin.create(config -> {
            config.plugins.enableCors(cors -> cors.add(it -> it.anyHost()));
        });

        app.sse("/sse", this::handleSse);
        app.post("/mcp/message", this::handleMessage);

        // 健康检查端点
        app.get("/health", ctx -> ctx.result("OK"));

        app.start(port);
        System.err.println("[" + serverName + "] SSE 模式启动，端口: " + port);
        System.err.println("[" + serverName + "] SSE 端点: http://0.0.0.0:" + port + "/sse");
    }

    /**
     * 阻塞等待（保持主线程存活）。
     */
    public void join() throws InterruptedException {
        Thread.currentThread().join();
    }

    /**
     * 停止服务器。
     */
    public void stop() {
        if (app != null) {
            app.stop();
        }
    }

    // ──────────────────────────────────────────────────────────
    //  SSE 连接处理
    // ──────────────────────────────────────────────────────────

    private void handleSse(SseClient sse) {
        String sessionId = UUID.randomUUID().toString();
        sessions.put(sessionId, sse);
        System.err.println("[" + serverName + "] 客户端连接: " + sessionId);

        // 发送 endpoint 事件，告知客户端消息投递地址
        sse.sendEvent("endpoint", "/mcp/message?sessionId=" + sessionId);

        sse.onClose(() -> {
            sessions.remove(sessionId);
            System.err.println("[" + serverName + "] 客户端断开: " + sessionId);
        });

        // 保持连接（阻塞直到客户端断开）
        sse.keepAlive();
    }

    // ──────────────────────────────────────────────────────────
    //  JSON-RPC 消息处理
    // ──────────────────────────────────────────────────────────

    private void handleMessage(Context ctx) {
        String sessionId = ctx.queryParam("sessionId");
        SseClient sse = sessionId != null ? sessions.get(sessionId) : null;

        Map<String, Object> request;
        try {
            request = JSON.readValue(ctx.body(), Map.class);
        } catch (Exception e) {
            ctx.status(400).json(Map.of("error", "Invalid JSON"));
            return;
        }

        String method = (String) request.get("method");
        Object id = request.get("id");

        if (method == null) {
            // 通知（无 id），直接接受
            ctx.status(202).result("");
            return;
        }

        Map<String, Object> response = switch (method) {
            case "initialize" -> handleInitialize(id, request);
            case "tools/list" -> handleToolsList(id);
            case "tools/call" -> handleToolsCall(id, request);
            case "ping" -> handlePing(id);
            default -> jsonRpcError(id, -32601, "Method not found: " + method);
        };

        // 通过 SSE 发送响应
        if (sse != null) {
            try {
                String responseJson = JSON.writeValueAsString(response);
                sse.sendEvent("message", responseJson);
            } catch (Exception e) {
                System.err.println("[" + serverName + "] SSE 发送失败: " + e.getMessage());
            }
        }

        // HTTP 响应（SSE 模式返回 202，结果通过 SSE 事件传递）
        ctx.status(202).result("");
    }

    private Map<String, Object> handleInitialize(Object id, Map<String, Object> request) {
        Map<String, Object> serverInfo = Map.of(
                "name", serverName,
                "version", serverVersion
        );
        Map<String, Object> capabilities = Map.of(
                "tools", Map.of("listChanged", false)
        );
        return jsonRpcResponse(id, Map.of(
                "protocolVersion", "2024-11-05",
                "serverInfo", serverInfo,
                "capabilities", capabilities
        ));
    }

    private Map<String, Object> handleToolsList(Object id) {
        return jsonRpcResponse(id, Map.of("tools", toolSchemas));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> handleToolsCall(Object id, Map<String, Object> request) {
        Map<String, Object> params = (Map<String, Object>) request.getOrDefault("params", Map.of());
        String toolName = (String) params.get("name");
        Map<String, Object> arguments = (Map<String, Object>) params.getOrDefault("arguments", Map.of());

        Function<Map<String, Object>, String> handler = toolHandlers.get(toolName);
        if (handler == null) {
            return jsonRpcError(id, -32602, "Unknown tool: " + toolName);
        }

        try {
            String resultText = handler.apply(arguments);
            List<Map<String, Object>> content = List.of(
                    Map.of("type", "text", "text", resultText)
            );
            return jsonRpcResponse(id, Map.of("content", content, "isError", false));
        } catch (Exception e) {
            List<Map<String, Object>> content = List.of(
                    Map.of("type", "text", "text", "[ERROR] " + e.getMessage())
            );
            return jsonRpcResponse(id, Map.of("content", content, "isError", true));
        }
    }

    private Map<String, Object> handlePing(Object id) {
        return jsonRpcResponse(id, Map.of());
    }

    // ──────────────────────────────────────────────────────────
    //  JSON-RPC 辅助方法
    // ──────────────────────────────────────────────────────────

    private Map<String, Object> jsonRpcResponse(Object id, Object result) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);
        response.put("result", result);
        return response;
    }

    private Map<String, Object> jsonRpcError(Object id, int code, String message) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);
        response.put("error", Map.of("code", code, "message", message));
        return response;
    }
}
