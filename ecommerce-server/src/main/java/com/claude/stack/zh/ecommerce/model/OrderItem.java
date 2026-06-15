package com.claude.stack.zh.ecommerce.model;

import java.math.BigDecimal;

/**
 * 统一订单项（商品明细）模型。
 */
public class OrderItem {

    /** 平台商品 ID */
    private String productId;

    /** 平台 SKU ID */
    private String skuId;

    /** 商品名称 */
    private String productName;

    /** SKU 规格描述，如 "红色/XL" */
    private String skuDesc;

    /** 商品图片 URL */
    private String imageUrl;

    /** 单价（元） */
    private BigDecimal price;

    /** 购买数量 */
    private int quantity;

    /** 小计金额 */
    private BigDecimal subtotal;

    public String getProductId() { return productId; }
    public void setProductId(String productId) { this.productId = productId; }

    public String getSkuId() { return skuId; }
    public void setSkuId(String skuId) { this.skuId = skuId; }

    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }

    public String getSkuDesc() { return skuDesc; }
    public void setSkuDesc(String skuDesc) { this.skuDesc = skuDesc; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }

    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }

    @Override
    public String toString() {
        return productName + (skuDesc != null ? " [" + skuDesc + "]" : "")
                + " ¥" + price + " x" + quantity
                + " = ¥" + (subtotal != null ? subtotal : price.multiply(BigDecimal.valueOf(quantity)));
    }
}
