package com.claude.stack.zh.ecommerce.adapter;

import com.claude.stack.zh.ecommerce.client.EcommerceApiClient;
import com.claude.stack.zh.ecommerce.config.PlatformConfig;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 适配器公共基类 — 提供公共逻辑，子类只需实现平台特定部分。
 */
public abstract class AbstractAdapter implements EcommerceAdapter {

    protected final Logger log = LoggerFactory.getLogger(getClass());
    protected final EcommerceApiClient apiClient;
    protected final PlatformConfig config;

    /** 标准时间格式: yyyy-MM-dd HH:mm:ss（各平台通用） */
    protected static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 中国标准时区 */
    protected static final ZoneId ZONE_SHANGHAI = ZoneId.of("Asia/Shanghai");

    protected AbstractAdapter(PlatformConfig config) {
        this.apiClient = new EcommerceApiClient();
        this.config = config;
    }

    @Override
    public boolean isConfigured() {
        return config.isConfigured(getPlatformId());
    }

    /**
     * 获取平台配置值。
     */
    protected String getConfig(String key) {
        return config.get(getPlatformId(), key);
    }

    /**
     * 检查适配器是否已配置，未配置则抛出异常。
     */
    protected void ensureConfigured() {
        if (!isConfigured()) {
            throw new IllegalStateException(
                    getPlatformName() + " 尚未配置 API 凭证。请设置环境变量: "
                    + getPlatformId().toUpperCase() + "_APP_KEY / "
                    + getPlatformId().toUpperCase() + "_ACCESS_TOKEN 等");
        }
    }

    /**
     * 安全获取 JSON 字符串字段。
     */
    protected String getStr(JsonNode node, String field) {
        return getStr(node, field, null);
    }

    protected String getStr(JsonNode node, String field, String defaultValue) {
        if (node == null || !node.has(field) || node.get(field).isNull()) return defaultValue;
        return node.get(field).asText(defaultValue);
    }

    protected int getInt(JsonNode node, String field) {
        return getInt(node, field, 0);
    }

    protected int getInt(JsonNode node, String field, int defaultValue) {
        if (node == null || !node.has(field) || node.get(field).isNull()) return defaultValue;
        return node.get(field).asInt(defaultValue);
    }

    protected long getLong(JsonNode node, String field) {
        return getLong(node, field, 0L);
    }

    protected long getLong(JsonNode node, String field, long defaultValue) {
        if (node == null || !node.has(field) || node.get(field).isNull()) return defaultValue;
        return node.get(field).asLong(defaultValue);
    }

    protected double getDouble(JsonNode node, String field) {
        return getDouble(node, field, 0.0);
    }

    protected double getDouble(JsonNode node, String field, double defaultValue) {
        if (node == null || !node.has(field) || node.get(field).isNull()) return defaultValue;
        return node.get(field).asDouble(defaultValue);
    }

    /**
     * 格式化价格为元（分 → 元）。
     */
    protected String fenToYuan(long fen) {
        return String.format("%.2f", fen / 100.0);
    }

    /**
     * 将 "yyyy-MM-dd HH:mm:ss" 格式时间字符串转为 Unix 时间戳（秒）。
     * <p>解析失败时返回 0。
     */
    protected long parseTimestamp(String time) {
        if (time == null || time.isEmpty()) return 0;
        try {
            return LocalDateTime.parse(time, DATE_FORMATTER)
                    .atZone(ZONE_SHANGHAI).toEpochSecond();
        } catch (Exception e) {
            log.warn("时间解析失败: {}", time);
            return 0;
        }
    }

    /**
     * 获取当前时间戳字符串（yyyy-MM-dd HH:mm:ss），天猫/京东等平台使用。
     */
    protected String currentTimestamp() {
        return java.time.LocalDateTime.now().format(DATE_FORMATTER);
    }

    /**
     * 安全处理异常，返回用户友好错误消息。
     */
    protected String handleError(String operation, Exception e) {
        log.error("{}[{}] 失败: {}", operation, getPlatformName(), e.getMessage(), e);
        return "操作失败 [" + getPlatformName() + "] " + operation + ": " + e.getMessage();
    }

    /**
     * 将列表格式化为带序号的文本。
     */
    protected <T> String formatList(List<T> items, String emptyMsg) {
        if (items == null || items.isEmpty()) return emptyMsg;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            sb.append(i + 1).append(". ").append(items.get(i).toString()).append("\n");
        }
        sb.append("共 ").append(items.size()).append(" 条");
        return sb.toString();
    }

    /**
     * 创建空列表结果。
     */
    protected <T> List<T> emptyList() {
        return new ArrayList<>();
    }
}
