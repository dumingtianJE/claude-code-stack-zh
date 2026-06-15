package com.claude.stack.zh.ecommerce.model;

/**
 * 统一库存模型。
 */
public class Inventory {

    /** 平台商品 ID */
    private String productId;

    /** 平台 SKU ID */
    private String skuId;

    /** SKU 规格描述 */
    private String skuDesc;

    /** 商品名称 */
    private String productName;

    /** 平台标识 */
    private String platform;

    /** 当前可用库存 */
    private int availableStock;

    /** 锁定库存（已下单未付款） */
    private int lockedStock;

    /** 总库存 */
    private int totalStock;

    /** 仓库名称 */
    private String warehouse;

    public String getProductId() { return productId; }
    public void setProductId(String productId) { this.productId = productId; }

    public String getSkuId() { return skuId; }
    public void setSkuId(String skuId) { this.skuId = skuId; }

    public String getSkuDesc() { return skuDesc; }
    public void setSkuDesc(String skuDesc) { this.skuDesc = skuDesc; }

    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }

    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }

    public int getAvailableStock() { return availableStock; }
    public void setAvailableStock(int availableStock) { this.availableStock = availableStock; }

    public int getLockedStock() { return lockedStock; }
    public void setLockedStock(int lockedStock) { this.lockedStock = lockedStock; }

    public int getTotalStock() { return totalStock; }
    public void setTotalStock(int totalStock) { this.totalStock = totalStock; }

    public String getWarehouse() { return warehouse; }
    public void setWarehouse(String warehouse) { this.warehouse = warehouse; }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("[").append(platform).append("] ").append(productName);
        if (skuDesc != null) sb.append(" (").append(skuDesc).append(")");
        sb.append(" | 可用:").append(availableStock);
        sb.append(" | 锁定:").append(lockedStock);
        sb.append(" | 总计:").append(totalStock);
        if (warehouse != null) sb.append(" | 仓库:").append(warehouse);
        return sb.toString();
    }
}
