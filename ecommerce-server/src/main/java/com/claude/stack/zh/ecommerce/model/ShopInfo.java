package com.claude.stack.zh.ecommerce.model;

/**
 * 统一店铺信息模型。
 */
public class ShopInfo {

    /** 平台标识 */
    private String platform;

    /** 店铺 ID */
    private String shopId;

    /** 店铺名称 */
    private String shopName;

    /** 店铺类型: FLAGSHIP(旗舰店) / SPECIALTY(专营店) / FRANCHISE(专卖店) / NORMAL(普通店) */
    private String shopType;

    /** 店铺状态: ACTIVE / SUSPENDED / CLOSED */
    private String status;

    /** 店铺评分（0-5） */
    private double score;

    /** 在线商品数 */
    private int productCount;

    /** 总销量 */
    private long totalSales;

    /** 开店时间 */
    private String openDate;

    /** 联系人 */
    private String contactName;

    /** 联系电话 */
    private String contactPhone;

    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }

    public String getShopId() { return shopId; }
    public void setShopId(String shopId) { this.shopId = shopId; }

    public String getShopName() { return shopName; }
    public void setShopName(String shopName) { this.shopName = shopName; }

    public String getShopType() { return shopType; }
    public void setShopType(String shopType) { this.shopType = shopType; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public double getScore() { return score; }
    public void setScore(double score) { this.score = score; }

    public int getProductCount() { return productCount; }
    public void setProductCount(int productCount) { this.productCount = productCount; }

    public long getTotalSales() { return totalSales; }
    public void setTotalSales(long totalSales) { this.totalSales = totalSales; }

    public String getOpenDate() { return openDate; }
    public void setOpenDate(String openDate) { this.openDate = openDate; }

    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }

    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }

    @Override
    public String toString() {
        return "[" + platform + "] " + shopName
                + " | 类型:" + shopType
                + " | 状态:" + status
                + " | 评分:" + score
                + " | 商品:" + productCount
                + " | 总销量:" + totalSales;
    }
}
