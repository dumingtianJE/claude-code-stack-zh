# MCP Server Docker 部署对接指南

本文档说明如何将 MCP Server 以 Docker 容器方式部署，并与 LangChain4j Agent 主应用通过 SSE（Server-Sent Events）协议对接。

---

## 1. 架构概览

```
┌─────────────────────────────────────────────────────────────┐
│                    Docker Compose 网络                       │
│                                                             │
│  ┌──────────────┐      SSE/HTTP      ┌───────────────────┐  │
│  │              │ ◄──────────────── │   mcp-biz:8081     │  │
│  │              │                    ├───────────────────┤  │
│  │  langchain4j │ ◄──────────────── │ mcp-ecommerce:8082 │  │
│  │  -agent      │                    ├───────────────────┤  │
│  │  :8080       │ ◄──────────────── │  mcp-memory:8083   │  │
│  │              │                    ├───────────────────┤  │
│  │              │ ◄──────────────── │ mcp-context:8084   │  │
│  └──────────────┘                    └───────────────────┘  │
│                                                             │
│  ┌─────────┐  ┌──────┐  ┌───────────┐  ┌─────────┐        │
│  │  Redis   │  │Milvus│  │Prometheus │  │Grafana  │        │
│  └─────────┘  └──────┘  └───────────┘  └─────────┘        │
└─────────────────────────────────────────────────────────────┘
```

**传输方式对比**：

| | stdio（本地开发） | SSE/HTTP（Docker 部署） |
|---|---|---|
| 适用场景 | 本地 IDE 调试 | 生产/测试环境 |
| 通信方式 | 子进程 stdin/stdout | HTTP SSE 长连接 |
| 配置项 | `jar-path` | `sse-url` |
| 环境变量透传 | 通过 `env` Map | 通过 Docker `environment` |
| 自动检测优先级 | 低（兜底） | **高（优先）** |

---

## 2. 前置准备

### 2.1 构建 MCP Server JAR

在 MCP Server 项目根目录执行：

```bash
mvn clean package -DskipTests
```

构建完成后获得以下 JAR 文件：

| 模块 | 输出路径 |
|------|---------|
| biz-integration-server | `biz-integration-server/target/biz-integration-server-0.1.0.jar` |
| ecommerce-server | `ecommerce-server/target/ecommerce-server-0.1.0.jar` |
| team-memory-server | `team-memory-server/target/team-memory-server-0.1.0.jar` |
| code-context-server | `code-context-server/target/code-context-server-0.1.0.jar` |

### 2.2 放置 JAR 文件

将所有 JAR 复制到主项目的 `mcp-servers/` 目录下，并统一命名：

```bash
mkdir -p mcp-servers

cp biz-integration-server/target/biz-integration-server-0.1.0.jar mcp-servers/biz-integration-server.jar
cp ecommerce-server/target/ecommerce-server-0.1.0.jar             mcp-servers/ecommerce-server.jar
cp team-memory-server/target/team-memory-server-0.1.0.jar         mcp-servers/team-memory-server.jar
cp code-context-server/target/code-context-server-0.1.0.jar       mcp-servers/code-context-server.jar
```

目录结构：

```
langchain4j-agent-demo/
├── mcp-servers/
│   ├── biz-integration-server.jar
│   ├── ecommerce-server.jar
│   ├── team-memory-server.jar
│   └── code-context-server.jar
├── docker-compose.yml
├── .env
└── ...
```

---

## 3. 环境变量配置

编辑 `.env` 文件，配置 MCP 相关变量：

### 3.1 全局开关

```properties
# 必须为 true，否则不会初始化任何 MCP Client
MCP_ENABLED=true
```

### 3.2 各 Server 开关与 SSE 地址

```properties
# ── biz-integration-server ──
MCP_BIZ_ENABLED=true
MCP_BIZ_SSE_URL=http://mcp-biz:8081/sse
BIZ_API_BASE_URL=https://api.your-biz-system.com/v1
BIZ_API_TOKEN=your-biz-token

# ── ecommerce-server（电商多平台） ──
MCP_ECOMMERCE_ENABLED=true
MCP_ECOMMERCE_SSE_URL=http://mcp-ecommerce:8082/sse

# ── team-memory-server ──
MCP_MEMORY_ENABLED=true
MCP_MEMORY_SSE_URL=http://mcp-memory:8083/sse

# ── code-context-server ──
MCP_CONTEXT_ENABLED=true
MCP_CONTEXT_SSE_URL=http://mcp-context:8084/sse
```

