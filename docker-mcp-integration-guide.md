# Docker 环境下 LangChain4j 智能体接入 MCP 服务指南

本文档指导你的 `langchain4j-agent-demo` 项目如何调用 `biz-integration-server` 提供的 MCP 工具。

---

## 1. 架构说明

```
┌─────────────────────────┐       stdin/stdout       ┌──────────────────────────────┐
│  langchain4j-agent-demo │ ◄───────────────────────► │  biz-integration-server      │
│  (你的 Java 智能体)      │       MCP 协议            │  (MCP Server, 子进程)         │
│                         │                           │                              │
│  包含:                   │                           │  提供 4 个 MCP 工具:           │
│  - LLM 调用              │                           │  - weather_now               │
│  - MCP Client            │                           │  - weather_forecast          │
│  - Tool 编排             │                           │  - biz_query                 │
│                          │                           │  - biz_create                │
└─────────────────────────┘                           └──────────────────────────────┘
```

**核心原理**：智能体以 **子进程** 方式启动 MCP Server JAR，通过 stdin/stdout 进行 JSON-RPC 通信。

---

## 2. 准备工作

### 2.1 获取 MCP Server JAR

**方式 A：从 Docker 镜像中提取 JAR**

```bash
# 从已构建的镜像中复制 JAR 文件
docker create --name temp biz-integration-server:0.1.0
docker cp temp:/app/biz-integration-server.jar ./lib/biz-integration-server.jar
docker rm temp
```

**方式 B：本地 Maven 构建**

```bash
cd D:\workspace\claude-code-stack-zh-main
mvn clean package -DskipTests -pl biz-integration-server -am
# JAR 位于: biz-integration-server/target/biz-integration-server-0.1.0.jar
```

将 JAR 放到你智能体项目的 `lib/` 目录（或任意固定路径）。

### 2.2 环境变量配置

| 变量 | 说明 | 默认值 |
|------|------|--------|
| `MCP_SERVER_JAR` | MCP Server JAR 绝对路径 | `./lib/biz-integration-server.jar` |
| `QWEATHER_API_KEY` | 和风天气 API Key | 已内置 |
| `BIZ_API_BASE_URL` | 第三方业务 API 地址 | `http://localhost:8080` |
| `BIZ_API_TOKEN` | 认证令牌 | 空 |

---

## 3. 方式一：MCP Client 直接调用（推荐）

### 3.1 添加 Maven 依赖

在你的 `langchain4j-agent-demo` 项目 `pom.xml` 中：

```xml
<!-- MCP Java SDK（Client 侧） -->
<dependency>
    <groupId>io.modelcontextprotocol.sdk</groupId>
    <artifactId>mcp</artifactId>
    <version>0.10.0</version>
</dependency>

<!-- Jackson JSON（MCP 通信需要） -->
<dependency>
    <groupId>com.fasterxml.jackson.core</groupId>
    <artifactId>jackson-databind</artifactId>
    <version>2.17.0</version>
</dependency>
```

### 3.2 MCP Client 封装类

