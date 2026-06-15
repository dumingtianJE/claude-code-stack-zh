package com.claude.stack.zh.customersrv.service;

import com.claude.stack.zh.customersrv.faq.FaqRepository;
import com.claude.stack.zh.customersrv.model.CustomerMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 智能客服引擎 — 自动回复 + 意图识别 + 会话管理。
 *
 * <p>核心能力：
 * <ul>
 *   <li>基于 FAQ 知识库的自动回复</li>
 *   <li>意图识别（退款/物流/商品/投诉/转人工）</li>
 *   <li>会话上下文管理</li>
 *   <li>消息历史记录</li>
 * </ul>
 */
public class CustomerServiceClient {

    private static final Logger log = LoggerFactory.getLogger(CustomerServiceClient.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final FaqRepository faqRepository;

    /** 会话存储: sessionId → 消息列表 */
    private final Map<String, List<CustomerMessage>> sessions = new ConcurrentHashMap<>();

    /** 会话元数据: sessionId → 会话信息 */
    private final Map<String, Map<String, String>> sessionMeta = new ConcurrentHashMap<>();

    public CustomerServiceClient(FaqRepository faqRepository) {
        this.faqRepository = faqRepository;
    }

    // ── 会话管理 ──────────────────────────────────────────────

    /**
     * 创建新会话。
     */
    public String createSession(String platform, String customerId, String orderId) {
        String sessionId = "session_" + System.currentTimeMillis() + "_" + new Random().nextInt(1000);
        Map<String, String> meta = new HashMap<>();
        meta.put("platform", platform != null ? platform : "");
        meta.put("customerId", customerId != null ? customerId : "");
        meta.put("orderId", orderId != null ? orderId : "");
        meta.put("createTime", now());
        meta.put("status", "ACTIVE");
        sessionMeta.put(sessionId, meta);
        sessions.put(sessionId, new ArrayList<>());

        // 自动发送欢迎消息
        addSystemMessage(sessionId, "您好！我是智能客服助手，请问有什么可以帮您？\n"
                + "您可以咨询：物流查询、退货退款、商品问题、付款方式等。");
        return sessionId;
    }

    /**
     * 关闭会话。
     */
    public String closeSession(String sessionId) {
        Map<String, String> meta = sessionMeta.get(sessionId);
        if (meta != null) {
            meta.put("status", "CLOSED");
            meta.put("closeTime", now());
            addSystemMessage(sessionId, "感谢您的咨询，祝您生活愉快！会话已结束。");
        }
        return sessionId;
    }

    /**
     * 列出活跃会话。
     */
    public List<Map<String, String>> listActiveSessions() {
        List<Map<String, String>> result = new ArrayList<>();
        for (Map.Entry<String, Map<String, String>> entry : sessionMeta.entrySet()) {
            if ("ACTIVE".equals(entry.getValue().get("status"))) {
                Map<String, String> info = new LinkedHashMap<>(entry.getValue());
                info.put("sessionId", entry.getKey());
                info.put("messageCount", String.valueOf(
                        sessions.getOrDefault(entry.getKey(), List.of()).size()));
                result.add(info);
            }
        }
        return result;
    }

    // ── 消息处理 ──────────────────────────────────────────────

    /**
     * 处理客户消息并生成自动回复。
     */
    public Map<String, Object> handleMessage(String sessionId, String customerMessage) {
        // 记录客户消息
        CustomerMessage msg = new CustomerMessage();
        msg.setMessageId("msg_" + System.currentTimeMillis());
        msg.setSessionId(sessionId);
        msg.setSender("CUSTOMER");
        msg.setContent(customerMessage);
        msg.setMessageType("TEXT");
        msg.setSendTime(now());
        sessions.computeIfAbsent(sessionId, k -> new ArrayList<>()).add(msg);

        // 意图识别
        String intent = detectIntent(customerMessage);

        // 生成回复
        String reply = generateReply(customerMessage, intent, sessionId);

        // 记录系统回复
        CustomerMessage replyMsg = new CustomerMessage();
        replyMsg.setMessageId("msg_" + System.currentTimeMillis());
        replyMsg.setSessionId(sessionId);
        replyMsg.setSender("SELLER");
        replyMsg.setContent(reply);
        replyMsg.setMessageType("TEXT");
        replyMsg.setSendTime(now());
        sessions.computeIfAbsent(sessionId, k -> new ArrayList<>()).add(replyMsg);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sessionId", sessionId);
        result.put("intent", intent);
        result.put("reply", reply);
        result.put("needHuman", "TRANSFER".equals(intent));
        return result;
    }

    /**
     * 获取会话消息历史。
     */
    public List<CustomerMessage> getMessages(String sessionId) {
        return sessions.getOrDefault(sessionId, List.of());
    }

    // ── 意图识别 ──────────────────────────────────────────────

    private String detectIntent(String message) {
        String lower = message.toLowerCase();

        if (containsAny(lower, "退款", "退钱", "退回", "退给我")) return "REFUND";
        if (containsAny(lower, "退货", "寄回", "寄回去", "退回去")) return "RETURN";
        if (containsAny(lower, "换货", "换一个", "换一下")) return "EXCHANGE";
        if (containsAny(lower, "投诉", "举报", "态度差", "骗子")) return "COMPLAINT";
        if (containsAny(lower, "转人工", "人工客服", "真人", "找客服")) return "TRANSFER";
        if (containsAny(lower, "物流", "快递", "发货", "到哪了", "配送")) return "LOGISTICS";
        if (containsAny(lower, "发票", "开票")) return "INVOICE";
        if (containsAny(lower, "修改", "改地址", "改数量")) return "MODIFY_ORDER";
        if (containsAny(lower, "取消", "不想要了", "不要了")) return "CANCEL_ORDER";

        return "GENERAL";
    }

    private boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    // ── 自动回复生成 ──────────────────────────────────────────

    private String generateReply(String message, String intent, String sessionId) {
        return switch (intent) {
            case "TRANSFER" -> "好的，正在为您转接人工客服，请稍候...\n"
                    + "人工客服将尽快接入，您也可以先描述问题，我会记录转交给人工客服。";
            case "REFUND" -> handleRefundIntent(message, sessionId);
            case "RETURN" -> handleReturnIntent(message, sessionId);
            case "EXCHANGE" -> "换货流程：\n"
                    + "1. 在订单详情页申请换货\n"
                    + "2. 等待卖家审核通过\n"
                    + "3. 将商品寄回指定地址\n"
                    + "4. 卖家收到后发出新商品\n\n"
                    + "请问您要换的是哪个订单的商品？";
            case "COMPLAINT" -> "非常抱歉给您带来不好的体验！\n"
                    + "我们非常重视您的反馈，会将您的问题升级处理。\n"
                    + "请您描述具体情况，我们会优先为您解决。";
            case "CANCEL_ORDER" -> "取消订单须知：\n"
                    + "- 未付款订单：可直接取消\n"
                    + "- 已付款未发货：取消后自动退款\n"
                    + "- 已发货订单：需先拒收或收货后申请退货\n\n"
                    + "请提供您的订单号，我来帮您查看是否可以取消。";
            default -> {
                // 尝试 FAQ 匹配
                List<FaqRepository.FaqEntry> faqs = faqRepository.search(message, null, 3);
                if (!faqs.isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    sb.append(faqs.get(0).answer);
                    if (faqs.size() > 1) {
                        sb.append("\n\n您可能还想了解：\n");
                        for (int i = 1; i < faqs.size(); i++) {
                            sb.append(i).append(". ").append(faqs.get(i).question).append("\n");
                        }
                    }
                    sb.append("\n\n还有其他问题可以继续问我，或输入【转人工】联系人工客服。");
                    yield sb.toString();
                }
                yield "感谢您的咨询。关于您的问题，我暂时无法给出准确答案。\n"
                        + "建议您：\n"
                        + "1. 尝试换个关键词描述问题\n"
                        + "2. 输入【转人工】联系人工客服\n"
                        + "3. 咨询常见问题如：物流查询、退货退款、发票开具等";
            }
        };
    }

    private String handleRefundIntent(String message, String sessionId) {
        return "关于退款，以下是常见的退款流程：\n\n"
                + "【仅退款（未收货）】\n"
                + "1. 订单详情页 > 申请售后 > 选择【仅退款】\n"
                + "2. 填写退款原因和金额\n"
                + "3. 卖家审核（通常24小时内）\n"
                + "4. 退款原路返回\n\n"
                + "【退货退款（已收货）】\n"
                + "1. 需要先寄回商品\n"
                + "2. 卖家确认收货后退款\n\n"
                + "请告诉我您的订单号和退款原因，我来帮您处理。";
    }

    private String handleReturnIntent(String message, String sessionId) {
        return "退货流程指引：\n\n"
                + "1. 在订单详情页点击【申请售后】> 选择【退货退款】\n"
                + "2. 填写退货原因（质量问题/发错货/不想要了等）\n"
                + "3. 等待卖家同意（通常24小时内）\n"
                + "4. 按退货地址寄回商品（保留快递单号）\n"
                + "5. 在系统中填写退货物流单号\n"
                + "6. 卖家确认收货后，退款将在1-5个工作日到账\n\n"
                + "⚠️ 退货注意事项：\n"
                + "- 商品需保持完好、配件齐全\n"
                + "- 质量问题退货运费由卖家承担\n"
                + "- 个人原因退货运费由买家承担\n\n"
                + "请提供您的订单号，我来帮您查看退货资格。";
    }

    // ── 工具方法 ──────────────────────────────────────────────

    private void addSystemMessage(String sessionId, String content) {
        CustomerMessage msg = new CustomerMessage();
        msg.setMessageId("msg_" + System.currentTimeMillis());
        msg.setSessionId(sessionId);
        msg.setSender("SYSTEM");
        msg.setContent(content);
        msg.setMessageType("SYSTEM");
        msg.setSendTime(now());
        sessions.computeIfAbsent(sessionId, k -> new ArrayList<>()).add(msg);
    }

    private String now() {
        return LocalDateTime.now().format(TIME_FMT);
    }
}
