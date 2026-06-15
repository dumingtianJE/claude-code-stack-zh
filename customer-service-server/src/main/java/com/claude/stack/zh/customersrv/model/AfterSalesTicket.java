package com.claude.stack.zh.customersrv.model;

import java.util.List;

/**
 * 售后工单模型 — 退款/退货/换货/维修。
 */
public class AfterSalesTicket {

    /** 工单 ID（内部生成） */
    private String ticketId;

    /** 平台标识: pdd / douyin / tmall / jd */
    private String platform;

    /** 关联订单号 */
    private String orderId;

    /** 售后类型: REFUND(仅退款) / RETURN(退货退款) / EXCHANGE(换货) / REPAIR(维修) */
    private String type;

    /** 售后原因: QUALITY(质量问题) / LOGISTICS(物流问题) / WRONG_ITEM(发错货) / NOT_WANTED(不想要了) / OTHER */
    private String reason;

    /** 状态: PENDING(待处理) / APPROVED(已同意) / REJECTED(已拒绝) / REFUNDING(退款中) / COMPLETED(已完成) / CANCELLED(已取消) */
    private String status;

    /** 退款金额（元） */
    private double refundAmount;

    /** 退货商品名 */
    private String productName;

    /** 退货数量 */
    private int quantity;

    /** 买家说明 */
    private String buyerRemark;

    /** 卖家处理意见 */
    private String sellerReply;

    /** 退货物流单号 */
    private String returnTrackingNo;

    /** 创建时间 */
    private String createTime;

    /** 最后更新时间 */
    private String updateTime;

    /** 处理时间线 */
    private List<String> timeline;

    // ── Getters & Setters ──

    public String getTicketId() { return ticketId; }
    public void setTicketId(String ticketId) { this.ticketId = ticketId; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public double getRefundAmount() { return refundAmount; }
    public void setRefundAmount(double refundAmount) { this.refundAmount = refundAmount; }
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public String getBuyerRemark() { return buyerRemark; }
    public void setBuyerRemark(String buyerRemark) { this.buyerRemark = buyerRemark; }
    public String getSellerReply() { return sellerReply; }
    public void setSellerReply(String sellerReply) { this.sellerReply = sellerReply; }
    public String getReturnTrackingNo() { return returnTrackingNo; }
    public void setReturnTrackingNo(String returnTrackingNo) { this.returnTrackingNo = returnTrackingNo; }
    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }
    public String getUpdateTime() { return updateTime; }
    public void setUpdateTime(String updateTime) { this.updateTime = updateTime; }
    public List<String> getTimeline() { return timeline; }
    public void setTimeline(List<String> timeline) { this.timeline = timeline; }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("售后工单: ").append(ticketId).append(" [").append(platform).append("]\n");
        sb.append("类型: ").append(typeLabel()).append(" | 状态: ").append(statusLabel()).append("\n");
        sb.append("订单: ").append(orderId).append(" | 商品: ").append(productName).append("\n");
        sb.append("退款: ¥").append(String.format("%.2f", refundAmount));
        if (quantity > 0) sb.append(" x").append(quantity);
        sb.append("\n原因: ").append(reasonLabel());
        if (buyerRemark != null) sb.append(" | 买家说明: ").append(buyerRemark);
        sb.append("\n创建: ").append(createTime);
        if (sellerReply != null) sb.append("\n卖家意见: ").append(sellerReply);
        if (returnTrackingNo != null) sb.append("\n退货物流: ").append(returnTrackingNo);
        if (timeline != null && !timeline.isEmpty()) {
            sb.append("\n处理时间线:\n");
            for (String entry : timeline) sb.append("  ").append(entry).append("\n");
        }
        return sb.toString();
    }

    private String typeLabel() {
        return switch (type != null ? type : "") {
            case "REFUND" -> "仅退款";
            case "RETURN" -> "退货退款";
            case "EXCHANGE" -> "换货";
            case "REPAIR" -> "维修";
            default -> type;
        };
    }

    private String statusLabel() {
        return switch (status != null ? status : "") {
            case "PENDING" -> "待处理";
            case "APPROVED" -> "已同意";
            case "REJECTED" -> "已拒绝";
            case "REFUNDING" -> "退款中";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    private String reasonLabel() {
        return switch (reason != null ? reason : "") {
            case "QUALITY" -> "质量问题";
            case "LOGISTICS" -> "物流问题";
            case "WRONG_ITEM" -> "发错货";
            case "NOT_WANTED" -> "不想要了";
            default -> reason != null ? reason : "其他";
        };
    }
}
