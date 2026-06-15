package com.claude.stack.zh.ecommerce.adapter;

import com.claude.stack.zh.ecommerce.model.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * 电商平台适配器接口 — 所有平台实现统一契约。
 *
 * <p>每个电商平台（拼多多、抖音、天猫、京东等）实现此接口，
 * 将平台特定的 API 调用和数据格式映射为统一模型。
 *
 * <p>MCP Server 通过此接口调用，无需关心底层平台差异。
 */
public interface EcommerceAdapter {

    // ── 平台信息 ──────────────────────────────────────────────

    /**
     * 平台唯一标识，如 "pdd"、"douyin"、"tmall"、"jd"。
     */
    String getPlatformId();

    /**
     * 平台显示名称，如 "拼多多"、"抖音电商"。
     */
    String getPlatformName();

    /**
     * 适配器是否已配置好凭证（AppKey/Secret/Token 等），可正常调用。
     */
    boolean isConfigured();

    // ── 订单 ──────────────────────────────────────────────────

    /**
     * 查询订单列表。
     *
     * @param status     订单状态筛选（可选），如 "PAID"、"SHIPPED"，null 表示全部
     * @param startTime  开始时间 yyyy-MM-dd HH:mm:ss（可选）
     * @param endTime    结束时间 yyyy-MM-dd HH:mm:ss（可选）
     * @param keyword    搜索关键词（可选），订单号/商品名
     * @param page       页码，从 1 开始
     * @param pageSize   每页数量
     * @return 订单列表
     */
    List<Order> queryOrders(String status, String startTime, String endTime,
                            String keyword, int page, int pageSize);

    /**
     * 查询单个订单详情。
     *
     * @param orderId 平台订单号
     * @return 订单详情
     */
    Order getOrderDetail(String orderId);

    /**
     * 获取订单数量统计。
     *
     * @param status 订单状态（可选）
     * @return 订单数量
     */
    int getOrderCount(String status);

    // ── 商品 ──────────────────────────────────────────────────

    /**
     * 查询商品列表。
     *
     * @param status   商品状态筛选（可选），如 "LISTING"、"DELISTED"，null 表示全部
     * @param keyword  搜索关键词（可选）
     * @param page     页码，从 1 开始
     * @param pageSize 每页数量
     * @return 商品列表
     */
    List<Product> queryProducts(String status, String keyword, int page, int pageSize);

    /**
     * 查询单个商品详情。
     *
     * @param productId 平台商品 ID
     * @return 商品详情
     */
    Product getProductDetail(String productId);

    /**
     * 更新商品价格。
     *
     * @param productId 平台商品 ID
     * @param price     新价格（元）
     * @return 操作结果描述
     */
    String updatePrice(String productId, BigDecimal price);

    /**
     * 商品上架/下架。
     *
     * @param productId 平台商品 ID
     * @param listing   true=上架, false=下架
     * @return 操作结果描述
     */
    String updateProductStatus(String productId, boolean listing);

    // ── 库存 ──────────────────────────────────────────────────

    /**
     * 查询商品库存。
     *
     * @param productId 平台商品 ID（可选，null 表示查全部）
     * @return 库存列表
     */
    List<Inventory> queryInventory(String productId);

    /**
     * 更新商品库存。
     *
     * @param productId 平台商品 ID
     * @param skuId     SKU ID（可选，null 表示更新商品总库存）
     * @param quantity  新库存数量
     * @return 操作结果描述
     */
    String updateInventory(String productId, String skuId, int quantity);

    // ── 物流 ──────────────────────────────────────────────────

    /**
     * 查询物流信息。
     *
     * @param orderId    平台订单号
     * @param trackingNo 物流单号（可选，为空则从订单中获取）
     * @return 物流详情
     */
    Logistics getLogistics(String orderId, String trackingNo);

    // ── 店铺 ──────────────────────────────────────────────────

    /**
     * 查询当前授权店铺信息。
     *
     * @return 店铺信息
     */
    ShopInfo getShopInfo();
}
