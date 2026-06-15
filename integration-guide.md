# 智能体对接指南

本文档指导你编写的 Java 智能体如何对接本项目的 MCP Server 模块。

---

## 1. 项目概览

| 模块 | JAR 路径 | 功能 |
|------|---------|------|
| team-memory-server | `team-memory-server/target/team-memory-server-0.1.0.jar` | 团队记忆与架构决策的 CRUD |
| code-context-server | `code-context-server/target/code-context-server-0.1.0.jar` | 代码库索引与语义检索 |
| biz-integration-server | `biz-integration-server/target/biz-integration-server-0.1.0.jar` | 第三方业务系统集成 |
| ecommerce-server | `ecommerce-server/target/ecommerce-server-0.1.0.jar` | 电商多平台统一管理（拼多多/抖音/天猫/京东） |

**运行环境**：JDK 17+，Maven 3.8+

**构建命令**：
```bash
mvn clean package -DskipTests
```

---

## 2. 对接方式

提供两种对接方式，根据你的智能体需求选择：

| | 方式 A：MCP Client | 方式 B：直接依赖 |
|---|---|---|
| 适用场景 | 智能体动态调用多个工具 | 只需固定调用某几个方法 |
| 工具发现 | 自动发现所有已注册 Tool | 无，需硬编码 |
| 通信方式 | stdio（子进程） | JVM 内部调用 |
| 引入依赖 | MCP SDK（client 侧） | 直接依赖子模块 |

---

## 3. 方式 A：作为 MCP Client 调用

### 3.1 添加依赖

在你的智能体项目 `pom.xml` 中：

```xml
<dependency>
    <groupId>io.modelcontextprotocol.sdk</groupId>
    <artifactId>mcp</artifactId>
    <version>0.10.0</version>
</dependency>
<dependency>
    <groupId>com.fasterxml.jackson.core</groupId>
    <artifactId>jackson-databind</artifactId>
    <version>2.17.0</version>
</dependency>
```

### 3.2 核心代码

```java
package your.agent;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.spec.McpSchema.*;

import java.util.Map;

public class McpToolCaller {

    /**
     * 启动一个 MCP Server 并创建连接。
     *
     * @param jarPath MCP Server 的 JAR 绝对路径
     * @return MCP 同步客户端
     */
    public static McpSyncClient connect(String jarPath) {
        // 启动 MCP Server 作为子进程
        Process process = new ProcessBuilder("java", "-jar", jarPath)
                .redirectErrorStream(true) // stderr 合并到 stdout（调试用）
                .start();

        // 创建 stdio 传输层
        StdioClientTransport transport = new StdioClientTransport(process);

        // 创建同步客户端
        McpSyncClient client = McpClient.sync(transport).build();
        client.initialize();

        return client;
    }

    /**
     * 列出 Server 提供的所有工具。
     */
    public static ListToolsResult listTools(McpSyncClient client) {
        return client.listTools();
    }

    /**
     * 调用指定工具。
     *
     * @param client    MCP 客户端
     * @param toolName  工具名称，如 "add_team_memory"
     * @param arguments 工具参数 Map
     * @return 调用结果
     */
    public static CallToolResult callTool(McpSyncClient client,
                                          String toolName,
                                          Map<String, Object> arguments) {
        return client.callTool(toolName, arguments);
    }

    /**
     * 关闭连接。
     */
    public static void close(McpSyncClient client) {
        client.close();
    }
}
```

### 3.3 使用示例

