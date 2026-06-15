package com.claude.stack.zh.memory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import java.util.List;
import java.util.Map;

/**
 * team-memory-server MCP 接口层
 *
 * <p>职责：将 {@link MemoryRepository} 的 CRUD 操作封装为 MCP Tool，
 * 供 Claude Code / Cursor 调用。
 *
 * <p>提供 4 个 MCP 工具：
 * <ul>
 *   <li>{@code add_team_memory} — 新增团队记忆</li>
 *   <li>{@code get_project_memories} — 按项目查询记忆</li>
 *   <li>{@code search_memories_by_tag} — 按标签搜索记忆</li>
 *   <li>{@code delete_team_memory} — 删除记忆</li>
 * </ul>
 */
public class TeamMemoryMcpServer {

    private static final MemoryRepository store = new MemoryRepository();
    private static final ObjectMapper JSON = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        StdioServerTransportProvider transportProvider = new StdioServerTransportProvider();

        McpSyncServer server = McpServer.sync(transportProvider)
                .serverInfo("团队记忆与决策 MCP", "0.1.0")
                .tools(
                        addTeamMemoryTool(),
                        getProjectMemoriesTool(),
                        searchMemoriesByTagTool(),
                        deleteTeamMemoryTool()
                )
                .build();

        // 注册 JVM 关闭钩子，优雅释放资源
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.err.println("[team-memory-server] 正在关闭 MCP 服务...");
            server.close();
        }));

        // MCP stdio 模式下服务持续运行，由 stdin 关闭触发退出
        Thread.currentThread().join();
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 1: add_team_memory
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification addTeamMemoryTool() {
        Tool tool = new Tool(
                "add_team_memory",
                "新增一条团队记忆或架构决策记录。当需要记录团队的架构决策、技术选型、项目规范、重要讨论结论时使用此工具。记录后可通过项目名称或标签检索回溯。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "project_name", Map.of(
                                        "type", "string",
                                        "description", "项目名称，用于归类记忆"
                                ),
                                "decision_content", Map.of(
                                        "type", "string",
                                        "description", "决策或记忆的具体内容"
                                ),
                                "tags", Map.of(
                                        "type", "string",
                                        "description", "逗号分隔的标签，方便后续检索"
                                )
                        ),
                        "required", List.of("project_name", "decision_content")
                ))
        );

        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String projectName = getStr(args, "project_name");
            String decisionContent = getStr(args, "decision_content");
            String tags = getStr(args, "tags", "");

            int recordId = store.addMemory(projectName, decisionContent, tags);
            String text = String.format("✅ 已记录团队记忆（id=%d），项目：%s", recordId, projectName);
            return new CallToolResult(List.of(new TextContent(text)), false);
        });
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 2: get_project_memories
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification getProjectMemoriesTool() {
        Tool tool = new Tool(
                "get_project_memories",
                "查询指定项目的全部团队记忆与决策记录。当需要回顾某项目的历史架构决策、技术规范、过往结论时使用此工具。结果按更新时间倒序排列。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "project_name", Map.of(
                                        "type", "string",
                                        "description", "要查询的项目名称，将返回该项目下所有记忆记录"
                                )
                        ),
                        "required", List.of("project_name")
                ))
        );

        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String projectName = getStr(args, "project_name");
            List<Memory> memories = store.getMemoriesByProject(projectName);

            String text;
            if (memories.isEmpty()) {
                text = String.format("📭 项目「%s」暂无记忆记录", projectName);
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append(String.format("📋 项目「%s」的记忆记录（共 %d 条）：", projectName, memories.size()));
                for (Memory m : memories) {
                    sb.append("\n").append(m.toDisplayString());
                }
                text = sb.toString();
            }
            return new CallToolResult(List.of(new TextContent(text)), false);
        });
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 3: search_memories_by_tag
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification searchMemoriesByTagTool() {
        Tool tool = new Tool(
                "search_memories_by_tag",
                "按标签关键词搜索团队记忆。当需要跨项目查找某类决策时使用此工具。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "tag", Map.of(
                                        "type", "string",
                                        "description", "要搜索的标签关键词。例如：架构、数据库、规范"
                                )
                        ),
                        "required", List.of("tag")
                ))
        );

        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String tag = getStr(args, "tag");
            List<Memory> memories = store.searchMemoriesByTag(tag);

            String text;
            if (memories.isEmpty()) {
                text = String.format("📭 未找到包含标签「%s」的记忆记录", tag);
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append(String.format("🔍 标签「%s」的搜索结果（共 %d 条）：", tag, memories.size()));
                for (Memory m : memories) {
                    sb.append("\n").append(m.toSearchDisplayString());
                }
                text = sb.toString();
            }
            return new CallToolResult(List.of(new TextContent(text)), false);
        });
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 4: delete_team_memory
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification deleteTeamMemoryTool() {
        Tool tool = new Tool(
                "delete_team_memory",
                "删除一条团队记忆记录。当需要清除过时、错误或不再适用的决策记录时使用此工具。删除操作不可逆，请确认 memory_id 正确后再调用。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "memory_id", Map.of(
                                        "type", "integer",
                                        "description", "要删除的记忆记录 id"
                                )
                        ),
                        "required", List.of("memory_id")
                ))
        );

        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            int memoryId = getInt(args, "memory_id");
            boolean success = store.deleteMemory(memoryId);

            String text = success
                    ? String.format("🗑️ 已删除记忆记录（id=%d）", memoryId)
                    : String.format("❌ 未找到 id=%d 的记忆记录，删除失败", memoryId);
            return new CallToolResult(List.of(new TextContent(text)), false);
        });
    }

    // ──────────────────────────────────────────────────────────
    //  辅助方法
    // ──────────────────────────────────────────────────────────

    /**
     * 将 Map 序列化为 JSON 字符串，作为 Tool 的 inputSchema。
     */
    private static String schemaJson(Map<String, Object> schema) {
        try {
            return JSON.writeValueAsString(schema);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("JSON Schema 序列化失败", e);
        }
    }

    private static String getStr(Map<String, Object> args, String key) {
        Object value = args.get(key);
        return value != null ? value.toString() : "";
    }

    private static String getStr(Map<String, Object> args, String key, String defaultValue) {
        String value = getStr(args, key);
        return value.isEmpty() ? defaultValue : value;
    }

    private static int getInt(Map<String, Object> args, String key) {
        Object value = args.get(key);
        if (value instanceof Number n) {
            return n.intValue();
        }
        return Integer.parseInt(value.toString());
    }
}
