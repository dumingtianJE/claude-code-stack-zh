package com.claude.stack.zh.ecommerce.adapter;

import com.claude.stack.zh.ecommerce.config.PlatformConfig;
import com.claude.stack.zh.ecommerce.model.*;
import com.claude.stack.zh.ecommerce.util.SignUtil;
import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.*;

/**
 * 京东宙盾（JD Open API）适配器。
 *
 * <p>API 文档：https://open.jd.com
 * <p>签名方式：MD5(appSecret + 排序参数 + appSecret)
 * <p>数据格式：价格单位为元，时间格式 "yyyy-MM-dd HH:mm:ss"
 */
public class JdAdapter extends AbstractAdapter {

    private static final String API_URL = "https://api.jd.com/routerjson";
    private static final String PLATFORM_ID = "jd";

    public JdAdapter(PlatformConfig config) {
        super(config);
    }

    @Override
    public String getPlatformId() { return PLATFORM_ID; }

    @Override
    public String getPlatformName() { return "京东"; }

    // ── 订单 ──────────────────────────────────────────────────

    @Override
    public List<Order> queryOrders(String status, String startTime, String endTime,
                                   String keyword, int page, int pageSize) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("jingdong.pop.order.search");
            Map<String, Object> paramJson = new LinkedHashMap<>();
            if (status != null) paramJson.put("orderState", mapOrderStatus(status));
            if (startTime != null) paramJson.put("startDate", startTime);
            if (endTime != null) paramJson.put("endDate", endTime);
            paramJson.put("page", String.valueOf(page));
            paramJson.put("pageSize", String.valueOf(pageSize));
            paramJson.put("sortType", "created");
            params.put("360buy_param_json", apiClient.getMapper().writeValueAsString(paramJson));
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseOrderList(result);
        } catch (Exception e) {
            log.error("查询京东订单失败", e);
            return emptyList();
        }
    }

    @Override
    public Order getOrderDetail(String orderId) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("jingdong.pop.order.get");
            Map<String, Object> paramJson = Map.of("orderId", orderId);
            params.put("360buy_param_json", apiClient.getMapper().writeValueAsString(paramJson));
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            JsonNode orderNode = result.path("jingdong_pop_order_get_response")
                    .path("result").path("orderDetail");
            return parseOrder(orderNode);
        } catch (Exception e) {
            log.error("查询京东订单详情失败: {}", orderId, e);
            return null;
        }
    }

    @Override
    public int getOrderCount(String status) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("jingdong.pop.order.search");
            Map<String, Object> paramJson = new LinkedHashMap<>();
            if (status != null) paramJson.put("orderState", mapOrderStatus(status));
            paramJson.put("page", "1");
            paramJson.put("pageSize", "1");
            params.put("360buy_param_json", apiClient.getMapper().writeValueAsString(paramJson));
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return result.path("jingdong_pop_order_search_response")
                    .path("result").path("totalNum").asInt(0);
        } catch (Exception e) {
            log.error("查询京东订单数量失败", e);
            return 0;
        }
    }

    // ── 商品 ──────────────────────────────────────────────────

    @Override
    public List<Product> queryProducts(String status, String keyword, int page, int pageSize) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("jingdong.ware.read.searchWareListing");
            Map<String, Object> paramJson = new LinkedHashMap<>();
            if (status != null) paramJson.put("itemStatus", mapGoodsStatus(status));
            if (keyword != null && !keyword.isEmpty()) paramJson.put("title", keyword);
            paramJson.put("page", String.valueOf(page));
            paramJson.put("pageSize", String.valueOf(pageSize));
            params.put("360buy_param_json", apiClient.getMapper().writeValueAsString(paramJson));
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            JsonNode list = result.path("jingdong_ware_read_searchWareListing_response")
                    .path("result").path("wareList");
            return parseProductList(list);
        } catch (Exception e) {
            log.error("查询京东商品失败", e);
            return emptyList();
        }
    }

    @Override
    public Product getProductDetail(String productId) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("jingdong.ware.read.findWareById");
            Map<String, Object> paramJson = Map.of("wareId", productId);
            params.put("360buy_param_json", apiClient.getMapper().writeValueAsString(paramJson));
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            JsonNode ware = result.path("jingdong_ware_read_findWareById_response")
                    .path("result").path("ware");
            return parseProduct(ware);
        } catch (Exception e) {
            log.error("查询京东商品详情失败: {}", productId, e);
            return null;
        }
    }

    @Override
    public String updatePrice(String productId, BigDecimal price) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("jingdong.ware.write.updateWarePrice");
            Map<String, Object> paramJson = Map.of("wareId", productId, "jdPrice", price.toPlainString());
            params.put("360buy_param_json", apiClient.getMapper().writeValueAsString(paramJson));
            signParams(params);

            apiClient.postForm(API_URL, params, null);
            return "京东商品 " + productId + " 价格已更新为 ¥" + price;
        } catch (Exception e) {
            return handleError("更新商品价格", e);
        }
    }

    @Override
    public String updateProductStatus(String productId, boolean listing) {
        ensureConfigured();
        try {
            String method = listing ? "jingdong.ware.write.updateWareListing"
                    : "jingdong.ware.write.updateWareDelisting";
            TreeMap<String, String> params = buildBaseParams(method);
            Map<String, Object> paramJson = Map.of("wareId", productId);
            params.put("360buy_param_json", apiClient.getMapper().writeValueAsString(paramJson));
            signParams(params);

            apiClient.postForm(API_URL, params, null);
            return "京东商品 " + productId + " 已" + (listing ? "上架" : "下架");
        } catch (Exception e) {
            return handleError("更新商品状态", e);
        }
    }

    // ── 库存 ──────────────────────────────────────────────────

    @Override
    public List<Inventory> queryInventory(String productId) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("jingdong.ware.read.getWareStock");
            Map<String, Object> paramJson = Map.of("wareId", productId);
            params.put("360buy_param_json", apiClient.getMapper().writeValueAsString(paramJson));
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseInventoryList(result, productId);
        } catch (Exception e) {
            log.error("查询京东库存失败", e);
            return emptyList();
        }
    }

    @Override
    public String updateInventory(String productId, String skuId, int quantity) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("jingdong.ware.write.updateWareStock");
            Map<String, Object> paramJson = new LinkedHashMap<>();
            paramJson.put("wareId", productId);
            paramJson.put("stockNum", quantity);
            if (skuId != null) paramJson.put("skuId", skuId);
            params.put("360buy_param_json", apiClient.getMapper().writeValueAsString(paramJson));
            signParams(params);

            apiClient.postForm(API_URL, params, null);
            return "京东商品 " + productId + " 库存已更新为 " + quantity;
        } catch (Exception e) {
            return handleError("更新库存", e);
        }
    }

    // ── 物流 ──────────────────────────────────────────────────

    @Override
    public Logistics getLogistics(String orderId, String trackingNo) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("jingdong.pop.order.logistics.get");
            Map<String, Object> paramJson = Map.of("orderId", orderId);
            params.put("360buy_param_json", apiClient.getMapper().writeValueAsString(paramJson));
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseLogistics(result, orderId);
        } catch (Exception e) {
            log.error("查询京东物流失败: {}", orderId, e);
            return null;
        }
    }

    // ── 店铺 ──────────────────────────────────────────────────

    @Override
    public ShopInfo getShopInfo() {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("jingdong.pop.shop.getShopInfo");
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            JsonNode data = result.path("jingdong_pop_shop_getShopInfo_response")
                    .path("result").path("shopInfo");
            return parseShopInfo(data);
        } catch (Exception e) {
            log.error("查询京东店铺信息失败", e);
            return null;
        }
    }

    // ── 内部方法 ──────────────────────────────────────────────

    private TreeMap<String, String> buildBaseParams(String method) {
        TreeMap<String, String> params = new TreeMap<>();
        params.put("method", method);
        params.put("app_key", getConfig("APP_KEY"));
        params.put("access_token", getConfig("ACCESS_TOKEN"));
        params.put("timestamp", currentTimestamp());
        params.put("format", "json");
        params.put("v", "2.0");
        return params;
    }

    private void signParams(TreeMap<String, String> params) {
        params.put("sign", SignUtil.signJd(params, getConfig("APP_SECRET")));
    }

    private String mapOrderStatus(String status) {
        return switch (status.toUpperCase()) {
            case "PENDING_PAY" -> "WAIT_SELLER_STOCK_OUT";
            case "PAID" -> "WAIT_SELLER_STOCK_OUT";
            case "SHIPPED" -> "WAIT_GOODS_RECEIVE_CONFIRM";
            case "COMPLETED" -> "FINISHED_L";
            case "CLOSED" -> "TRADE_CANCELED";
            default -> status;
        };
    }

    private String mapGoodsStatus(String status) {
        return switch (status.toUpperCase()) {
            case "LISTING" -> "NEVER_ONSALE";
            case "DELISTED" -> "OFF_SHELF";
            default -> status;
        };
    }

    private List<Order> parseOrderList(JsonNode result) {
        List<Order> orders = new ArrayList<>();
        JsonNode list = result.path("jingdong_pop_order_search_response")
                .path("result").path("orderList");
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
        order.setOrderId(getStr(node, "orderId"));
        order.setPlatform(PLATFORM_ID);
        order.setStatusText(getStr(node, "orderStateRemark", ""));
        order.setStatus(mapJdStatus(getStr(node, "orderState", "")));
        order.setTotalAmount(new BigDecimal(getStr(node, "orderTotalPrice", "0")));
        order.setPayAmount(new BigDecimal(getStr(node, "paymentPrice", "0")));
        order.setFreight(new BigDecimal(getStr(node, "freightPrice", "0")));
        order.setBuyerNick(getStr(node, "pin"));
        order.setReceiverName(getStr(node, "fullname"));
        order.setReceiverPhone(getStr(node, "mobile"));
        order.setReceiverAddress(getStr(node, "fullAddress"));
        order.setCreateTime(getStr(node, "created"));
        order.setBuyerRemark(getStr(node, "orderRemark"));
        order.setTrackingNo(getStr(node, "waybillCode"));
        order.setTrackingCompany(getStr(node, "logisticsCompany"));

        List<OrderItem> items = new ArrayList<>();
        JsonNode itemList = node.path("itemInfoList");
        if (itemList.isArray()) {
            for (JsonNode itemNode : itemList) {
                OrderItem item = new OrderItem();
                item.setProductId(getStr(itemNode, "wareId"));
                item.setSkuId(getStr(itemNode, "skuId"));
                item.setProductName(getStr(itemNode, "wareName"));
                item.setPrice(new BigDecimal(getStr(itemNode, "jdPrice", "0")));
                item.setQuantity(getInt(itemNode, "wareNum", 1));
                items.add(item);
            }
        }
        order.setItems(items);
        return order;
    }

    private String mapJdStatus(String status) {
        return switch (status) {
            case "WAIT_SELLER_STOCK_OUT" -> "PAID";
            case "WAIT_GOODS_RECEIVE_CONFIRM" -> "SHIPPED";
            case "FINISHED_L" -> "COMPLETED";
            case "TRADE_CANCELED" -> "CLOSED";
            default -> "UNKNOWN";
        };
    }

    private List<Product> parseProductList(JsonNode list) {
        List<Product> products = new ArrayList<>();
        if (list != null && list.isArray()) {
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
        product.setProductId(getStr(node, "wareId"));
        product.setPlatform(PLATFORM_ID);
        product.setTitle(getStr(node, "title"));
        product.setPrice(new BigDecimal(getStr(node, "jdPrice", "0")));
        product.setStock(getInt(node, "stockNum"));
        product.setMainImageUrl(getStr(node, "imagePath"));
        product.setStatus("LISTING");
        product.setStatusText("在售");
        return product;
    }

    private List<Inventory> parseInventoryList(JsonNode result, String productId) {
        List<Inventory> list = new ArrayList<>();
        JsonNode stockList = result.path("jingdong_ware_read_getWareStock_response")
                .path("result").path("stockList");
        if (stockList.isArray()) {
            for (JsonNode node : stockList) {
                Inventory inv = new Inventory();
                inv.setProductId(productId);
                inv.setSkuId(getStr(node, "skuId"));
                inv.setPlatform(PLATFORM_ID);
                inv.setAvailableStock(getInt(node, "stockNum"));
                inv.setTotalStock(getInt(node, "stockNum"));
                inv.setWarehouse(getStr(node, "warehouseName"));
                list.add(inv);
            }
        }
        return list;
    }

    private Logistics parseLogistics(JsonNode result, String orderId) {
        Logistics logistics = new Logistics();
        JsonNode data = result.path("jingdong_pop_order_logistics_get_response")
                .path("result");
        logistics.setOrderId(orderId);
        logistics.setPlatform(PLATFORM_ID);
        logistics.setTrackingNo(getStr(data, "waybillCode"));
        logistics.setCompany(getStr(data, "logisticsCompany"));
        logistics.setStatusText(getStr(data, "state", "查询中"));

        List<Logistics.LogisticsNode> nodes = new ArrayList<>();
        JsonNode traces = data.path("trackingList");
        if (traces.isArray()) {
            for (JsonNode trace : traces) {
                Logistics.LogisticsNode node = new Logistics.LogisticsNode();
                node.setTime(getStr(trace, "time"));
                node.setDescription(getStr(trace, "context"));
                nodes.add(node);
            }
        }
        logistics.setNodes(nodes);
        return logistics;
    }

    private ShopInfo parseShopInfo(JsonNode data) {
        ShopInfo shop = new ShopInfo();
        shop.setPlatform(PLATFORM_ID);
        shop.setShopId(getStr(data, "shopId"));
        shop.setShopName(getStr(data, "shopName"));
        shop.setStatus("ACTIVE");
        return shop;
    }
}