> **说明**：SSE URL 中使用的是 Docker 容器名（如 `mcp-biz`），Docker Compose 网络内部会自动解析。

### 3.3 电商平台 API 凭证（按需填写）

```properties
# 拼多多
PDD_CLIENT_ID=your-pdd-client-id
PDD_CLIENT_SECRET=your-pdd-client-secret
PDD_ACCESS_TOKEN=your-pdd-access-token
PDD_MALL_ID=

# 抖音电商
DOUYIN_APP_KEY=your-douyin-app-key
DOUYIN_APP_SECRET=your-douyin-app-secret
DOUYIN_ACCESS_TOKEN=your-douyin-access-token
DOUYIN_SHOP_ID=

# 天猫/淘宝
TMALL_APP_KEY=your-tmall-app-key
TMALL_APP_SECRET=your-tmall-app-secret
TMALL_ACCESS_TOKEN=your-tmall-access-token
TMALL_SESSION_KEY=your-tmall-session-key

# 京东
JD_APP_KEY=your-jd-app-key
JD_APP_SECRET=your-jd-app-secret
JD_ACCESS_TOKEN=your-jd-access-token
JD_SHOP_ID=
JD_UNION_ID=
```

> **提示**：只需配置你实际使用的平台，未配置的平台调用时会返回明确的错误提示。

---

## 4. 启动服务

### 4.1 完整启动（主应用 + MCP Server）

```bash
# 启动主应用 + MCP Server（mcp profile 激活 MCP 容器）
docker compose --profile mcp up -d

# 查看日志确认 MCP 连接成功
docker compose logs -f app | grep "\[MCP\]"
```

预期日志输出：

```
[MCP] biz 使用 SSE 传输: http://mcp-biz:8081/sse
[MCP] biz 连接成功
[MCP] ecommerce 使用 SSE 传输: http://mcp-ecommerce:8082/sse
[MCP] ecommerce 连接成功
[MCP] memory 使用 SSE 传输: http://mcp-memory:8083/sse
[MCP] memory 连接成功
[MCP] context 使用 SSE 传输: http://mcp-context:8084/sse
[MCP] context 连接成功
[MCP] 初始化完成，共连接 4/4 个 Server: biz, ecommerce, memory, context
```

### 4.2 仅启动主应用（不需要 MCP）

```bash
# 不激活 mcp profile，MCP 容器不会启动
docker compose up -d
```

### 4.3 按需启动部分 MCP Server

如果只需启用电商 MCP，在 `.env` 中：

```properties
MCP_ENABLED=true
MCP_BIZ_ENABLED=false
MCP_ECOMMERCE_ENABLED=true
MCP_MEMORY_ENABLED=false
MCP_CONTEXT_ENABLED=false
```

即使 MCP 容器全部启动，只有 `enabled=true` 的 Server 才会被主应用连接。

### 4.4 停止服务

```bash
# 停止全部（含 MCP）
docker compose --profile mcp down

# 仅停止 MCP Server
docker compose --profile mcp stop mcp-biz mcp-ecommerce mcp-memory mcp-context
```

---

## 5. 容器与端口清单

| 容器名 | 镜像 | 端口 | 用途 |
|--------|------|------|------|
| `langchain4j-agent` | 自建 | 8080 | 主应用（MCP Client） |
| `mcp-biz` | eclipse-temurin:17-jre-alpine | 8081 | 第三方业务系统集成 |
| `mcp-ecommerce` | eclipse-temurin:17-jre-alpine | 8082 | 电商多平台管理 |
| `mcp-memory` | eclipse-temurin:17-jre-alpine | 8083 | 团队记忆与架构决策 |
| `mcp-context` | eclipse-temurin:17-jre-alpine | 8084 | 代码库索引与语义检索 |

每个 MCP 容器资源限制：0.5 CPU / 512MB 内存（context-server 为 1 CPU / 1GB）。

---

## 6. 数据持久化