```java
// ──── 1. 连接 team-memory-server ────
McpSyncClient memoryClient = McpToolCaller.connect(
    "D:/workspace/claude-code-stack-zh-main/team-memory-server/target/team-memory-server-0.1.0.jar"
);

// 查看可用工具
ListToolsResult tools = McpToolCaller.listTools(memoryClient);
tools.tools().forEach(t -> System.out.println(t.name() + ": " + t.description()));

// 新增团队记忆
McpToolCaller.callTool(memoryClient, "add_team_memory", Map.of(
    "project_name", "我的项目",
    "decision_content", "使用 Redis 做分布式缓存，MySQL 做持久化",
    "tags", "架构,缓存,Redis"
));

// 查询项目记忆
CallToolResult result = McpToolCaller.callTool(memoryClient, "get_project_memories", Map.of(
    "project_name", "我的项目"
));
result.content().forEach(c -> System.out.println(((TextContent) c).text()));

// 按标签搜索
McpToolCaller.callTool(memoryClient, "search_memories_by_tag", Map.of("tag", "Redis"));

// 删除记忆
McpToolCaller.callTool(memoryClient, "delete_team_memory", Map.of("memory_id", 1));

// ──── 2. 连接 code-context-server ────
McpSyncClient contextClient = McpToolCaller.connect(
    "D:/workspace/claude-code-stack-zh-main/code-context-server/target/code-context-server-0.1.0.jar"
);

// 索引代码库
McpToolCaller.callTool(contextClient, "index_codebase", Map.of(
    "dir_path", "D:/your-project/src"
));

// 语义搜索
CallToolResult searchResult = McpToolCaller.callTool(contextClient, "search_code_context", Map.of(
    "query", "用户登录认证逻辑",
    "top_k", 5
));
searchResult.content().forEach(c -> System.out.println(((TextContent) c).text()));

// ──── 3. 连接 biz-integration-server ────
McpSyncClient bizClient = McpToolCaller.connect(
    "D:/workspace/claude-code-stack-zh-main/biz-integration-server/target/biz-integration-server-0.1.0.jar"
);

// 查询业务数据
McpToolCaller.callTool(bizClient, "biz_query", Map.of("id", "ORDER-12345"));

// 创建业务数据
McpToolCaller.callTool(bizClient, "biz_create", Map.of(
    "name", "新订单",
    "content", "客户张三订购产品A，数量10"
));

// ──── 4. 连接 ecommerce-server ────
McpSyncClient ecomClient = McpToolCaller.connect(
    "D:/workspace/claude-code-stack-zh-main/ecommerce-server/target/ecommerce-server-0.1.0.jar"
);

// 查看平台配置状态
McpToolCaller.callTool(ecomClient, "ecom_platforms", Map.of());

// 查询拼多多订单列表（已付款）
CallToolResult ordersResult = McpToolCaller.callTool(ecomClient, "ecom_order_list", Map.of(
    "platform", "pdd",
    "status", "PAID",
    "page", 1,
    "page_size", 10
));
ordersResult.content().forEach(c -> System.out.println(((TextContent) c).text()));

// 查询订单详情
McpToolCaller.callTool(ecomClient, "ecom_order_detail", Map.of(
    "platform", "pdd",
    "order_id", "PDD20240601001"
));

// 查询商品列表
McpToolCaller.callTool(ecomClient, "ecom_product_list", Map.of(
    "platform", "douyin",
    "status", "LISTING",
    "keyword", "夏季新品"
));

// 更新商品价格（天猫）
McpToolCaller.callTool(ecomClient, "ecom_price_update", Map.of(
    "platform", "tmall",
    "product_id", "TM20240601001",
    "price", 199.00
));

// 商品上架
McpToolCaller.callTool(ecomClient, "ecom_product_status", Map.of(
    "platform", "jd",
    "product_id", "JD20240601001",
    "action", "listing"
));

// 查询库存
McpToolCaller.callTool(ecomClient, "ecom_inventory", Map.of(
    "platform", "pdd",
    "product_id", "PDD20240601001"
));

// 更新库存
McpToolCaller.callTool(ecomClient, "ecom_inventory_update", Map.of(
    "platform", "pdd",
    "product_id", "PDD20240601001",
    "quantity", 500
));

// 查询物流
McpToolCaller.callTool(ecomClient, "ecom_logistics", Map.of(
    "platform", "jd",
    "order_id", "JD20240601001"
));

// 查询店铺信息
McpToolCaller.callTool(ecomClient, "ecom_shop_info", Map.of(
    "platform", "douyin"
));

// ──── 关闭 ────
McpToolCaller.close(memoryClient);
McpToolCaller.close(contextClient);
McpToolCaller.close(bizClient);
McpToolCaller.close(ecomClient);
```

### 3.4 智能体集成模式

推荐在你的智能体中实现 **Tool Registry** 模式：