```java
package your.agent.mcp;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.spec.McpSchema.*;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * MCP 工具调用客户端
 * 以子进程方式启动 MCP Server，通过 stdio 通信。
 */
public class McpToolClient implements AutoCloseable {

    private Process serverProcess;
    private McpSyncClient client;

    /**
     * 启动 MCP Server 并建立连接。
     *
     * @param jarPath MCP Server JAR 的绝对路径
     */
    public void connect(String jarPath) throws IOException {
        // 1. 启动 MCP Server 子进程
        ProcessBuilder pb = new ProcessBuilder("java", "-jar", jarPath);
        pb.environment().putAll(System.getenv()); // 透传环境变量
        pb.redirectErrorStream(false); // stderr 不合并，避免干扰 stdout
        this.serverProcess = pb.start();

        // 2. 创建 stdio 传输层
        StdioClientTransport transport = new StdioClientTransport(serverProcess);

        // 3. 创建同步客户端并初始化
        this.client = McpClient.sync(transport).build();
        client.initialize();
    }

    /**
     * 列出所有可用工具。
     */
    public List<Tool> listTools() {
        return client.listTools().tools();
    }

    /**
     * 获取所有工具描述（注入到 LLM System Prompt）。
     */
    public String getToolDescriptions() {
        StringBuilder sb = new StringBuilder("你可以使用以下工具：\n\n");
        for (Tool tool : listTools()) {
            sb.append("### ").append(tool.name()).append("\n");
            sb.append(tool.description()).append("\n");
            sb.append("参数 Schema: ").append(tool.inputSchema()).append("\n\n");
        }
        return sb.toString();
    }

    /**
     * 调用指定工具。
     *
     * @param toolName 工具名称
     * @param args     参数 Map
     * @return 文本结果
     */
    public String callTool(String toolName, Map<String, Object> args) {
        CallToolResult result = client.callTool(toolName, args);

        // 提取文本内容
        return result.content().stream()
                .filter(c -> c instanceof TextContent)
                .map(c -> ((TextContent) c).text())
                .collect(Collectors.joining("\n"));
    }

    /**
     * 判断调用结果是否有错误。
     */
    public boolean hasError(CallToolResult result) {
        return result.isError() != null && result.isError();
    }

    @Override
    public void close() {
        if (client != null) {
            try { client.close(); } catch (Exception ignored) {}
        }
        if (serverProcess != null) {
            serverProcess.destroyForcibly();
        }
    }
}
```

### 3.3 在 LangChain4j Agent 中使用

```java
package your.agent;

import your.agent.mcp.McpToolClient;

import java.util.Map;

public class AgentWithMcpTools {

    private final McpToolClient mcpClient;

    public AgentWithMcpTools() throws Exception {
        mcpClient = new McpToolClient();

        // JAR 路径（可通过环境变量或配置指定）
        String jarPath = System.getenv().getOrDefault(
                "MCP_SERVER_JAR",
                "D:/workspace/claude-code-stack-zh-main/biz-integration-server/target/biz-integration-server-0.1.0.jar"
        );
        mcpClient.connect(jarPath);
    }

    /**
     * 获取工具描述，注入到 LLM 的 System Prompt。
     */
    public String getSystemPrompt() {
        return """
                你是一个智能助手，可以帮用户查询天气、管理业务数据。
                
                """ + mcpClient.getToolDescriptions();
    }

    /**
     * 执行工具调用（由 LLM 决策后调用）。
     */
    public String executeToolCall(String toolName, Map<String, Object> args) {
        return mcpClient.callTool(toolName, args);
    }

    public void shutdown() {
        mcpClient.close();
    }
}
```

### 3.4 调用示例

```java
AgentWithMcpTools agent = new AgentWithMcpTools();

// ── 查询实时天气 ──
String weather = agent.executeToolCall("weather_now", Map.of(
    "location", "北京"
));
System.out.println(weather);
// 输出: 实时天气（更新时间: ...）温度: 28°C ...

// ── 查询 7 天预报 ──
String forecast = agent.executeToolCall("weather_forecast", Map.of(
    "location", "上海",
    "days", 7
));
System.out.println(forecast);

// ── 查询业务数据 ──
String data = agent.executeToolCall("biz_query", Map.of(
    "id", "ORDER-12345"
));

// ── 创建业务数据 ──
String created = agent.executeToolCall("biz_create", Map.of(
    "name", "新订单",
    "content", "客户张三，产品A，数量10"
));

agent.shutdown();
```

---

## 4. 方式二：Docker 容器间调用

如果你的智能体运行在 Docker 容器中，需要在容器内启动 MCP Server 子进程。

### 4.1 修改你的智能体 Dockerfile

```dockerfile
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# 复制你的智能体 JAR
COPY target/langchain4j-agent-demo.jar /app/agent.jar

# 复制 MCP Server JAR（从本地构建产物）
COPY lib/biz-integration-server.jar /app/mcp-servers/biz-integration-server.jar

# 环境变量
ENV MCP_SERVER_JAR=/app/mcp-servers/biz-integration-server.jar
ENV QWEATHER_API_KEY=5eab4a929a6e49a787d2aa8450bee519

ENTRYPOINT ["java", "-jar", "/app/agent.jar"]
```

