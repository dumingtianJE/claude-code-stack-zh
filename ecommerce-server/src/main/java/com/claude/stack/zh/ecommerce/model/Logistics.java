package com.claude.stack.zh.ecommerce.model;

import java.util.List;

/**
 * 统一物流模型。
 */
public class Logistics {

    /** 物流单号 */
    private String trackingNo;

    /** 物流公司名称 */
    private String company;

    /** 物流公司编码 */
    private String companyCode;

    /** 平台标识 */
    private String platform;

    /** 关联订单号 */
    private String orderId;

    /** 当前物流状态: COLLECTED / IN_TRANSIT / DELIVERING / SIGNED / PROBLEM */
    private String status;

    /** 当前状态文本 */
    private String statusText;

    /** 发货时间 */
    private String shipTime;

    /** 签收时间 */
    private String signedTime;

    /** 物流轨迹列表（时间倒序） */
    private List<LogisticsNode> nodes;

    public String getTrackingNo() { return trackingNo; }
    public void setTrackingNo(String trackingNo) { this.trackingNo = trackingNo; }

    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }

    public String getCompanyCode() { return companyCode; }
    public void setCompanyCode(String companyCode) { this.companyCode = companyCode; }

    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getStatusText() { return statusText; }
    public void setStatusText(String statusText) { this.statusText = statusText; }

    public String getShipTime() { return shipTime; }
    public void setShipTime(String shipTime) { this.shipTime = shipTime; }

    public String getSignedTime() { return signedTime; }
    public void setSignedTime(String signedTime) { this.signedTime = signedTime; }

    public List<LogisticsNode> getNodes() { return nodes; }
    public void setNodes(List<LogisticsNode> nodes) { this.nodes = nodes; }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("物流单号: ").append(trackingNo).append(" [").append(platform).append("]\n");
        sb.append("公司: ").append(company).append("\n");
        sb.append("状态: ").append(statusText).append("\n");
        if (orderId != null) sb.append("关联订单: ").append(orderId).append("\n");
        if (shipTime != null) sb.append("发货时间: ").append(shipTime).append("\n");
        if (signedTime != null) sb.append("签收时间: ").append(signedTime).append("\n");
        if (nodes != null && !nodes.isEmpty()) {
            sb.append("物流轨迹:\n");
            for (LogisticsNode node : nodes) {
                sb.append("  ").append(node.toString()).append("\n");
            }
        }
        return sb.toString();
    }

    /**
     * 物流轨迹节点。
     */
    public static class LogisticsNode {
        private String time;
        private String description;
        private String location;

        public String getTime() { return time; }
        public void setTime(String time) { this.time = time; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public String getLocation() { return location; }
        public void setLocation(String location) { this.location = location; }

        @Override
        public String toString() {
            return time + " " + description + (location != null ? " [" + location + "]" : "");
        }
    }
}
