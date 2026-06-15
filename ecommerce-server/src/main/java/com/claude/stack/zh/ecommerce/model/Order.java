package com.claude.stack.zh.ecommerce.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 统一订单模型 — 各平台订单数据映射到此结构。
 */
public class Order {

    /** 平台订单号 */
    private String orderId;

    /** 平台标识: pdd / douyin / tmall / jd */
    private String platform;

    /** 店铺名称 */
    private String shopName;

    /** 买家昵称（脱敏） */
    private String buyerNick;

    /** 订单状态（统一枚举）: PENDING_PAY / PAID / SHIPPED / COMPLETED / REFUNDING / CLOSED */
    private String status;

    /** 订单状态原始文本（平台原始描述） */
    private String statusText;

    /** 总金额（元） */
    private BigDecimal totalAmount;

    /** 实付金额（元） */
    private BigDecimal payAmount;

    /** 运费（元） */
    private BigDecimal freight;

    /** 收货人姓名 */
    private String receiverName;

    /** 收货人手机号（脱敏） */
    private String receiverPhone;

    /** 收货地址 */
    private String receiverAddress;

    /** 订单创建时间 */
    private String createTime;

    /** 付款时间 */
    private String payTime;

    /** 发货时间 */
    private String shipTime;

    /** 订单商品列表 */
    private List<OrderItem> items;

    /** 备注（买家留言） */
    private String buyerRemark;

    /** 卖家备注 */
    private String sellerRemark;

    /** 物流单号 */
    private String trackingNo;

    /** 物流公司 */
    private String trackingCompany;

    /** 原始响应数据（保留平台原始 JSON，供调试） */
    private Map<String, Object> raw;

    // ── Getters & Setters ──────────────────────────────────────

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }

    public String getShopName() { return shopName; }
    public void setShopName(String shopName) { this.shopName = shopName; }

    public String getBuyerNick() { return buyerNick; }
    public void setBuyerNick(String buyerNick) { this.buyerNick = buyerNick; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getStatusText() { return statusText; }
    public void setStatusText(String statusText) { this.statusText = statusText; }

    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }

    public BigDecimal getPayAmount() { return payAmount; }
    public void setPayAmount(BigDecimal payAmount) { this.payAmount = payAmount; }

    public BigDecimal getFreight() { return freight; }
    public void setFreight(BigDecimal freight) { this.freight = freight; }

    public String getReceiverName() { return receiverName; }
    public void setReceiverName(String receiverName) { this.receiverName = receiverName; }

    public String getReceiverPhone() { return receiverPhone; }
    public void setReceiverPhone(String receiverPhone) { this.receiverPhone = receiverPhone; }

    public String getReceiverAddress() { return receiverAddress; }
    public void setReceiverAddress(String receiverAddress) { this.receiverAddress = receiverAddress; }

    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }

    public String getPayTime() { return payTime; }
    public void setPayTime(String payTime) { this.payTime = payTime; }

    public String getShipTime() { return shipTime; }
    public void setShipTime(String shipTime) { this.shipTime = shipTime; }

    public List<OrderItem> getItems() { return items; }
    public void setItems(List<OrderItem> items) { this.items = items; }

    public String getBuyerRemark() { return buyerRemark; }
    public void setBuyerRemark(String buyerRemark) { this.buyerRemark = buyerRemark; }

    public String getSellerRemark() { return sellerRemark; }
    public void setSellerRemark(String sellerRemark) { this.sellerRemark = sellerRemark; }

    public String getTrackingNo() { return trackingNo; }
    public void setTrackingNo(String trackingNo) { this.trackingNo = trackingNo; }

    public String getTrackingCompany() { return trackingCompany; }
    public void setTrackingCompany(String trackingCompany) { this.trackingCompany = trackingCompany; }

    public Map<String, Object> getRaw() { return raw; }
    public void setRaw(Map<String, Object> raw) { this.raw = raw; }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("订单号: ").append(orderId).append(" [").append(platform).append("]\n");
        sb.append("店铺: ").append(shopName).append("\n");
        sb.append("状态: ").append(statusText).append(" (").append(status).append(")\n");
        sb.append("总金额: ¥").append(totalAmount).append("  实付: ¥").append(payAmount).append("\n");
        if (buyerNick != null) sb.append("买家: ").append(buyerNick).append("\n");
        if (receiverName != null) {
            sb.append("收货人: ").append(receiverName)
              .append(" ").append(receiverPhone)
              .append("\n地址: ").append(receiverAddress).append("\n");
        }
        sb.append("创建时间: ").append(createTime).append("\n");
        if (payTime != null) sb.append("付款时间: ").append(payTime).append("\n");
        if (shipTime != null) sb.append("发货时间: ").append(shipTime).append("\n");
        if (trackingNo != null) sb.append("物流: ").append(trackingCompany).append(" ").append(trackingNo).append("\n");
        if (buyerRemark != null && !buyerRemark.isEmpty()) sb.append("买家备注: ").append(buyerRemark).append("\n");
        if (sellerRemark != null && !sellerRemark.isEmpty()) sb.append("卖家备注: ").append(sellerRemark).append("\n");
        if (items != null) {
            sb.append("商品明细:\n");
            for (OrderItem item : items) {
                sb.append("  ").append(item.toString()).append("\n");
            }
        }
        return sb.toString();
    }
}