| 数据卷 | 挂载点 | 说明 |
|--------|--------|------|
| `mcp-memory-data` | `/app/data` (mcp-memory) | 团队记忆 SQLite 数据库 |
| `mcp-context-data` | `/app/data` (mcp-context) | 代码索引向量数据 |

biz 和 ecommerce 为无状态服务，不需要数据持久化。

---

## 7. 工作原理

### 7.1 传输方式自动检测

主应用 `McpClientConfig` 按以下优先级选择传输方式：

```
1. 检查 sse-url 是否配置 → 使用 HttpMcpTransport（SSE）
2. 否则检查 jar-path 是否配置 → 使用 StdioMcpTransport（子进程）
3. 都没配置 → 跳过该 Server 并打印警告
```

### 7.2 工具自动发现与注入

```
MCP Server 启动 → 注册 Tools → 主应用 McpClient 连接
    → McpToolProvider 收集所有工具 → 注入到 Agent 的 AiServices
    → Agent 在对话中自动调用 MCP 工具
```

无需手动编写工具注册代码，Agent 会根据 LLM 的决策自动选择并调用合适的 MCP 工具。

### 7.3 优雅降级机制

- 某个 MCP Server 连接失败不会阻塞主应用启动
- 仅打印 `WARN` 日志并跳过该 Server
- 其他成功连接的 Server 正常工作
- 所有 Server 都失败时，Agent 以无 MCP 工具模式运行

### 7.4 生命周期管理

应用关闭时（`@PreDestroy`），逐一关闭所有 MCP Client 连接：
- SSE 模式：断开 HTTP 长连接
- stdio 模式：终止子进程

---

## 8. 验证与排障

### 8.1 检查 MCP 容器状态

```bash
docker compose --profile mcp ps
```

### 8.2 检查 MCP 容器日志

```bash
# 查看电商 MCP Server 日志
docker compose logs mcp-ecommerce

# 查看所有 MCP Server 日志
docker compose --profile mcp logs mcp-biz mcp-ecommerce mcp-memory mcp-context
```

### 8.3 验证 SSE 连通性

```bash
# 从主应用容器内部测试 SSE 端点
docker exec langchain4j-agent wget -q -O- http://mcp-ecommerce:8082/sse --timeout=5
```

### 8.4 常见问题

| 现象 | 原因 | 解决 |
|------|------|------|
| `[MCP] MCP 全局未启用` | `MCP_ENABLED=false` | `.env` 中设置 `MCP_ENABLED=true` |
| `[MCP] ecommerce 连接失败` | MCP 容器未启动或网络不通 | `docker compose --profile mcp up -d` |
| `[MCP] biz 连接失败，跳过` | SSE URL 错误或容器未就绪 | 检查 `.env` 中的 SSE URL 和容器状态 |
| `尚未配置 API 凭证` | 电商平台环境变量未设置 | 在 `.env` 中填写对应平台的 API 凭证 |
| 主应用启动正常但无 MCP 工具 | 所有 Server 都未启用或失败 | 检查日志中的 `[MCP]` 相关输出 |

### 8.5 查看已注册的 MCP 工具

启动日志中会打印已连接的 Server 列表。要查看具体工具，可通过主应用的健康检查端点确认 MCP 已激活：

```bash
curl http://localhost:8080/actuator/health
```

---

## 9. 本地开发 vs Docker 部署切换

同一套代码，仅通过 `.env` 切换：

**Docker 部署**（SSE 模式）：
```properties
MCP_ENABLED=true
MCP_ECOMMERCE_ENABLED=true
MCP_ECOMMERCE_SSE_URL=http://mcp-ecommerce:8082/sse
# MCP_ECOMMERCE_JAR_PATH=     ← 不填
```

**本地开发**（stdio 模式）：
```properties
MCP_ENABLED=true
MCP_ECOMMERCE_ENABLED=true
# MCP_ECOMMERCE_SSE_URL=      ← 不填
MCP_ECOMMERCE_JAR_PATH=D:/workspace/ecommerce-server/target/ecommerce-server-0.1.0.jar
```

> 同时填写 `sse-url` 和 `jar-path` 时，**SSE 优先**。

---

## 10. MCP Server 可用工具清单

### 10.1 biz-integration-server

| 工具名 | 参数 | 说明 |
|--------|------|------|
| `biz_query` | `id`(string, 必填) | 根据 ID 查询业务数据 |
| `biz_create` | `name`(string, 必填), `content`(string, 必填) | 创建业务数据 |