```java
public class AgentToolRegistry {
    private final Map<String, McpSyncClient> clients = new HashMap<>();
    private final Map<String, String> toolToClientMap = new HashMap<>();

    /**
     * 注册一个 MCP Server，自动发现其所有工具。
     */
    public void registerServer(String name, String jarPath) {
        McpSyncClient client = McpToolCaller.connect(jarPath);
        clients.put(name, client);

        // 自动注册该 Server 的所有工具
        client.listTools().tools().forEach(tool -> {
            toolToClientMap.put(tool.name(), name);
        });
    }

    /**
     * 智能体根据 AI 决策调用工具。
     */
    public String execute(String toolName, Map<String, Object> args) {
        String serverName = toolToClientMap.get(toolName);
        if (serverName == null) {
            return "未知工具: " + toolName;
        }

        McpSyncClient client = clients.get(serverName);
        CallToolResult result = client.callTool(toolName, args);

        // 提取文本结果
        return result.content().stream()
            .filter(c -> c instanceof TextContent)
            .map(c -> ((TextContent) c).text())
            .collect(Collectors.joining("\n"));
    }

    /**
     * 获取所有可用工具的描述（可注入到 LLM 的 system prompt 中）。
     */
    public String getToolDescriptions() {
        StringBuilder sb = new StringBuilder("可用工具列表：\n");
        for (var entry : clients.entrySet()) {
            McpSyncClient client = entry.getValue();
            client.listTools().tools().forEach(tool -> {
                sb.append(String.format("- %s: %s\n", tool.name(), tool.description()));
            });
        }
        return sb.toString();
    }

    public void closeAll() {
        clients.values().forEach(McpSyncClient::close);
    }
}
```

使用：

```java
AgentToolRegistry registry = new AgentToolRegistry();
registry.registerServer("memory", "D:/.../team-memory-server-0.1.0.jar");
registry.registerServer("context", "D:/.../code-context-server-0.1.0.jar");
registry.registerServer("biz", "D:/.../biz-integration-server-0.1.0.jar");
registry.registerServer("ecommerce", "D:/.../ecommerce-server-0.1.0.jar");

// 将工具描述注入 LLM prompt
String systemPrompt = "你是一个智能助手...\n\n" + registry.getToolDescriptions();

// AI 返回需要调用的工具
String result = registry.execute("add_team_memory", Map.of(
    "project_name", "项目A",
    "decision_content", "使用微服务架构"
));
```

---

## 4. 方式 B：直接依赖（Maven 模块引用）

### 4.1 添加依赖

在你的智能体项目 `pom.xml` 中直接引入子模块：

```xml
<!-- 团队记忆 -->
<dependency>
    <groupId>com.claude.code.stack.zh</groupId>
    <artifactId>team-memory-server</artifactId>
    <version>0.1.0</version>
</dependency>

<!-- 代码上下文（可选） -->
<dependency>
    <groupId>com.claude.code.stack.zh</groupId>
    <artifactId>code-context-server</artifactId>
    <version>0.1.0</version>
</dependency>

<!-- 业务集成（可选） -->
<dependency>
    <groupId>com.claude.code.stack.zh</groupId>
    <artifactId>biz-integration-server</artifactId>
    <version>0.1.0</version>
</dependency>

<!-- 电商多平台管理（可选） -->
<dependency>
    <groupId>com.claude.code.stack.zh</groupId>
    <artifactId>ecommerce-server</artifactId>
    <version>0.1.0</version>
</dependency>
```

> **前提**：先在本项目根目录执行 `mvn install` 将模块安装到本地 Maven 仓库。

### 4.2 使用示例

```java
// ──── 团队记忆直接调用 ────
import com.claude.stack.zh.memory.MemoryRepository;
import com.claude.stack.zh.memory.Memory;

MemoryRepository repo = new MemoryRepository();

// 新增
int id = repo.addMemory("我的项目", "使用 Redis 做缓存", "架构,缓存");

// 查询
List<Memory> memories = repo.getMemoriesByProject("我的项目");
memories.forEach(m -> System.out.println(m.toDisplayString()));

// 按标签搜索
List<Memory> found = repo.searchMemoriesByTag("Redis");

// 删除
repo.deleteMemory(id);

// ──── 代码上下文直接调用 ────
import com.claude.stack.zh.context.CodeIndexer;
import com.claude.stack.zh.context.VectorStore;
import com.claude.stack.zh.context.CodeChunk;

CodeIndexer indexer = new CodeIndexer();
VectorStore store = new VectorStore();

// 索引
List<CodeChunk> chunks = indexer.indexDirectory("D:/your-project/src");
store.addChunks(chunks);

// 搜索
List<CodeChunk> results = store.search("用户认证逻辑", 5);
results.forEach(c -> System.out.println(c.getFilePath() + ":" + c.getStartLine()));

// ──── 业务集成直接调用 ────
import com.claude.stack.zh.biz.BizClient;

BizClient client = new BizClient("https://api.example.com/v1", "your-token");
String data = client.queryById("12345");
String created = client.create("标题", "内容");
```