### 4.2 更新 docker-compose.yml

将你的智能体和 MCP 服务整合到一个 compose 文件：

```yaml
services:

  # ── 你的智能体 ──
  langchain4j-agent:
    build:
      context: .
      dockerfile: Dockerfile
    image: langchain4j-agent-demo:latest
    container_name: langchain4j-agent-demo
    environment:
      - MCP_SERVER_JAR=/app/mcp-servers/biz-integration-server.jar
      - QWEATHER_API_KEY=${QWEATHER_API_KEY:-5eab4a929a6e49a787d2aa8450bee519}
      - BIZ_API_BASE_URL=${BIZ_API_BASE_URL:-http://localhost:8080}
      - BIZ_API_TOKEN=${BIZ_API_TOKEN:-}
    stdin_open: true
    tty: true
```

### 4.3 提取 JAR 并构建

```bash
# 1. 从 MCP 镜像提取 JAR
docker create --name temp biz-integration-server:0.1.0
docker cp temp:/app/biz-integration-server.jar ./lib/biz-integration-server.jar
docker rm temp

# 2. 构建你的智能体镜像（包含 MCP JAR）
docker build -t langchain4j-agent-demo .

# 3. 启动
docker compose up -d
```

---

## 5. 可用工具清单

| 工具名 | 参数 | 说明 |
|--------|------|------|
| `weather_now` | `location`(string, 必填) | 查询实时天气 |
| `weather_forecast` | `location`(string, 必填), `days`(int, 可选, 默认3) | 查询多日天气预报 |
| `biz_query` | `id`(string, 必填) | 查询业务数据 |
| `biz_create` | `name`(string, 必填), `content`(string, 必填) | 创建业务数据 |

---

## 6. 常见问题

### Q: 子进程方式 vs Docker exec 方式？

| | 子进程 (推荐) | docker exec |
|---|---|---|
| 延迟 | 低（直接进程通信） | 较高（经过 Docker daemon） |
| 复杂度 | 低 | 高 |
| 适用场景 | 同一容器内 | 跨容器 |

**推荐**：将 MCP Server JAR 打包进智能体镜像，以子进程方式调用。

### Q: MCP Server 子进程崩溃怎么办？

```java
// 建议增加重连机制
public String callToolWithRetry(String toolName, Map<String, Object> args, int maxRetries) {
    for (int i = 0; i < maxRetries; i++) {
        try {
            return mcpClient.callTool(toolName, args);
        } catch (Exception e) {
            if (i == maxRetries - 1) throw e;
            // 重连
            mcpClient.close();
            mcpClient.connect(jarPath);
        }
    }
    return "工具调用失败";
}
```

### Q: 如何在 LangChain4j 的 Tool Specification 中注册 MCP 工具？

```java
// 将 MCP 工具转换为 LangChain4j 的 ToolSpecification
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.agent.tool.JsonObjectSchema;

for (McpSchema.Tool mcpTool : mcpClient.listTools()) {
    ToolSpecification spec = ToolSpecification.builder()
        .name(mcpTool.name())
        .description(mcpTool.description())
        .parameters(JsonObjectSchema.fromJson(mcpTool.inputSchema()))
        .build();
    // 注册到 LangChain4j 的 tool provider
}
```

### Q: 日志输出到哪里？

MCP Server 的日志输出到 **stderr**（不影响 stdin/stdout 通信）。在智能体中可以读取：

```java
// 读取 MCP Server 的 stderr 日志
BufferedReader errReader = new BufferedReader(
    new InputStreamReader(serverProcess.getErrorStream())
);
new Thread(() -> {
    String line;
    while ((line = errReader.readLine()) != null) {
        System.err.println("[MCP] " + line);
    }
}).start();
```

---

## 7. 快速验证

在终端中直接测试 MCP Server 是否正常：

```bash
# 交互式启动（发送 MCP initialize 请求）
echo '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"test","version":"1.0"}}}' | docker run -i --rm biz-integration-server:0.1.0

# 预期返回包含 serverInfo 的 JSON 响应
```