### 10.2 ecommerce-server

> 所有工具需传入 `platform` 参数，支持：`pdd` / `douyin` / `tmall` / `jd`

| 工具名 | 必填参数 | 说明 |
|--------|----------|------|
| `ecom_platforms` | 无 | 列出所有支持平台及配置状态 |
| `ecom_order_list` | `platform` | 查询订单列表（支持状态/时间/关键词筛选） |
| `ecom_order_detail` | `platform`, `order_id` | 查询订单详情 |
| `ecom_order_count` | `platform` | 获取订单数量统计 |
| `ecom_product_list` | `platform` | 查询商品列表 |
| `ecom_product_detail` | `platform`, `product_id` | 查询商品详情 |
| `ecom_price_update` | `platform`, `product_id`, `price` | 更新商品价格 |
| `ecom_product_status` | `platform`, `product_id`, `action` | 商品上架/下架 |
| `ecom_inventory` | `platform` | 查询库存 |
| `ecom_inventory_update` | `platform`, `product_id`, `quantity` | 更新库存 |
| `ecom_logistics` | `platform`, `order_id` | 查询物流 |
| `ecom_shop_info` | `platform` | 查询店铺信息 |

### 10.3 team-memory-server

| 工具名 | 参数 | 说明 |
|--------|------|------|
| `add_team_memory` | `project_name`, `decision_content`, `tags`(可选) | 新增团队记忆 |
| `get_project_memories` | `project_name` | 查询项目全部记忆 |
| `search_memories_by_tag` | `tag` | 按标签搜索记忆 |
| `delete_team_memory` | `memory_id` | 删除指定记忆 |

### 10.4 code-context-server

| 工具名 | 参数 | 说明 |
|--------|------|------|
| `index_codebase` | `dir_path` | 索引代码库 |
| `search_code_context` | `query`, `top_k`(可选, 默认5) | 语义检索代码片段 |

---

## 11. 配置文件参考

完整配置链路：

```
.env                    → 环境变量（MCP_ENABLED, MCP_BIZ_SSE_URL, ...）
application.yml         → Spring 属性绑定（app.mcp.servers.biz.sse-url, ...）
McpClientConfig.java    → Bean 创建（HttpMcpTransport / StdioMcpTransport）
EcommerceAgentConfig    → Agent 注入（bizMcpToolProvider → AiServices.builder）
docker-compose.yml      → 容器编排（mcp-biz, mcp-ecommerce, ...）
```

### application.yml 中的 MCP 配置段

```yaml
app:
  mcp:
    enabled: ${MCP_ENABLED:false}
    servers:
      biz:
        enabled: ${MCP_BIZ_ENABLED:false}
        jar-path: ${MCP_BIZ_JAR_PATH:}
        sse-url: ${MCP_BIZ_SSE_URL:}
        name: biz-integration
        env:
          BIZ_API_BASE_URL: ${BIZ_API_BASE_URL:}
          BIZ_API_TOKEN: ${BIZ_API_TOKEN:}
      ecommerce:
        enabled: ${MCP_ECOMMERCE_ENABLED:false}
        jar-path: ${MCP_ECOMMERCE_JAR_PATH:}
        sse-url: ${MCP_ECOMMERCE_SSE_URL:}
        name: ecommerce-server
        env:
          PDD_CLIENT_ID: ${PDD_CLIENT_ID:}
          # ... 其余电商平台变量
      memory:
        enabled: ${MCP_MEMORY_ENABLED:false}
        jar-path: ${MCP_MEMORY_JAR_PATH:}
        sse-url: ${MCP_MEMORY_SSE_URL:}
        name: team-memory
      context:
        enabled: ${MCP_CONTEXT_ENABLED:false}
        jar-path: ${MCP_CONTEXT_JAR_PATH:}
        sse-url: ${MCP_CONTEXT_SSE_URL:}
        name: code-context
```

### docker-compose.yml 中 MCP 容器启动命令

```yaml
command: ["java", "-jar", "/app/server.jar", "--transport=sse", "--port=8081"]
```

MCP Server 以 SSE 模式启动后，会在指定端口暴露 `/sse` 端点，主应用通过 `HttpMcpTransport` 连接该端点。
