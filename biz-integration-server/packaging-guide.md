# biz-integration-server 打包发布指南

## 前置条件

- JDK 17+
- Maven 3.8+
- 环境变量（按需配置）：
  - `BIZ_API_BASE_URL` — 第三方系统 API 地址
  - `BIZ_API_TOKEN` — 认证令牌

## 一、打包

在项目根目录下执行，仅构建 `biz-integration-server` 模块：

```powershell
mvn clean package -pl biz-integration-server -am
```

> `-pl` 指定模块，`-am` 自动构建其依赖。不会打包 `team-memory-server` 和 `code-context-server`。

打包产物（fat jar，已包含所有依赖）：

```
biz-integration-server\target\biz-integration-server-0.1.0.jar
```

## 二、运行

```powershell
# 设置环境变量
$env:BIZ_API_BASE_URL = "https://your-api.example.com"
$env:BIZ_API_TOKEN = "your-token"

# 启动服务
java -jar biz-integration-server\target\biz-integration-server-0.1.0.jar
```

## 三、配置 MCP 服务

### 3.1 Cursor 接入

在你的**本地业务项目**根目录下创建 `.cursor/mcp.json`：

```json
{
  "mcpServers": {
    "biz-integration": {
      "command": "java",
      "args": [
        "-jar",
        "D:\\workspace\\claude-code-stack-zh-main\\biz-integration-server\\target\\biz-integration-server-0.1.0.jar"
      ],
      "env": {
        "BIZ_API_BASE_URL": "https://your-api.example.com",
        "BIZ_API_TOKEN": "your-token"
      }
    }
  }
}
```

> Cursor 会自动读取项目级 `.cursor/mcp.json`，无需全局配置。

### 3.2 Claude Code 接入

在你的**本地业务项目**根目录下创建 `.claude/settings.json`：

```json
{
  "mcpServers": {
    "biz-integration": {
      "command": "java",
      "args": [
        "-jar",
        "D:\\workspace\\claude-code-stack-zh-main\\biz-integration-server\\target\\biz-integration-server-0.1.0.jar"
      ],
      "env": {
        "BIZ_API_BASE_URL": "https://your-api.example.com",
        "BIZ_API_TOKEN": "your-token"
      }
    }
  }
}
```

也可使用命令行注册（全局生效）：

```powershell
claude mcp add biz-integration -- java -jar "D:\workspace\claude-code-stack-zh-main\biz-integration-server\target\biz-integration-server-0.1.0.jar"
```

### 3.3 VS Code (Copilot Chat) 接入

在项目的 `.vscode/settings.json` 中添加：

```json
{
  "chat.mcpServers": {
    "biz-integration": {
      "command": "java",
      "args": [
        "-jar",
        "D:\\workspace\\claude-code-stack-zh-main\\biz-integration-server\\target\\biz-integration-server-0.1.0.jar"
      ],
      "env": {
        "BIZ_API_BASE_URL": "https://your-api.example.com",
        "BIZ_API_TOKEN": "your-token"
      }
    }
  }
}
```

### 3.4 验证接入是否成功

1. 重启 IDE / 编辑器
2. 在 AI 对话中尝试调用：`请用 biz_query 工具查询 ID 为 test-001 的数据`
3. 若工具被正确识别并返回结果，说明接入成功

> **注意**：请将以上配置中 `args` 的 jar 路径替换为你本机的实际绝对路径。

## 四、提供的 MCP 工具

| 工具名       | 说明                           |
| ------------ | ------------------------------ |
| `biz_query`  | 根据 ID 查询第三方业务系统数据 |
| `biz_create` | 在第三方业务系统中创建数据记录 |

> 当前为示例工具，可在 `BizMcpServer.java` 中扩展更多业务接口。