---

## 5. 可用工具清单

### 5.1 team-memory-server

| 工具名 | 参数 | 说明 |
|--------|------|------|
| `add_team_memory` | `project_name`(string, 必填), `decision_content`(string, 必填), `tags`(string, 可选) | 新增团队记忆 |
| `get_project_memories` | `project_name`(string, 必填) | 查询项目全部记忆 |
| `search_memories_by_tag` | `tag`(string, 必填) | 按标签搜索记忆 |
| `delete_team_memory` | `memory_id`(integer, 必填) | 删除指定记忆 |

### 5.2 code-context-server

| 工具名 | 参数 | 说明 |
|--------|------|------|
| `index_codebase` | `dir_path`(string, 必填) | 索引代码库（耗时操作） |
| `search_code_context` | `query`(string, 必填), `top_k`(integer, 可选, 默认5) | 语义检索代码片段 |

### 5.3 biz-integration-server（示例，待实现）

| 工具名 | 参数 | 说明 |
|--------|------|------|
| `biz_query` | `id`(string, 必填) | 根据 ID 查询业务数据 |
| `biz_create` | `name`(string, 必填), `content`(string, 必填) | 创建业务数据 |

### 5.4 ecommerce-server

> **平台标识说明**：所有工具均需传入 `platform` 参数，支持值：`pdd`（拼多多）、`douyin`（抖音）、`tmall`（天猫）、`jd`（京东）。

| 工具名 | 必填参数 | 可选参数 | 说明 |
|--------|----------|----------|------|
| `ecom_platforms` | 无 | — | 列出所有支持平台及其配置状态 |
| `ecom_order_list` | `platform` | `status`, `start_time`, `end_time`, `keyword`, `page`, `page_size` | 查询订单列表，支持按状态/时间/关键词筛选 |
| `ecom_order_detail` | `platform`, `order_id` | — | 查询单个订单完整详情 |
| `ecom_order_count` | `platform` | `status` | 获取订单数量统计（可按状态分类） |
| `ecom_product_list` | `platform` | `status`, `keyword`, `page`, `page_size` | 查询商品列表，支持按状态/关键词筛选 |
| `ecom_product_detail` | `platform`, `product_id` | — | 查询单个商品完整详情 |
| `ecom_price_update` | `platform`, `product_id`, `price` | — | 更新商品价格（单位：元，如 99.90） |
| `ecom_product_status` | `platform`, `product_id`, `action` | — | 商品上架（`listing`）或下架（`delisting`） |
| `ecom_inventory` | `platform` | `product_id` | 查询商品库存（不填 product_id 查全部） |
| `ecom_inventory_update` | `platform`, `product_id`, `quantity` | `sku_id` | 更新库存数量，支持 SKU 级别 |
| `ecom_logistics` | `platform`, `order_id` | `tracking_no` | 查询订单物流信息（不填 tracking_no 从订单自动获取） |
| `ecom_shop_info` | `platform` | — | 查询当前授权店铺基本信息 |

**订单状态枚举值**：

| 状态值 | 说明 |
|--------|------|
| `PENDING_PAY` | 待付款 |
| `PAID` | 已付款 |
| `SHIPPED` | 已发货 |
| `COMPLETED` | 已完成 |
| `REFUNDING` | 退款中 |
| `CLOSED` | 已关闭 |

**商品状态枚举值**：

| 状态值 | 说明 |
|--------|------|
| `LISTING` | 在售 |
| `DELISTED` | 已下架 |

---

## 6. 环境变量配置

