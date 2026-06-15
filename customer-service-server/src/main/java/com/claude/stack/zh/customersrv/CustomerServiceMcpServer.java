package com.claude.stack.zh.customersrv;

import com.claude.stack.zh.customersrv.faq.FaqRepository;
import com.claude.stack.zh.customersrv.model.*;
import com.claude.stack.zh.customersrv.service.AfterSalesHandler;
import com.claude.stack.zh.customersrv.service.CustomerServiceClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import java.util.*;

/**
 * 智能客服与售后处理 MCP Server。
 *
 * <p>提供 12 个 MCP 工具，覆盖：
 * <ul>
 *   <li>智能客服：会话管理、自动回复、FAQ 检索</li>
 *   <li>售后处理：工单创建、审核、退款、退货确认</li>
 *   <li>投诉管理：投诉创建、处理、满意度评价</li>
 *   <li>统计分析：售后工单统计</li>
 * </ul>
 */
public class CustomerServiceMcpServer {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final FaqRepository faqRepo = new FaqRepository();
    private static final CustomerServiceClient csClient = new CustomerServiceClient(faqRepo);
    private static final AfterSalesHandler afterSales = new AfterSalesHandler();

    public static void main(String[] args) throws Exception {
        StdioServerTransportProvider transport = new StdioServerTransportProvider();

        McpSyncServer server = McpServer.sync(transport)
                .serverInfo("智能客服与售后处理 MCP", "0.1.0")
                .tools(
                        // 客服相关
                        csCreateSessionTool(),
                        csSendMessageTool(),
                        csListSessionsTool(),
                        csMessageHistoryTool(),
                        csFaqSearchTool(),
                        csFaqManageTool(),
                        // 售后工单
                        asCreateTicketTool(),
                        asQueryTicketsTool(),
                        asProcessTicketTool(),
                        asConfirmReturnTool(),
                        // 投诉管理
                        asCreateComplaintTool(),
                        asResolveComplaintTool(),
                        // 统计分析
                        asStatsTool()
                )
                .build();

        server.close();
    }

    // ══════════════════════════════════════════════════════════
    //  客服工具
    // ══════════════════════════════════════════════════════════

