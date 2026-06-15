package com.claude.stack.zh.biz;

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
 * biz-integration-server MCP 接口层
 *
 * <p>职责：将 {@link BizClient} 的业务操作封装为 MCP Tool，
 * 供 Claude Code / Cursor 调用。
 *
 * <p>当前提供 4 个 MCP 工具：
 * <ul>
 *   <li>{@code biz_query} — 根据 ID 查询业务数据</li>
 *   <li>{@code biz_create} — 创建业务数据</li>
 *   <li>{@code weather_now} — 查询实时天气（和风天气）</li>
 *   <li>{@code weather_forecast} — 查询多日天气预报（和风天气）</li>
 * </ul>
 *
 * <p>配置方式（环境变量）：
 * <ul>
 *   <li>{@code BIZ_API_BASE_URL} — 第三方系统 API 地址</li>
 *   <li>{@code BIZ_API_TOKEN} — 认证令牌</li>
 * </ul>
 */
public class BizMcpServer {

    private static final BizClient client = new BizClient();
    private static final WeatherClient weatherClient = new WeatherClient("5eab4a929a6e49a787d2aa8450bee519");
    private static final ObjectMapper JSON = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        StdioServerTransportProvider transportProvider = new StdioServerTransportProvider();

        McpSyncServer server = McpServer.sync(transportProvider)
                .serverInfo("第三方业务集成 MCP", "0.1.0")
                .tools(
                        bizQueryTool(),
                        bizCreateTool(),
                        weatherNowTool(),
                        weatherForecastTool()
                        // TODO: 在此注册更多工具
                )
                .build();

        server.close();
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 1: biz_query（示例，待实现）
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification bizQueryTool() {
        Tool tool = new Tool(
                "biz_query",
                "根据 ID 查询第三方业务系统中的数据记录。可用于查询订单、工单、用户等业务实体详情。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "id", Map.of(
                                        "type", "string",
                                        "description", "业务数据的唯一标识 ID"
                                )
                        ),
                        "required", List.of("id")
                ))
        );

        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String id = getStr(args, "id");

            // TODO: 替换为实际的业务调用逻辑
            String result = client.queryById(id);

            return new CallToolResult(List.of(new TextContent(result)), false);
        });
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 2: biz_create（示例，待实现）
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification bizCreateTool() {
        Tool tool = new Tool(
                "biz_create",
                "在第三方业务系统中创建新的数据记录。可用于创建订单、工单、任务等业务实体。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "name", Map.of(
                                        "type", "string",
                                        "description", "数据名称或标题"
                                ),
                                "content", Map.of(
                                        "type", "string",
                                        "description", "数据内容或描述"
                                )
                        ),
                        "required", List.of("name", "content")
                ))
        );

        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String name = getStr(args, "name");
            String content = getStr(args, "content");

            // TODO: 替换为实际的业务调用逻辑
            String result = client.create(name, content);

            return new CallToolResult(List.of(new TextContent(result)), false);
        });
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 3: weather_now（实时天气）
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification weatherNowTool() {
        Tool tool = new Tool(
                "weather_now",
                "查询指定城市的实时天气信息，包括温度、体感温度、天气状况、风向风力、湿度、降水量等。数据来源：和风天气。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "location", Map.of(
                                        "type", "string",
                                        "description", "城市名称，如: 北京、上海、深圳、成都"
                                )
                        ),
                        "required", List.of("location")
                ))
        );

        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String location = getStr(args, "location");
            String result = weatherClient.getNowWeather(location);
            return new CallToolResult(List.of(new TextContent(result)), false);
        });
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 4: weather_forecast（天气预报）
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification weatherForecastTool() {
        Tool tool = new Tool(
                "weather_forecast",
                "查询指定城市未来多天的天气预报，包括每日高低温、天气状况、风力、湿度、降水量等。支持 3 天或 7 天预报。数据来源：和风天气。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "location", Map.of(
                                        "type", "string",
                                        "description", "城市名称，如: 北京、上海、深圳"
                                ),
                                "days", Map.of(
                                        "type", "integer",
                                        "description", "预报天数，支持 3 或 7，默认 3"
                                )
                        ),
                        "required", List.of("location")
                ))
        );

        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String location = getStr(args, "location");
            int days = getInt(args, "days", 3);
            days = Math.max(1, Math.min(7, days));
            String result = weatherClient.getWeatherForecast(location, days);
            return new CallToolResult(List.of(new TextContent(result)), false);
        });
    }

    // ──────────────────────────────────────────────────────────
    //  TODO: 在此添加更多 Tool 方法
    // ──────────────────────────────────────────────────────────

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

    private static String getStr(Map<String, Object> args, String key, String defaultValue) {
        String value = getStr(args, key);
        return value.isEmpty() ? defaultValue : value;
    }

    private static int getInt(Map<String, Object> args, String key, int defaultValue) {
        Object value = args.get(key);
        if (value == null) return defaultValue;
        if (value instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
