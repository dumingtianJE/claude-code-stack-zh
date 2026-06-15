package com.claude.stack.zh.ecommerce.adapter;

import com.claude.stack.zh.ecommerce.config.PlatformConfig;
import com.claude.stack.zh.ecommerce.model.*;
import com.claude.stack.zh.ecommerce.util.SignUtil;
import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.*;

/**
 * 抖音电商（抖店）开放平台适配器。
 *
 * <p>API 文档：https://op.jinritemai.com/docs/api-docs
 * <p>签名方式：MD5(appSecret + method + paramJson + timestamp + version + appSecret)
 * <p>数据格式：价格单位为分
 */
public class DouyinAdapter extends AbstractAdapter {

    private static final String API_URL = "https://openapi-fxg.jinritemai.com";
    private static final String PLATFORM_ID = "douyin";

    public DouyinAdapter(PlatformConfig config) {
        super(config);
    }

    @Override
    public String getPlatformId() { return PLATFORM_ID; }

    @Override
    public String getPlatformName() { return "抖音电商"; }

    // ── 订单 ──────────────────────────────────────────────────

    @Override
    public List<Order> queryOrders(String status, String startTime, String endTime,
                                   String keyword, int page, int pageSize) {
        ensureConfigured();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            if (status != null) body.put("order_status", mapOrderStatus(status));
            Map<String, Object> createTimeRange = new LinkedHashMap<>();
            if (startTime != null) createTimeRange.put("start_time", parseTimestamp(startTime));
            if (endTime != null) createTimeRange.put("end_time", parseTimestamp(endTime));
            if (!createTimeRange.isEmpty()) body.put("create_time", createTimeRange);
            body.put("page", String.valueOf(page));
            body.put("size", String.valueOf(pageSize));
            body.put("order_by", "create_time");
            body.put("is_desc", true);

            JsonNode result = callApi("/order/searchList", body);
            return parseOrderList(result);
        } catch (Exception e) {
            log.error("查询抖音订单失败", e);
            return emptyList();
        }
    }

    @Override
    public Order getOrderDetail(String orderId) {
        ensureConfigured();
        try {
            Map<String, Object> body = Map.of("order_id", orderId);
            JsonNode result = callApi("/order/orderDetail", body);
            JsonNode orderNode = result.path("data");
            return parseOrder(orderNode);
        } catch (Exception e) {
            log.error("查询抖音订单详情失败: {}", orderId, e);
            return null;
        }
    }

    @Override
    public int getOrderCount(String status) {
        ensureConfigured();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            if (status != null) body.put("order_status", mapOrderStatus(status));
            JsonNode result = callApi("/order/searchList", body);
            return result.path("data").path("total").asInt(0);
        } catch (Exception e) {
            log.error("查询抖音订单数量失败", e);
            return 0;
        }
    }

    // ── 商品 ──────────────────────────────────────────────────

    @Override
    public List<Product> queryProducts(String status, String keyword, int page, int pageSize) {
        ensureConfigured();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            if (status != null) body.put("status", mapGoodsStatus(status));
            if (keyword != null && !keyword.isEmpty()) body.put("name", keyword);
            body.put("page", String.valueOf(page));
            body.put("size", String.valueOf(pageSize));

            JsonNode result = callApi("/product/listV2", body);
            return parseProductList(result);
        } catch (Exception e) {
            log.error("查询抖音商品失败", e);
            return emptyList();
        }
    }

    @Override
    public Product getProductDetail(String productId) {
        ensureConfigured();
        try {
            Map<String, Object> body = Map.of("product_id", productId);
            JsonNode result = callApi("/product/detail", body);
            return parseProduct(result.path("data"));
        } catch (Exception e) {
            log.error("查询抖音商品详情失败: {}", productId, e);
            return null;
        }
    }

    @Override
    public String updatePrice(String productId, BigDecimal price) {
        ensureConfigured();
        try {
            long priceFen = price.multiply(BigDecimal.valueOf(100)).longValue();
            Map<String, Object> body = Map.of("product_id", productId, "discount_price", priceFen);
            callApi("/product/editPrice", body);
            return "抖音商品 " + productId + " 价格已更新为 ¥" + price;
        } catch (Exception e) {
            return handleError("更新商品价格", e);
        }
    }

    @Override
    public String updateProductStatus(String productId, boolean listing) {
        ensureConfigured();
        try {
            String method = listing ? "/product/setStatusToOnShelf" : "/product/setStatusToOffShelf";
            Map<String, Object> body = Map.of("product_id", productId);
            callApi(method, body);
            return "抖音商品 " + productId + " 已" + (listing ? "上架" : "下架");
        } catch (Exception e) {
            return handleError("更新商品状态", e);
        }
    }

    // ── 库存 ──────────────────────────────────────────────────

    @Override
    public List<Inventory> queryInventory(String productId) {
        ensureConfigured();
        try {
            Map<String, Object> body = Map.of("product_id", productId);
            JsonNode result = callApi("/stock/list", body);
            return parseInventoryList(result, productId);
        } catch (Exception e) {
            log.error("查询抖音库存失败", e);
            return emptyList();
        }
    }

    @Override
    public String updateInventory(String productId, String skuId, int quantity) {
        ensureConfigured();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("product_id", productId);
            if (skuId != null) body.put("sku_id", skuId);
            body.put("stock_num", quantity);
            body.put("incremental", false);
            callApi("/stock/num", body);
            return "抖音商品 " + productId + " 库存已更新为 " + quantity;
        } catch (Exception e) {
            return handleError("更新库存", e);
        }
    }

    // ── 物流 ──────────────────────────────────────────────────

    @Override
    public Logistics getLogistics(String orderId, String trackingNo) {
        ensureConfigured();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("order_id", orderId);
            if (trackingNo != null) body.put("logistics_id", trackingNo);
            JsonNode result = callApi("/order/logisticsAddMultiPack", body);
            return parseLogistics(result, orderId);
        } catch (Exception e) {
            log.error("查询抖音物流失败: {}", orderId, e);
            return null;
        }
    }

    // ── 店铺 ──────────────────────────────────────────────────

    @Override
    public ShopInfo getShopInfo() {
        ensureConfigured();
        try {
            JsonNode result = callApi("/shop/getShopInfo", Map.of());
            JsonNode data = result.path("data");
            return parseShopInfo(data);
        } catch (Exception e) {
            log.error("查询抖音店铺信息失败", e);
            return null;
        }
    }

    // ── 内部方法 ──────────────────────────────────────────────

    private JsonNode callApi(String path, Map<String, Object> body) throws Exception {
        String appKey = getConfig("APP_KEY");
        String appSecret = getConfig("APP_SECRET");
        String accessToken = getConfig("ACCESS_TOKEN");
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000);

        // 构建签名
        String paramJson = apiClient.getMapper().writeValueAsString(body);
        String signStr = appSecret + "method" + path + "param_json" + paramJson
                + "timestamp" + timestamp + "v" + "2" + appSecret;
        String sign = SignUtil.md5(signStr);

        String url = API_URL + path
                + "?app_key=" + appKey
                + "&timestamp=" + timestamp
                + "&v=2"
                + "&sign=" + sign
                + "&access_token=" + accessToken;

        return apiClient.postJson(url, paramJson, null);
    }

    private String mapOrderStatus(String status) {
        return switch (status.toUpperCase()) {
            case "PENDING_PAY" -> "1";
            case "PAID" -> "2";
            case "SHIPPED" -> "3";
            case "COMPLETED" -> "4";
            case "CLOSED" -> "5";
            default -> status;
        };
    }

    private String mapGoodsStatus(String status) {
        return switch (status.toUpperCase()) {
            case "LISTING" -> "0";
            case "DELISTED" -> "1";
            default -> status;
        };
    }

    private List<Order> parseOrderList(JsonNode result) {
        List<Order> orders = new ArrayList<>();
        JsonNode list = result.path("data").path("list");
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
        order.setOrderId(getStr(node, "order_id"));
        order.setPlatform(PLATFORM_ID);
        order.setStatusText(getStr(node, "order_status_msg", ""));
        order.setStatus(getStr(node, "order_status", "UNKNOWN"));
        order.setTotalAmount(BigDecimal.valueOf(getLong(node, "pay_amount", 0) / 100.0));
        order.setPayAmount(BigDecimal.valueOf(getLong(node, "pay_amount", 0) / 100.0));
        order.setFreight(BigDecimal.valueOf(getLong(node, "post_amount", 0) / 100.0));
        order.setCreateTime(getStr(node, "create_time"));
        order.setBuyerRemark(getStr(node, "buyer_words"));
        order.setSellerRemark(getStr(node, "seller_words"));
        order.setTrackingNo(getStr(node, "logistics_id"));

        JsonNode receiver = node.path("post_receiver");
        order.setReceiverName(getStr(receiver, "name"));
        order.setReceiverPhone(getStr(receiver, "tel"));
        order.setReceiverAddress(getStr(receiver, "addr_str"));

        List<OrderItem> items = new ArrayList<>();
        JsonNode skuOrderList = node.path("sku_order_list");
        if (skuOrderList.isArray()) {
            for (JsonNode itemNode : skuOrderList) {
                OrderItem item = new OrderItem();
                item.setProductId(getStr(itemNode, "product_id"));
                item.setSkuId(getStr(itemNode, "sku_id"));
                item.setProductName(getStr(itemNode, "product_name"));
                item.setPrice(BigDecimal.valueOf(getLong(itemNode, "origin_amount", 0) / 100.0));
                item.setQuantity(getInt(itemNode, "item_num", 1));
                items.add(item);
            }
        }
        order.setItems(items);
        return order;
    }

    private List<Product> parseProductList(JsonNode result) {
        List<Product> products = new ArrayList<>();
        JsonNode list = result.path("data").path("list");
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
        product.setProductId(getStr(node, "product_id"));
        product.setPlatform(PLATFORM_ID);
        product.setTitle(getStr(node, "name"));
        product.setPrice(BigDecimal.valueOf(getLong(node, "discount_price", 0) / 100.0));
        product.setMarketPrice(BigDecimal.valueOf(getLong(node, "market_price", 0) / 100.0));
        product.setStock(getInt(node, "stock_num"));
        product.setTotalSales(getInt(node, "sold_count"));
        product.setMainImageUrl(getStr(node, "img"));
        int status = getInt(node, "status");
        product.setStatus(status == 0 ? "LISTING" : "DELISTED");
        product.setStatusText(status == 0 ? "在售" : "下架");
        return product;
    }

    private List<Inventory> parseInventoryList(JsonNode result, String productId) {
        List<Inventory> list = new ArrayList<>();
        JsonNode skuList = result.path("data").path("sku_list");
        if (skuList.isArray()) {
            for (JsonNode node : skuList) {
                Inventory inv = new Inventory();
                inv.setProductId(productId);
                inv.setSkuId(getStr(node, "sku_id"));
                inv.setPlatform(PLATFORM_ID);
                inv.setAvailableStock(getInt(node, "stock_num"));
                inv.setTotalStock(getInt(node, "stock_num"));
                list.add(inv);
            }
        }
        return list;
    }

    private Logistics parseLogistics(JsonNode result, String orderId) {
        Logistics logistics = new Logistics();
        JsonNode data = result.path("data");
        logistics.setOrderId(orderId);
        logistics.setPlatform(PLATFORM_ID);
        logistics.setTrackingNo(getStr(data, "logistics_id"));
        logistics.setCompany(getStr(data, "company"));
        logistics.setStatusText(getStr(data, "logistics_status_msg", "查询中"));

        List<Logistics.LogisticsNode> nodes = new ArrayList<>();
        JsonNode traces = data.path("traces");
        if (traces.isArray()) {
            for (JsonNode trace : traces) {
                Logistics.LogisticsNode node = new Logistics.LogisticsNode();
                node.setTime(getStr(trace, "time"));
                node.setDescription(getStr(trace, "desc"));
                nodes.add(node);
            }
        }
        logistics.setNodes(nodes);
        return logistics;
    }

    private ShopInfo parseShopInfo(JsonNode data) {
        ShopInfo shop = new ShopInfo();
        shop.setPlatform(PLATFORM_ID);
        shop.setShopId(getStr(data, "shop_id"));
        shop.setShopName(getStr(data, "shop_name"));
        shop.setShopType(getStr(data, "shop_type"));
        shop.setStatus("ACTIVE");
        return shop;
    }
}