    private static McpServerFeatures.SyncToolSpecification csCreateSessionTool() {
        Tool tool = new Tool(
                "cs_create_session",
                "创建客服会话。支持指定平台、客户ID和关联订单号。返回会话ID。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "来源平台(可选): pdd / douyin / tmall / jd"),
                                "customer_id", Map.of("type", "string",
                                        "description", "客户ID(可选)"),
                                "order_id", Map.of("type", "string",
                                        "description", "关联订单号(可选)")
                        )
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String sessionId = csClient.createSession(
                    getStr(args, "platform"), getStr(args, "customer_id"), getStr(args, "order_id"));
            return textResult("客服会话已创建。\n会话ID: " + sessionId
                    + "\n\n您好！我是智能客服助手，请问有什么可以帮您？");
        });
    }

    private static McpServerFeatures.SyncToolSpecification csSendMessageTool() {
        Tool tool = new Tool(
                "cs_send_message",
                "向客服会话发送客户消息，获取智能客服自动回复。"
                        + " 支持自动意图识别（退款/退货/物流/投诉等）和FAQ匹配。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "session_id", Map.of("type", "string",
                                        "description", "会话ID（由 cs_create_session 创建）"),
                                "message", Map.of("type", "string",
                                        "description", "客户消息内容")
                        ),
                        "required", List.of("session_id", "message")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            Map<String, Object> result = csClient.handleMessage(
                    getStr(args, "session_id"), getStr(args, "message"));
            StringBuilder sb = new StringBuilder();
            sb.append("意图识别: ").append(result.get("intent")).append("\n\n");
            sb.append("客服回复:\n").append(result.get("reply"));
            if (Boolean.TRUE.equals(result.get("needHuman"))) {
                sb.append("\n\n⚠️ 已标记转人工处理");
            }
            return textResult(sb.toString());
        });
    }

    private static McpServerFeatures.SyncToolSpecification csListSessionsTool() {
        Tool tool = new Tool(
                "cs_list_sessions",
                "列出所有活跃的客服会话，包括会话ID、平台、客户ID、消息数等。",
                schemaJson(Map.of("type", "object", "properties", Map.of()))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            List<Map<String, String>> sessions = csClient.listActiveSessions();
            if (sessions.isEmpty()) return textResult("当前无活跃会话");
            StringBuilder sb = new StringBuilder("活跃会话列表:\n\n");
            for (Map<String, String> s : sessions) {
                sb.append("会话: ").append(s.get("sessionId")).append("\n");
                sb.append("  平台: ").append(s.getOrDefault("platform", "-"));
                sb.append(" | 客户: ").append(s.getOrDefault("customerId", "-"));
                sb.append(" | 消息数: ").append(s.getOrDefault("messageCount", "0"));
                sb.append(" | 创建: ").append(s.getOrDefault("createTime", "-")).append("\n\n");
            }
            sb.append("共 ").append(sessions.size()).append(" 个活跃会话");
            return textResult(sb.toString());
        });
    }

    private static McpServerFeatures.SyncToolSpecification csMessageHistoryTool() {
        Tool tool = new Tool(
                "cs_message_history",
                "获取指定客服会话的完整消息历史记录。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "session_id", Map.of("type", "string",
                                        "description", "会话ID")
                        ),
                        "required", List.of("session_id")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            List<CustomerMessage> messages = csClient.getMessages(getStr(args, "session_id"));
            if (messages.isEmpty()) return textResult("该会话无消息记录");
            StringBuilder sb = new StringBuilder("会话消息记录:\n\n");
            for (CustomerMessage msg : messages) {
                sb.append(msg.toString()).append("\n");
            }
            sb.append("\n共 ").append(messages.size()).append(" 条消息");
            return textResult(sb.toString());
        });
    }

    private static McpServerFeatures.SyncToolSpecification csFaqSearchTool() {
        Tool tool = new Tool(
                "cs_faq_search",
                "搜索FAQ知识库。内置电商常见问答（物流/退货/付款/发票等），"
                        + "支持关键词搜索和分类筛选。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "keyword", Map.of("type", "string",
                                        "description", "搜索关键词，如: 退货、物流、发票"),
                                "category", Map.of("type", "string",
                                        "description", "分类筛选(可选): 物流 / 售后 / 商品 / 支付 / 客服"),
                                "max_results", Map.of("type", "integer",
                                        "description", "最大结果数，默认5")
                        ),
                        "required", List.of("keyword")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            int max = getInt(args, "max_results", 5);
            List<FaqRepository.FaqEntry> results = faqRepo.search(
                    getStr(args, "keyword"), getStr(args, "category"), max);
            if (results.isEmpty()) return textResult("未找到相关FAQ: " + getStr(args, "keyword"));
            StringBuilder sb = new StringBuilder("FAQ搜索结果:\n\n");
            for (int i = 0; i < results.size(); i++) {
                sb.append(i + 1).append(". ").append(results.get(i).toString()).append("\n\n");
            }
            return textResult(sb.toString());
        });
    }

    private static McpServerFeatures.SyncToolSpecification csFaqManageTool() {
        Tool tool = new Tool(
                "cs_faq_manage",
                "管理FAQ知识库：添加自定义问答、删除条目、查看统计。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "action", Map.of("type", "string",
                                        "description", "操作: add(添加) / remove(删除) / list(列表) / stats(统计)"),
                                "question", Map.of("type", "string",
                                        "description", "问题（add时必填）"),
                                "answer", Map.of("type", "string",
                                        "description", "答案（add时必填）"),
                                "category", Map.of("type", "string",
                                        "description", "分类"),
                                "faq_id", Map.of("type", "string",
                                        "description", "FAQ ID（remove时必填）")
                        ),
                        "required", List.of("action")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String action = getStr(args, "action");
            return switch (action.toLowerCase()) {
                case "add" -> {
                    String id = faqRepo.addEntry(getStr(args, "question"), getStr(args, "answer"),
                            getStr(args, "category"), null);
                    yield textResult("FAQ已添加，ID: " + id);
                }
                case "remove" -> {
                    boolean ok = faqRepo.removeEntry(getStr(args, "faq_id"));
                    yield textResult(ok ? "FAQ已删除" : "FAQ不存在");
                }
                case "list" -> {
                    var list = faqRepo.listAll(getStr(args, "category"));
                    if (list.isEmpty()) yield textResult("无FAQ条目");
                    StringBuilder sb = new StringBuilder("FAQ列表:\n\n");
                    for (FaqRepository.FaqEntry e : list) {
                        sb.append("[").append(e.id).append("] ").append(e.toString()).append("\n\n");
                    }
                    sb.append("共 ").append(list.size()).append(" 条");
                    yield textResult(sb.toString());
                }
                case "stats" -> {
                    Map<String, Integer> stats = faqRepo.getStats();
                    StringBuilder sb = new StringBuilder("FAQ统计:\n\n");
                    stats.forEach((k, v) -> sb.append("- ").append(k).append(": ").append(v).append("\n"));
                    yield textResult(sb.toString());
                }
                default -> textResult("不支持的操作: " + action + "。支持: add / remove / list / stats");
            };
        });
    }

    // ══════════════════════════════════════════════════════════
    //  售后工单工具
    // ══════════════════════════════════════════════════════════

    private static McpServerFeatures.SyncToolSpecification asCreateTicketTool() {
        Tool tool = new Tool(
                "as_create_ticket",
                "创建售后工单。支持仅退款、退货退款、换货、维修四种类型。"
                        + " 创建后状态为【待处理】，需人工审核。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台: pdd / douyin / tmall / jd"),
                                "order_id", Map.of("type", "string",
                                        "description", "关联订单号"),
                                "type", Map.of("type", "string",
                                        "description", "售后类型: REFUND(仅退款) / RETURN(退货退款) / EXCHANGE(换货) / REPAIR(维修)"),
                                "reason", Map.of("type", "string",
                                        "description", "售后原因: QUALITY(质量问题) / LOGISTICS(物流问题) / WRONG_ITEM(发错货) / NOT_WANTED(不想要了) / OTHER"),
                                "refund_amount", Map.of("type", "number",
                                        "description", "退款金额（元）"),
                                "product_name", Map.of("type", "string",
                                        "description", "商品名称"),
                                "quantity", Map.of("type", "integer",
                                        "description", "退货数量，默认1"),
                                "buyer_remark", Map.of("type", "string",
                                        "description", "买家说明(可选)")
                        ),
                        "required", List.of("platform", "order_id", "type")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            AfterSalesTicket ticket = afterSales.createTicket(
                    getStr(args, "platform"), getStr(args, "order_id"),
                    getStr(args, "type"), getStr(args, "reason"),
                    getDouble(args, "refund_amount", 0),
                    getStr(args, "product_name"), getInt(args, "quantity", 1),
                    getStr(args, "buyer_remark"));
            return textResult(ticket.toString());
        });
    }

    private static McpServerFeatures.SyncToolSpecification asQueryTicketsTool() {
        Tool tool = new Tool(
                "as_query_tickets",
                "查询售后工单列表。支持按平台、状态、类型、订单号筛选。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台筛选(可选)"),
                                "status", Map.of("type", "string",
                                        "description", "状态筛选(可选): PENDING / APPROVED / REJECTED / REFUNDING / COMPLETED / CANCELLED"),
                                "type", Map.of("type", "string",
                                        "description", "类型筛选(可选): REFUND / RETURN / EXCHANGE / REPAIR"),
                                "order_id", Map.of("type", "string",
                                        "description", "订单号筛选(可选)"),
                                "ticket_id", Map.of("type", "string",
                                        "description", "工单ID(查单条详情)")
                        )
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String ticketId = getStr(args, "ticket_id");
            if (!ticketId.isEmpty()) {
                AfterSalesTicket ticket = afterSales.getTicket(ticketId);
                return textResult(ticket != null ? ticket.toString() : "工单不存在: " + ticketId);
            }
            List<AfterSalesTicket> tickets = afterSales.queryTickets(
                    getStr(args, "platform"), getStr(args, "status"),
                    getStr(args, "type"), getStr(args, "order_id"));
            if (tickets.isEmpty()) return textResult("无匹配的售后工单");
            StringBuilder sb = new StringBuilder("售后工单列表:\n\n");
            for (int i = 0; i < tickets.size(); i++) {
                sb.append(i + 1).append(". ").append(tickets.get(i).toString()).append("\n");
            }
            sb.append("\n共 ").append(tickets.size()).append(" 条");
            return textResult(sb.toString());
        });
    }

    private static McpServerFeatures.SyncToolSpecification asProcessTicketTool() {
        Tool tool = new Tool(
                "as_process_ticket",
                "审核售后工单（同意或拒绝）。同意退款类工单后自动进入退款流程。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "ticket_id", Map.of("type", "string",
                                        "description", "工单ID"),
                                "approved", Map.of("type", "boolean",
                                        "description", "true=同意, false=拒绝"),
                                "reply", Map.of("type", "string",
                                        "description", "处理意见(可选)")
                        ),
                        "required", List.of("ticket_id", "approved")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            boolean approved = Boolean.TRUE.equals(args.get("approved"));
            return textResult(afterSales.processTicket(
                    getStr(args, "ticket_id"), approved, getStr(args, "reply")));
        });
    }

    private static McpServerFeatures.SyncToolSpecification asConfirmReturnTool() {
        Tool tool = new Tool(
                "as_confirm_return",
                "确认退货物流（买家填写退货单号）或确认退款完成（卖家确认收货）。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "ticket_id", Map.of("type", "string",
                                        "description", "工单ID"),
                                "action", Map.of("type", "string",
                                        "description", "操作: fill_tracking(填写退货物流) / complete(确认退款完成)"),
                                "tracking_no", Map.of("type", "string",
                                        "description", "退货物流单号（fill_tracking时必填）")
                        ),
                        "required", List.of("ticket_id", "action")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            String action = getStr(args, "action");
            if ("fill_tracking".equalsIgnoreCase(action)) {
                return textResult(afterSales.confirmReturn(getStr(args, "ticket_id"),
                        getStr(args, "tracking_no")));
            } else if ("complete".equalsIgnoreCase(action)) {
                return textResult(afterSales.completeRefund(getStr(args, "ticket_id")));
            }
            return textResult("不支持的操作: " + action + "。支持: fill_tracking / complete");
        });
    }

    // ══════════════════════════════════════════════════════════
    //  投诉工具
    // ══════════════════════════════════════════════════════════

    private static McpServerFeatures.SyncToolSpecification asCreateComplaintTool() {
        Tool tool = new Tool(
                "as_create_complaint",
                "创建客户投诉记录。支持按类型和紧急程度分类。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台: pdd / douyin / tmall / jd"),
                                "order_id", Map.of("type", "string",
                                        "description", "关联订单号(可选)"),
                                "type", Map.of("type", "string",
                                        "description", "投诉类型: SERVICE(服务态度) / QUALITY(商品质量) / LOGISTICS(物流时效) / FRAUD(欺诈) / OTHER"),
                                "level", Map.of("type", "string",
                                        "description", "紧急程度: LOW / MEDIUM / HIGH / URGENT"),
                                "description", Map.of("type", "string",
                                        "description", "投诉内容描述")
                        ),
                        "required", List.of("platform", "description")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            Complaint c = afterSales.createComplaint(
                    getStr(args, "platform"), getStr(args, "order_id"),
                    getStr(args, "type"), getStr(args, "level"),
                    getStr(args, "description"));
            return textResult(c.toString());
        });
    }

    private static McpServerFeatures.SyncToolSpecification asResolveComplaintTool() {
        Tool tool = new Tool(
                "as_resolve_complaint",
                "处理投诉（填写处理方案、满意度评价）。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "complaint_id", Map.of("type", "string",
                                        "description", "投诉ID"),
                                "handler", Map.of("type", "string",
                                        "description", "处理人姓名"),
                                "resolution", Map.of("type", "string",
                                        "description", "处理方案"),
                                "satisfaction", Map.of("type", "integer",
                                        "description", "客户满意度 1-5（可选）")
                        ),
                        "required", List.of("complaint_id", "resolution")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            return textResult(afterSales.resolveComplaint(
                    getStr(args, "complaint_id"), getStr(args, "handler"),
                    getStr(args, "resolution"), getInt(args, "satisfaction", 0)));
        });
    }

    // ══════════════════════════════════════════════════════════
    //  统计工具
    // ══════════════════════════════════════════════════════════

    private static McpServerFeatures.SyncToolSpecification asStatsTool() {
        Tool tool = new Tool(
                "as_stats",
                "售后工单统计分析。按状态统计工单数量、累计退款金额等。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台筛选(可选)，为空统计全部")
                        )
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            Map<String, Object> stats = afterSales.getTicketStats(getStr(args, "platform"));
            String label = getStr(args, "platform");
            StringBuilder sb = new StringBuilder();
            sb.append(label.isEmpty() ? "全平台" : label).append(" 售后统计:\n\n");
            stats.forEach((k, v) -> sb.append("- ").append(k).append(": ").append(v).append("\n"));
            return textResult(sb.toString());
        });
    }

    // ── 辅助方法 ──────────────────────────────────────────────

    private static CallToolResult textResult(String text) {
        return new CallToolResult(List.of(new TextContent(text)), false);
    }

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
        if (value == null) return defaultValue;
        if (value instanceof Number n) return n.intValue();
        try { return Integer.parseInt(value.toString()); }
        catch (NumberFormatException e) { return defaultValue; }
    }

    private static double getDouble(Map<String, Object> args, String key, double defaultValue) {
        Object value = args.get(key);
        if (value == null) return defaultValue;
        if (value instanceof Number n) return n.doubleValue();
        try { return Double.parseDouble(value.toString()); }
        catch (NumberFormatException e) { return defaultValue; }
    }
}
