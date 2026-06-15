package com.claude.stack.zh.ecommerce.adapter;

import com.claude.stack.zh.ecommerce.config.PlatformConfig;
import com.claude.stack.zh.ecommerce.model.*;
import com.claude.stack.zh.ecommerce.util.SignUtil;
import com.fasterxml.jackson.databind.JsonNode;
import okhttp3.FormBody;
import okhttp3.RequestBody;

import java.math.BigDecimal;
import java.util.*;

/**
 * 拼多多开放平台适配器。
 *
 * <p>API 文档：https://open.pinduoduo.com/application/document/api
 * <p>签名方式：MD5(secret + 排序参数 + secret)
 * <p>数据格式：价格单位为分，需转换为元
 */
public class PddAdapter extends AbstractAdapter {

    private static final String API_URL = "https://gw-api.pinduoduo.com/api/router";
    private static final String PLATFORM_ID = "pdd";

    public PddAdapter(PlatformConfig config) {
        super(config);
    }

    @Override
    public String getPlatformId() { return PLATFORM_ID; }

    @Override
    public String getPlatformName() { return "拼多多"; }

    // ── 订单 ──────────────────────────────────────────────────

    @Override
    public List<Order> queryOrders(String status, String startTime, String endTime,
                                   String keyword, int page, int pageSize) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("pdd.order.list.get");
            if (status != null) params.put("order_status", mapOrderStatus(status));
            if (startTime != null) params.put("start_confirm_at", String.valueOf(parseTimestamp(startTime)));
            if (endTime != null) params.put("end_confirm_at", String.valueOf(parseTimestamp(endTime)));
            params.put("page", String.valueOf(page));
            params.put("page_size", String.valueOf(pageSize));
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseOrderList(result);
        } catch (Exception e) {
            log.error("查询拼多多订单失败", e);
            return emptyList();
        }
    }

    @Override
    public Order getOrderDetail(String orderId) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("pdd.order.information.get");
            params.put("order_sn", orderId);
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            JsonNode orderNode = result.path("order_info_get_response");
            return parseOrder(orderNode);
        } catch (Exception e) {
            log.error("查询拼多多订单详情失败: {}", orderId, e);
            return null;
        }
    }

    @Override
    public int getOrderCount(String status) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("pdd.order.list.get");
            if (status != null) params.put("order_status", mapOrderStatus(status));
            params.put("page", "1");
            params.put("page_size", "1");
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return result.path("order_list_get_response").path("total_count").asInt(0);
        } catch (Exception e) {
            log.error("查询拼多多订单数量失败", e);
            return 0;
        }
    }

    // ── 商品 ──────────────────────────────────────────────────

    @Override
    public List<Product> queryProducts(String status, String keyword, int page, int pageSize) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("pdd.goods.list.get");
            if (status != null) params.put("goods_status", mapGoodsStatus(status));
            if (keyword != null && !keyword.isEmpty()) params.put("goods_name", keyword);
            params.put("page", String.valueOf(page));
            params.put("page_size", String.valueOf(pageSize));
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseProductList(result);
        } catch (Exception e) {
            log.error("查询拼多多商品失败", e);
            return emptyList();
        }
    }

    @Override
    public Product getProductDetail(String productId) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("pdd.goods.information.get");
            params.put("goods_id", productId);
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            JsonNode goodsNode = result.path("goods_info_get_response").path("goods_info");
            return parseProduct(goodsNode);
        } catch (Exception e) {
            log.error("查询拼多多商品详情失败: {}", productId, e);
            return null;
        }
    }

    @Override
    public String updatePrice(String productId, BigDecimal price) {
        ensureConfigured();
        try {
            long priceFen = price.multiply(BigDecimal.valueOf(100)).longValue();
            TreeMap<String, String> params = buildBaseParams("pdd.goods.price.edit");
            params.put("goods_id", productId);
            params.put("market_price", String.valueOf(priceFen));
            signParams(params);

            apiClient.postForm(API_URL, params, null);
            return "拼多多商品 " + productId + " 价格已更新为 ¥" + price;
        } catch (Exception e) {
            return handleError("更新商品价格", e);
        }
    }

    @Override
    public String updateProductStatus(String productId, boolean listing) {
        ensureConfigured();
        try {
            String method = listing ? "pdd.goods.listing.set" : "pdd.goods.delisting.set";
            TreeMap<String, String> params = buildBaseParams(method);
            params.put("goods_ids", "[" + productId + "]");
            signParams(params);

            apiClient.postForm(API_URL, params, null);
            return "拼多多商品 " + productId + " 已" + (listing ? "上架" : "下架");
        } catch (Exception e) {
            return handleError("更新商品状态", e);
        }
    }

    // ── 库存 ──────────────────────────────────────────────────

    @Override
    public List<Inventory> queryInventory(String productId) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("pdd.goods.information.get");
            if (productId != null) params.put("goods_id", productId);
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseInventoryList(result, productId);
        } catch (Exception e) {
            log.error("查询拼多多库存失败", e);
            return emptyList();
        }
    }

    @Override
    public String updateInventory(String productId, String skuId, int quantity) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("pdd.goods.quantity.update");
            params.put("goods_id", productId);
            params.put("quantity_type", "1"); // 增量=2, 全量=1
            if (skuId != null) {
                params.put("sku_id", skuId);
                params.put("quantity", String.valueOf(quantity));
            } else {
                params.put("quantity", String.valueOf(quantity));
            }
            signParams(params);

            apiClient.postForm(API_URL, params, null);
            return "拼多多商品 " + productId + " 库存已更新为 " + quantity;
        } catch (Exception e) {
            return handleError("更新库存", e);
        }
    }

    // ── 物流 ──────────────────────────────────────────────────

    @Override
    public Logistics getLogistics(String orderId, String trackingNo) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("pdd.logistics.online.send.get");
            params.put("order_sn", orderId);
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseLogistics(result, orderId);
        } catch (Exception e) {
            log.error("查询拼多多物流失败: {}", orderId, e);
            return null;
        }
    }

    // ── 店铺 ──────────────────────────────────────────────────

    @Override
    public ShopInfo getShopInfo() {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("pdd.mall.info.get");
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            JsonNode mallInfo = result.path("mall_info_get_response");
            return parseShopInfo(mallInfo);
        } catch (Exception e) {
            log.error("查询拼多多店铺信息失败", e);
            return null;
        }
    }

    // ── 内部方法 ──────────────────────────────────────────────

    private TreeMap<String, String> buildBaseParams(String method) {
        TreeMap<String, String> params = new TreeMap<>();
        params.put("type", method);
        params.put("client_id", getConfig("CLIENT_ID"));
        params.put("timestamp", String.valueOf(System.currentTimeMillis() / 1000));
        params.put("data_type", "JSON");
        params.put("version", "V1");
        return params;
    }

    private void signParams(TreeMap<String, String> params) {
        params.put("sign", SignUtil.signMd5(params, getConfig("CLIENT_SECRET")));
    }

    private String mapOrderStatus(String status) {
        return switch (status.toUpperCase()) {
            case "PENDING_PAY" -> "1";
            case "PAID" -> "2";
            case "SHIPPED" -> "3";
            case "COMPLETED" -> "5";
            case "REFUNDING" -> "6";
            case "CLOSED" -> "4";
            default -> status;
        };
    }

    private String mapGoodsStatus(String status) {
        return switch (status.toUpperCase()) {
            case "LISTING" -> "1";
            case "DELISTED" -> "2";
            default -> status;
        };
    }

    private List<Order> parseOrderList(JsonNode result) {
        List<Order> orders = new ArrayList<>();
        JsonNode list = result.path("order_list_get_response").path("order_list");
        if (list.isArray()) {
            for (JsonNode node : list) {
                Order order = parseOrder(node);
                if (order != null) orders.add(order);
            }
        }
        return orders;
    }

    private Order parseOrder(JsonNode node) {
        if (node == null || node.isMissingNode()) return null;
        Order order = new Order();
        order.setOrderId(getStr(node, "order_sn"));
        order.setPlatform(PLATFORM_ID);
        order.setStatusText(getStr(node, "order_status_str", ""));
        order.setStatus(mapPddStatus(getInt(node, "order_status")));
        order.setTotalAmount(BigDecimal.valueOf(getLong(node, "goods_amount", 0) / 100.0));
        order.setPayAmount(BigDecimal.valueOf(getLong(node, "pay_amount", 0) / 100.0));
        order.setFreight(BigDecimal.valueOf(getLong(node, "postage", 0) / 100.0));
        order.setReceiverName(getStr(node, "receiver_name"));
        order.setReceiverPhone(getStr(node, "receiver_phone"));
        order.setReceiverAddress(getStr(node, "address"));
        order.setCreateTime(getStr(node, "created_time"));
        order.setBuyerRemark(getStr(node, "buyer_memo"));
        order.setSellerRemark(getStr(node, "remark"));
        order.setTrackingNo(getStr(node, "tracking_number"));

        // 解析商品列表
        List<OrderItem> items = new ArrayList<>();
        JsonNode itemList = node.path("item_list");
        if (itemList.isArray()) {
            for (JsonNode itemNode : itemList) {
                OrderItem item = new OrderItem();
                item.setProductId(getStr(itemNode, "goods_id"));
                item.setSkuId(getStr(itemNode, "sku_id"));
                item.setProductName(getStr(itemNode, "goods_name"));
                item.setSkuDesc(getStr(itemNode, "spec"));
                item.setPrice(BigDecimal.valueOf(getLong(itemNode, "goods_price", 0) / 100.0));
                item.setQuantity(getInt(itemNode, "goods_count", 1));
                items.add(item);
            }
        }
        order.setItems(items);
        return order;
    }

    private String mapPddStatus(int status) {
        return switch (status) {
            case 1 -> "PENDING_PAY";
            case 2 -> "PAID";
            case 3 -> "SHIPPED";
            case 5 -> "COMPLETED";
            case 6 -> "REFUNDING";
            default -> "UNKNOWN";
        };
    }

    private List<Product> parseProductList(JsonNode result) {
        List<Product> products = new ArrayList<>();
        JsonNode list = result.path("goods_list_get_response").path("goods_list");
        if (list.isArray()) {
            for (JsonNode node : list) {
                Product p = parseProduct(node);
                if (p != null) products.add(p);
            }
        }
        return products;
    }

    private Product parseProduct(JsonNode node) {
        if (node == null || node.isMissingNode()) return null;
        Product product = new Product();
        product.setProductId(getStr(node, "goods_id"));
        product.setPlatform(PLATFORM_ID);
        product.setTitle(getStr(node, "goods_name"));
        product.setPrice(BigDecimal.valueOf(getLong(node, "min_group_price", 0) / 100.0));
        product.setMarketPrice(BigDecimal.valueOf(getLong(node, "min_market_price", 0) / 100.0));
        product.setStock(getInt(node, "goods_quantity"));
        product.setTotalSales(getInt(node, "sold_quantity"));
        product.setMainImageUrl(getStr(node, "thumb_url"));
        int goodsStatus = getInt(node, "goods_status");
        product.setStatus(goodsStatus == 1 ? "LISTING" : "DELISTED");
        product.setStatusText(goodsStatus == 1 ? "在售" : "下架");
        return product;
    }

    private List<Inventory> parseInventoryList(JsonNode result, String productId) {
        List<Inventory> list = new ArrayList<>();
        JsonNode skuList = result.path("sku_list");
        if (skuList.isArray()) {
            for (JsonNode node : skuList) {
                Inventory inv = new Inventory();
                inv.setProductId(productId);
                inv.setSkuId(getStr(node, "sku_id"));
                inv.setSkuDesc(getStr(node, "sku_properties"));
                inv.setProductName(getStr(node, "goods_name"));
                inv.setPlatform(PLATFORM_ID);
                inv.setAvailableStock(getInt(node, "goods_quantity"));
                inv.setTotalStock(getInt(node, "goods_quantity"));
                list.add(inv);
            }
        }
        return list;
    }

    private Logistics parseLogistics(JsonNode result, String orderId) {
        Logistics logistics = new Logistics();
        JsonNode info = result.path("logistics_info");
        logistics.setTrackingNo(getStr(info, "tracking_no"));
        logistics.setCompany(getStr(info, "logistics_company"));
        logistics.setOrderId(orderId);
        logistics.setPlatform(PLATFORM_ID);
        logistics.setStatusText("查询中");

        List<Logistics.LogisticsNode> nodes = new ArrayList<>();
        JsonNode traces = info.path("tracking_detail");
        if (traces.isArray()) {
            for (JsonNode trace : traces) {
                Logistics.LogisticsNode node = new Logistics.LogisticsNode();
                node.setTime(getStr(trace, "time"));
                node.setDescription(getStr(trace, "description"));
                nodes.add(node);
            }
        }
        logistics.setNodes(nodes);
        return logistics;
    }

    private ShopInfo parseShopInfo(JsonNode node) {
        ShopInfo shop = new ShopInfo();
        shop.setPlatform(PLATFORM_ID);
        shop.setShopId(getStr(node, "mall_id"));
        shop.setShopName(getStr(node, "mall_name"));
        shop.setStatus("ACTIVE");
        return shop;
    }
}
