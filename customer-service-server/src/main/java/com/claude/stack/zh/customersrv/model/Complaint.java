package com.claude.stack.zh.customersrv.model;

/**
 * 投诉记录模型。
 */
public class Complaint {

    /** 投诉 ID */
    private String complaintId;

    /** 平台标识 */
    private String platform;

    /** 关联订单号 */
    private String orderId;

    /** 投诉类型: SERVICE(服务态度) / QUALITY(商品质量) / LOGISTICS(物流时效) / FRAUD(欺诈) / OTHER */
    private String type;

    /** 投诉级别: LOW / MEDIUM / HIGH / URGENT */
    private String level;

    /** 状态: PENDING(待处理) / PROCESSING(处理中) / RESOLVED(已解决) / CLOSED(已关闭) */
    private String status;

    /** 投诉内容 */
    private String description;

    /** 处理方案 */
    private String resolution;

    /** 处理人 */
    private String handler;

    /** 客户满意度 (1-5) */
    private int satisfaction;

    /** 创建时间 */
    private String createTime;

    /** 解决时间 */
    private String resolveTime;

    public String getComplaintId() { return complaintId; }
    public void setComplaintId(String complaintId) { this.complaintId = complaintId; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getResolution() { return resolution; }
    public void setResolution(String resolution) { this.resolution = resolution; }
    public String getHandler() { return handler; }
    public void setHandler(String handler) { this.handler = handler; }
    public int getSatisfaction() { return satisfaction; }
    public void setSatisfaction(int satisfaction) { this.satisfaction = satisfaction; }
    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }
    public String getResolveTime() { return resolveTime; }
    public void setResolveTime(String resolveTime) { this.resolveTime = resolveTime; }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("投诉编号: ").append(complaintId).append(" [").append(platform).append("]\n");
        sb.append("类型: ").append(typeLabel()).append(" | 级别: ").append(levelLabel());
        sb.append(" | 状态: ").append(statusLabel()).append("\n");
        if (orderId != null) sb.append("订单: ").append(orderId).append("\n");
        sb.append("内容: ").append(description).append("\n");
        if (resolution != null) sb.append("处理方案: ").append(resolution).append("\n");
        if (handler != null) sb.append("处理人: ").append(handler).append("\n");
        sb.append("创建: ").append(createTime);
        if (resolveTime != null) sb.append(" | 解决: ").append(resolveTime);
        if (satisfaction > 0) sb.append("\n满意度: ").append("★".repeat(satisfaction)).append("☆".repeat(5 - satisfaction));
        return sb.toString();
    }

    private String typeLabel() {
        return switch (type != null ? type : "") {
            case "SERVICE" -> "服务态度";
            case "QUALITY" -> "商品质量";
            case "LOGISTICS" -> "物流时效";
            case "FRAUD" -> "欺诈";
            default -> "其他";
        };
    }

    private String levelLabel() {
        return switch (level != null ? level : "") {
            case "LOW" -> "低";
            case "MEDIUM" -> "中";
            case "HIGH" -> "高";
            case "URGENT" -> "紧急";
            default -> level;
        };
    }

    private String statusLabel() {
        return switch (status != null ? status : "") {
            case "PENDING" -> "待处理";
            case "PROCESSING" -> "处理中";
            case "RESOLVED" -> "已解决";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }
}
