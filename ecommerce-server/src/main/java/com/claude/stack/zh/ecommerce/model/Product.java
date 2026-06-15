package com.claude.stack.zh.ecommerce.model;

import java.math.BigDecimal;

/**
 * 统一商品模型 — 各平台商品数据映射到此结构。
 */
public class Product {

    /** 平台商品 ID */
    private String productId;

    /** 平台标识 */
    private String platform;

    /** 商品标题 */
    private String title;

    /** 商品副标题/卖点 */
    private String subtitle;

    /** 商品状态: LISTING(在售) / DELISTED(下架) / SOLD_OUT(售罄) */
    private String status;

    /** 状态原始文本 */
    private String statusText;

    /** 售价（元） */
    private BigDecimal price;

    /** 市场价/原价 */
    private BigDecimal marketPrice;

    /** 库存数量 */
    private int stock;

    /** 总销量 */
    private int totalSales;

    /** 商品主图 URL */
    private String mainImageUrl;

    /** 商品分类 */
    private String category;

    /** SKU 数量 */
    private int skuCount;

    /** 商品创建时间 */
    private String createTime;

    public String getProductId() { return productId; }
    public void setProductId(String productId) { this.productId = productId; }

    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getSubtitle() { return subtitle; }
    public void setSubtitle(String subtitle) { this.subtitle = subtitle; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getStatusText() { return statusText; }
    public void setStatusText(String statusText) { this.statusText = statusText; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public BigDecimal getMarketPrice() { return marketPrice; }
    public void setMarketPrice(BigDecimal marketPrice) { this.marketPrice = marketPrice; }

    public int getStock() { return stock; }
    public void setStock(int stock) { this.stock = stock; }

    public int getTotalSales() { return totalSales; }
    public void setTotalSales(int totalSales) { this.totalSales = totalSales; }

    public String getMainImageUrl() { return mainImageUrl; }
    public void setMainImageUrl(String mainImageUrl) { this.mainImageUrl = mainImageUrl; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public int getSkuCount() { return skuCount; }
    public void setSkuCount(int skuCount) { this.skuCount = skuCount; }

    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }

    @Override
    public String toString() {
        return "[" + platform + "] " + title
                + " | ¥" + price
                + " | 库存:" + stock
                + " | 销量:" + totalSales
                + " | " + statusText;
    }
}