| 变量名 | 用途 | 所属模块 |
|--------|------|---------|
| `BIZ_API_BASE_URL` | 第三方系统 API 地址 | biz-integration-server |
| `BIZ_API_TOKEN` | 认证令牌（Bearer Token） | biz-integration-server |
| `PDD_CLIENT_ID` | 拼多多客户端 ID | ecommerce-server |
| `PDD_CLIENT_SECRET` | 拼多多客户端密钥 | ecommerce-server |
| `PDD_ACCESS_TOKEN` | 拼多多访问令牌 | ecommerce-server |
| `PDD_MALL_ID` | 拼多多商城 ID（可选） | ecommerce-server |
| `DOUYIN_APP_KEY` | 抖音电商 App Key | ecommerce-server |
| `DOUYIN_APP_SECRET` | 抖音电商 App Secret | ecommerce-server |
| `DOUYIN_ACCESS_TOKEN` | 抖音电商访问令牌 | ecommerce-server |
| `DOUYIN_SHOP_ID` | 抖音电商店铺 ID（可选） | ecommerce-server |
| `TMALL_APP_KEY` | 天猫/淘宝 App Key | ecommerce-server |
| `TMALL_APP_SECRET` | 天猫/淘宝 App Secret | ecommerce-server |
| `TMALL_ACCESS_TOKEN` | 天猫/淘宝访问令牌 | ecommerce-server |
| `TMALL_SESSION_KEY` | 天猫/淘宝 Session Key | ecommerce-server |
| `JD_APP_KEY` | 京东 App Key | ecommerce-server |
| `JD_APP_SECRET` | 京东 App Secret | ecommerce-server |
| `JD_ACCESS_TOKEN` | 京东访问令牌 | ecommerce-server |
| `JD_SHOP_ID` | 京东店铺 ID（可选） | ecommerce-server |
| `JD_UNION_ID` | 京东联盟 ID（可选） | ecommerce-server |

PowerShell 设置示例：
```powershell
# 业务集成
$env:BIZ_API_BASE_URL = "https://api.example.com/v1"
$env:BIZ_API_TOKEN = "your-token-here"

# 拼多多
$env:PDD_CLIENT_ID = "your-pdd-client-id"
$env:PDD_CLIENT_SECRET = "your-pdd-client-secret"
$env:PDD_ACCESS_TOKEN = "your-pdd-access-token"

# 抖音电商
$env:DOUYIN_APP_KEY = "your-douyin-app-key"
$env:DOUYIN_APP_SECRET = "your-douyin-app-secret"
$env:DOUYIN_ACCESS_TOKEN = "your-douyin-access-token"

# 天猫/淘宝
$env:TMALL_APP_KEY = "your-tmall-app-key"
$env:TMALL_APP_SECRET = "your-tmall-app-secret"
$env:TMALL_ACCESS_TOKEN = "your-tmall-access-token"
$env:TMALL_SESSION_KEY = "your-tmall-session-key"

# 京东
$env:JD_APP_KEY = "your-jd-app-key"
$env:JD_APP_SECRET = "your-jd-app-secret"
$env:JD_ACCESS_TOKEN = "your-jd-access-token"
```

> **提示**：只需配置你实际使用的平台，未配置的平台调用时会返回明确的错误提示。可先调用 `ecom_platforms` 工具检查当前配置状态。

---

## 7. 常见问题

### Q: 方式 A 子进程启动后如何保证通信正常？
A: MCP 使用 **stdio** 协议，Server 进程的 stdin 接收请求、stdout 发送响应。确保你的智能体不会读取 Server 进程的 stdout 以外的内容。Server 的日志默认输出到 stderr，不会干扰通信。

### Q: 多个 MCP Server 可以同时运行吗？
A: 可以。每个 Server 是独立的子进程，互不干扰。你可以在智能体中同时持有多个 `McpSyncClient` 实例。

### Q: 方式 B 直接依赖时数据存在哪里？
A: `team-memory-server` 使用 SQLite 数据库，默认存储在当前工作目录下的 `team_memories.db` 文件。`code-context-server` 的索引数据存储在 `./code_index_data/` 目录。

### Q: 如何新增自定义工具？
A: 在对应的 MCP Server 类中：
1. 在 `BizClient.java` 添加业务方法
2. 在 `BizMcpServer.java` 中参照现有 Tool 方法新增一个 `SyncToolSpecification`
3. 在 `main()` 方法的 `.tools(...)` 中注册

重新 `mvn package` 即可生效。

