package com.claude.stack.zh.context;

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
 * code-context-server MCP 接口层
 *
 * <p>职责：将 {@link CodeIndexer} 和 {@link VectorStore} 的操作封装为 MCP Tool，
 * 供 Claude Code / Cursor 调用。
 *
 * <p>提供 2 个 MCP 工具：
 * <ul>
 *   <li>{@code index_codebase} — 索引代码库（文件遍历 + 切块 + 向量化入库）</li>
 *   <li>{@code search_code_context} — 自然语言语义检索代码片段</li>
 * </ul>
 */
public class CodeContextMcpServer {

    private static final CodeIndexer indexer = new CodeIndexer();
    private static final VectorStore store = new VectorStore();
    private static final ObjectMapper JSON = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        StdioServerTransportProvider transportProvider = new StdioServerTransportProvider();

        McpSyncServer server = McpServer.sync(transportProvider)
                .serverInfo("中文代码库上下文 MCP", "0.1.0")
                .tools(
                        indexCodebaseTool(),
                        searchCodeContextTool()
                )
                .build();

        // 注册 JVM 关闭钩子，优雅释放资源
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.err.println("[code-context-server] 正在关闭 MCP 服务...");
            server.close();
        }));

        // MCP stdio 模式下服务持续运行，由 stdin 关闭触发退出
        Thread.currentThread().join();
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 1: index_codebase
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification indexCodebaseTool() {
        Tool tool = new Tool(
                "index_codebase",
                "索引指定目录下的代码库，将代码文件切块并向量化存入数据库。这是一个高耗能操作，会递归遍历整个目录。索引完成后即可通过 search_code_context 进行语义检索。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "dir_path", Map.of(
                                        "type", "string",
                                        "description", "要索引的项目根目录的绝对路径"
                                )
                        ),
                        "required", List.of("dir_path")
                ))
        );

        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String dirPath = getStr(args, "dir_path");
            List<CodeChunk> chunks = indexer.indexDirectory(dirPath);

            String text;
            if (chunks.isEmpty()) {
                text = String.format("目录 [%s] 中未找到可索引的代码文件（支持 .py/.js/.ts/.md/.java）", dirPath);
            } else {
                store.addChunks(chunks);
                text = String.format(
                        "代码库索引完成！共入库 %d 个代码块，目录：%s。现在可以使用 search_code_context 进行语义检索了。",
                        chunks.size(), dirPath
                );
            }
            return new CallToolResult(List.of(new TextContent(text)), false);
        });
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 2: search_code_context
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification searchCodeContextTool() {
        Tool tool = new Tool(
                "search_code_context",
                "根据自然语言描述，在已索引的代码库中语义检索最相关的代码片段。返回结果包含代码片段内容、来源文件路径、起始行号。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "query", Map.of(
                                        "type", "string",
                                        "description", "自然语言查询语句，描述你想查找的代码逻辑或功能"
                                ),
                                "top_k", Map.of(
                                        "type", "integer",
                                        "description", "返回最相关的代码块数量，默认 5，最大 20"
                                )
                        ),
                        "required", List.of("query")
                ))
        );

        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String query = getStr(args, "query");
            int topK = getInt(args, "top_k", 5);
            topK = Math.max(1, Math.min(20, topK));

            List<CodeChunk> results = store.search(query, topK);

            String text;
            if (results.isEmpty()) {
                text = "未找到相关代码。可能代码库尚未索引，请先调用 index_codebase 建立索引。";
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append(String.format("查询 [%s] 的语义检索结果（共 %d 条）：", query, results.size()));
                for (int i = 0; i < results.size(); i++) {
                    CodeChunk chunk = results.get(i);
                    sb.append(String.format(
                            "%n%n--- 结果 %d ---%n文件：%s  |  行号：%d%n%s",
                            i + 1, chunk.getFilePath(), chunk.getStartLine(), chunk.getContent()
                    ));
                }
                text = sb.toString();
            }
            return new CallToolResult(List.of(new TextContent(text)), false);
        });
    }

    // ──────────────────────────────────────────────────────────
    //  辅助方法
    // ──────────────────────────────────────────────────────────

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

    private static int getInt(Map<String, Object> args, String key, int defaultValue) {
        Object value = args.get(key);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number n) {
            return n.intValue();
        }
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