### Q: ecommerce-server 调用时提示"尚未配置 API 凭证"怎么办？
A: 说明你使用的平台环境变量未设置。先运行 `ecom_platforms` 工具查看当前各平台配置状态，再按第 6 节设置对应平台的环境变量。**至少需要配置 APP_KEY（或 CLIENT_ID）和 ACCESS_TOKEN 两项**。

### Q: ecommerce-server 支持同时操作多个平台吗？
A: 支持。每个工具调用时通过 `platform` 参数指定目标平台，智能体可在一次会话中轮流操作拼多多、抖音、天猫、京东，互不影响。

### Q: 写操作（如改价、上下架、更新库存）可以直接在生产环境使用吗？
A: 工具会真实调用平台 API，请在确认智能体逻辑正确后再开放写操作。建议在 system prompt 中明确约束：**改价和上下架操作需人工确认后方可执行**。

---

## 8. 方式 C：Docker SSE 模式（跨容器对接）

适用于智能体与 MCP Server **分别部署在不同 Docker 容器**的场景，通过 HTTP SSE 协议通信。

### 8.1 架构概览

```
┌──────────────────────── Docker Compose 网络 ────────────────────────┐
│                                                                      │
│  ┌────────────────┐     HTTP SSE      ┌───────────────────────┐     │
│  │                │ ◄─────────────── │ mcp-biz:8081           │     │
│  │                │                   ├───────────────────────┤     │
│  │  LangChain4j   │ ◄─────────────── │ mcp-ecommerce:8082    │     │
│  │  Agent (:8080) │                   ├───────────────────────┤     │
│  │                │ ◄─────────────── │ mcp-cs:8083           │     │
│  └────────────────┘                   └───────────────────────┘     │
│                                                                      │
└──────────────────────────────────────────────────────────────────────┘
```

**传输方式对比**：

| | 方式 A：stdio（本地） | 方式 C：SSE（Docker） |
|---|---|---|
| 适用场景 | 本地 IDE 调试 | 生产/测试 Docker 环境 |
| 通信方式 | 子进程 stdin/stdout | HTTP SSE 长连接 |
| 容器要求 | Agent 和 Server 同容器 | 可跨容器独立部署 |
| 配置项 | `jar-path` | `sse-url` |

### 8.2 启动 MCP Server 容器

```bash
# 构建并启动所有 MCP Server（mcp profile）
docker compose --profile mcp up -d --build

# 查看容器状态
docker compose --profile mcp ps

# 查看日志确认 SSE 启动成功
docker compose --profile mcp logs -f | grep "SSE 模式启动"
```

预期日志：
```
[mcp-biz]       SSE 模式启动，端口: 8081
[mcp-ecommerce] SSE 模式启动，端口: 8082
[mcp-cs]        SSE 模式启动，端口: 8083
```

### 8.3 验证 SSE 连通性

```bash
# 从宿主机测试 SSE 端点（5秒超时）
curl -N --max-time 5 http://localhost:8082/sse

# 预期输出：
# event: endpoint
# data: /mcp/message?sessionId=xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx
```

### 8.4 Agent 侧 SSE 对接代码（OkHttp 实现）

```java
package your.agent;

import okhttp3.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * MCP SSE 客户端 — 通过 HTTP SSE 协议连接远端 MCP Server。
 * 适用于 Docker 跨容器场景。
 */
public class McpSseClient {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final OkHttpClient http = new OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS) // SSE 长连接不超时
            .build();

    private final String baseUrl;       // 如 http://mcp-ecommerce:8082
    private String messageEndpoint;     // 由 SSE endpoint 事件填充
    private SseListener sseListener;
    private final Map<Object, CompletableFuture<Map<String, Object>>> pendingRequests
            = new ConcurrentHashMap<>();

    public McpSseClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    /**
     * 建立 SSE 连接，等待 endpoint 事件。
     */
    public void connect() throws Exception {
        CompletableFuture<String> endpointFuture = new CompletableFuture<>();

        Request request = new Request.Builder()
                .url(baseUrl + "/sse")
                .build();

        sseListener = new SseListener(endpointFuture);
        http.newCall(request).enqueue(sseListener);

        // 等待 endpoint 事件（最多 10 秒）
        messageEndpoint = endpointFuture.get(10, TimeUnit.SECONDS);
    }

    /**
     * 发送 JSON-RPC 请求并等待响应。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> call(String method, Map<String, Object> params)
            throws Exception {
        String id = UUID.randomUUID().toString();

        Map<String, Object> request = Map.of(
                "jsonrpc", "2.0",
                "id", id,
                "method", method,
                "params", params != null ? params : Map.of()
        );

        CompletableFuture<Map<String, Object>> responseFuture = new CompletableFuture<>();
        pendingRequests.put(id, responseFuture);

        // POST JSON-RPC 请求
        String body = JSON.writeValueAsString(request);
        Request postReq = new Request.Builder()
                .url(baseUrl + messageEndpoint)
                .post(RequestBody.create(body, MediaType.parse("application/json")))
                .build();
        http.newCall(postReq).enqueue(new Callback() {
            public void onFailure(Call call, IOException e) {
                responseFuture.completeExceptionally(e);
            }
            public void onResponse(Call call, Response resp) {
                resp.close(); // 响应通过 SSE 事件返回
            }
        });

        return responseFuture.get(60, TimeUnit.SECONDS);
    }

    /**
     * 调用 MCP 工具。
     */
    public String callTool(String toolName, Map<String, Object> arguments)
            throws Exception {
        Map<String, Object> result = call("tools/call", Map.of(
                "name", toolName,
                "arguments", arguments
        ));
        Map<String, Object> resultMap = (Map<String, Object>) result.get("result");
        List<Map<String, Object>> content =
                (List<Map<String, Object>>) resultMap.get("content");
        return content.stream()
                .filter(c -> "text".equals(c.get("type")))
                .map(c -> String.valueOf(c.get("text")))
                .reduce("", String::concat);
    }

    /**
     * 关闭连接。
     */
    public void close() {
        if (sseListener != null) sseListener.cancel();
    }

    // ── SSE 事件监听器 ──────────────────────────────────────

    private class SseListener implements Callback {
        private final CompletableFuture<String> endpointFuture;

        SseListener(CompletableFuture<String> endpointFuture) {
            this.endpointFuture = endpointFuture;
        }

        @Override
        public void onFailure(Call call, IOException e) {
            endpointFuture.completeExceptionally(e);
        }

        @Override
        public void onResponse(Call call, Response response) throws IOException {
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.body().byteStream()));
            String eventName = null;
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("event:")) {
                    eventName = line.substring(6).trim();
                } else if (line.startsWith("data:")) {
                    String data = line.substring(5).trim();
                    if ("endpoint".equals(eventName)) {
                        endpointFuture.complete(data);
                    } else if ("message".equals(eventName)) {
                        handleSseMessage(data);
                    }
                }
            }
        }

        void cancel() { /* OkHttp call 取消由 client 关闭时触发 */ }
    }

    @SuppressWarnings("unchecked")
    private void handleSseMessage(String data) {
        try {
            Map<String, Object> msg = JSON.readValue(data, Map.class);
            Object id = msg.get("id");
            if (id != null) {
                CompletableFuture<Map<String, Object>> future = pendingRequests.remove(id);
                if (future != null) future.complete(msg);
            }
        } catch (Exception e) {
            System.err.println("[MCP SSE] 解析消息失败: " + e.getMessage());
        }
    }
}
```

### 8.5 SSE 模式使用示例

```java
// 连接电商 MCP Server（Docker 容器内地址）
McpSseClient ecomClient = new McpSseClient("http://mcp-ecommerce:8082");
ecomClient.connect();

// 查看平台状态
String platforms = ecomClient.callTool("ecom_platforms", Map.of());
System.out.println(platforms);

// 查询订单
String orders = ecomClient.callTool("ecom_order_list", Map.of(
        "platform", "pdd",
        "status", "PAID",
        "page", 1
));
System.out.println(orders);

// 关闭
ecomClient.close();
```

### 8.6 容器名与端口清单

| 容器名 | 端口 | SSE 端点 | 用途 |
|--------|------|----------|------|
| `mcp-biz` | 8081 | `http://mcp-biz:8081/sse` | 第三方业务集成 |
| `mcp-ecommerce` | 8082 | `http://mcp-ecommerce:8082/sse` | 电商多平台管理 |
| `mcp-cs` | 8083 | `http://mcp-cs:8083/sse` | 智能客服与售后 |

> **提示**：容器名在 Docker Compose 网络内自动 DNS 解析，Agent 容器直接使用容器名即可访问，无需 IP 地址。
