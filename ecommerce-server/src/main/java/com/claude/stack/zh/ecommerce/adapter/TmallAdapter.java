package com.claude.stack.zh.ecommerce.adapter;

import com.claude.stack.zh.ecommerce.config.PlatformConfig;
import com.claude.stack.zh.ecommerce.model.*;
import com.claude.stack.zh.ecommerce.util.SignUtil;
import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.*;

/**
 * 天猫/淘宝开放平台（TOP）适配器。
 *
 * <p>API 文档：https://open.taobao.com/api.htm
 * <p>签名方式：MD5(appSecret + 排序参数 + appSecret)
 * <p>数据格式：价格单位为元（字符串），时间格式 "yyyy-MM-dd HH:mm:ss"
 */
public class TmallAdapter extends AbstractAdapter {

    private static final String API_URL = "https://eco.taobao.com/router/rest";
    private static final String PLATFORM_ID = "tmall";

    public TmallAdapter(PlatformConfig config) {
        super(config);
    }

    @Override
    public String getPlatformId() { return PLATFORM_ID; }

    @Override
    public String getPlatformName() { return "天猫/淘宝"; }

    // ── 订单 ──────────────────────────────────────────────────

    @Override
    public List<Order> queryOrders(String status, String startTime, String endTime,
                                   String keyword, int page, int pageSize) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("taobao.trades.sold.get");
            if (status != null) params.put("status", mapOrderStatus(status));
            if (startTime != null) params.put("start_created", startTime);
            if (endTime != null) params.put("end_created", endTime);
            params.put("page_no", String.valueOf(page));
            params.put("page_size", String.valueOf(pageSize));
            params.put("fields", "tid,status,payment,created,pay_time,buyer_nick,"
                    + "receiver_name,receiver_mobile,receiver_address,orders,buyer_message,seller_flag");
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseOrderList(result);
        } catch (Exception e) {
            log.error("查询天猫订单失败", e);
            return emptyList();
        }
    }

    @Override
    public Order getOrderDetail(String orderId) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("taobao.trade.get");
            params.put("tid", orderId);
            params.put("fields", "tid,status,payment,created,pay_time,buyer_nick,"
                    + "receiver_name,receiver_mobile,receiver_address,orders,"
                    + "buyer_message,seller_flag,shipping_type,invoice_no");
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            JsonNode tradeNode = result.path("trade_get_response").path("trade");
            return parseOrder(tradeNode);
        } catch (Exception e) {
            log.error("查询天猫订单详情失败: {}", orderId, e);
            return null;
        }
    }

    @Override
    public int getOrderCount(String status) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("taobao.trades.sold.get");
            if (status != null) params.put("status", mapOrderStatus(status));
            params.put("page_no", "1");
            params.put("page_size", "1");
            params.put("fields", "tid");
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return result.path("trades_sold_get_response").path("total_results").asInt(0);
        } catch (Exception e) {
            log.error("查询天猫订单数量失败", e);
            return 0;
        }
    }

    // ── 商品 ──────────────────────────────────────────────────

    @Override
    public List<Product> queryProducts(String status, String keyword, int page, int pageSize) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("taobao.items.onsale.get");
            if (keyword != null && !keyword.isEmpty()) params.put("q", keyword);
            params.put("page_no", String.valueOf(page));
            params.put("page_size", String.valueOf(pageSize));
            params.put("fields", "num_iid,title,price,pic_url,num,sold_quantity,item_status");
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseProductList(result.path("items_onsale_get_response").path("items"));
        } catch (Exception e) {
            log.error("查询天猫商品失败", e);
            return emptyList();
        }
    }

    @Override
    public Product getProductDetail(String productId) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("taobao.item.get");
            params.put("num_iid", productId);
            params.put("fields", "num_iid,title,price,pic_url,num,sold_quantity,"
                    + "item_status,sub_title,cid,props,skus");
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseProduct(result.path("item_get_response").path("item"));
        } catch (Exception e) {
            log.error("查询天猫商品详情失败: {}", productId, e);
            return null;
        }
    }

    @Override
    public String updatePrice(String productId, BigDecimal price) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("taobao.item.price.update");
            params.put("num_iid", productId);
            params.put("price", price.toPlainString());
            signParams(params);

            apiClient.postForm(API_URL, params, null);
            return "天猫商品 " + productId + " 价格已更新为 ¥" + price;
        } catch (Exception e) {
            return handleError("更新商品价格", e);
        }
    }

    @Override
    public String updateProductStatus(String productId, boolean listing) {
        ensureConfigured();
        try {
            String method = listing ? "taobao.item.update.listing" : "taobao.item.update.delisting";
            TreeMap<String, String> params = buildBaseParams(method);
            params.put("num_iid", productId);
            signParams(params);

            apiClient.postForm(API_URL, params, null);
            return "天猫商品 " + productId + " 已" + (listing ? "上架" : "下架");
        } catch (Exception e) {
            return handleError("更新商品状态", e);
        }
    }

    // ── 库存 ──────────────────────────────────────────────────

    @Override
    public List<Inventory> queryInventory(String productId) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("taobao.item.get");
            params.put("num_iid", productId);
            params.put("fields", "num_iid,title,num,skus");
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseInventoryList(result.path("item_get_response").path("item"), productId);
        } catch (Exception e) {
            log.error("查询天猫库存失败", e);
            return emptyList();
        }
    }

    @Override
    public String updateInventory(String productId, String skuId, int quantity) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("taobao.item.quantity.update");
            params.put("num_iid", productId);
            params.put("quantity", String.valueOf(quantity));
            params.put("type", "1"); // 全量
            if (skuId != null) params.put("sku_id", skuId);
            signParams(params);

            apiClient.postForm(API_URL, params, null);
            return "天猫商品 " + productId + " 库存已更新为 " + quantity;
        } catch (Exception e) {
            return handleError("更新库存", e);
        }
    }

    // ── 物流 ──────────────────────────────────────────────────

    @Override
    public Logistics getLogistics(String orderId, String trackingNo) {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("taobao.logistics.trace.search");
            params.put("tid", orderId);
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            return parseLogistics(result, orderId);
        } catch (Exception e) {
            log.error("查询天猫物流失败: {}", orderId, e);
            return null;
        }
    }

    // ── 店铺 ──────────────────────────────────────────────────

    @Override
    public ShopInfo getShopInfo() {
        ensureConfigured();
        try {
            TreeMap<String, String> params = buildBaseParams("taobao.shop.seller.get");
            params.put("fields", "nick,shop_title,item_count,score");
            signParams(params);

            JsonNode result = apiClient.postForm(API_URL, params, null);
            JsonNode seller = result.path("shop_seller_get_response").path("seller");
            return parseShopInfo(seller);
        } catch (Exception e) {
            log.error("查询天猫店铺信息失败", e);
            return null;
        }
    }

    // ── 内部方法 ──────────────────────────────────────────────

    private TreeMap<String, String> buildBaseParams(String method) {
        TreeMap<String, String> params = new TreeMap<>();
        params.put("method", method);
        params.put("app_key", getConfig("APP_KEY"));
        params.put("session", getConfig("SESSION_KEY"));
        params.put("timestamp", currentTimestamp());
        params.put("format", "json");
        params.put("v", "2.0");
        params.put("sign_method", "md5");
        return params;
    }

    private void signParams(TreeMap<String, String> params) {
        params.put("sign", SignUtil.signMd5(params, getConfig("APP_SECRET")));
    }

    private String mapOrderStatus(String status) {
        return switch (status.toUpperCase()) {
            case "PENDING_PAY" -> "WAIT_BUYER_PAY";
            case "PAID" -> "WAIT_SELLER_SEND_GOODS";
            case "SHIPPED" -> "WAIT_BUYER_CONFIRM_GOODS";
            case "COMPLETED" -> "TRADE_FINISHED";
            case "CLOSED" -> "TRADE_CLOSED";
            default -> status;
        };
    }

    private List<Order> parseOrderList(JsonNode result) {
        List<Order> orders = new ArrayList<>();
        JsonNode list = result.path("trades_sold_get_response").path("trades").path("trade");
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
        order.setOrderId(getStr(node, "tid"));
        order.setPlatform(PLATFORM_ID);
        order.setStatusText(getStr(node, "status", ""));
        order.setStatus(mapTmallStatus(getStr(node, "status", "")));
        order.setPayAmount(new BigDecimal(getStr(node, "payment", "0")));
        order.setBuyerNick(getStr(node, "buyer_nick"));
        order.setReceiverName(getStr(node, "receiver_name"));
        order.setReceiverPhone(getStr(node, "receiver_mobile"));
        order.setReceiverAddress(getStr(node, "receiver_address"));
        order.setCreateTime(getStr(node, "created"));
        order.setPayTime(getStr(node, "pay_time"));
        order.setBuyerRemark(getStr(node, "buyer_message"));

        List<OrderItem> items = new ArrayList<>();
        JsonNode orderList = node.path("orders").path("order");
        if (orderList.isArray()) {
            for (JsonNode itemNode : orderList) {
                OrderItem item = new OrderItem();
                item.setProductId(getStr(itemNode, "num_iid"));
                item.setSkuId(getStr(itemNode, "sku_id"));
                item.setProductName(getStr(itemNode, "title"));
                item.setSkuDesc(getStr(itemNode, "sku_properties_name"));
                item.setPrice(new BigDecimal(getStr(itemNode, "price", "0")));
                item.setQuantity(getInt(itemNode, "num", 1));
                item.setImageUrl(getStr(itemNode, "pic_path"));
                items.add(item);
            }
        }
        order.setItems(items);
        return order;
    }

    private String mapTmallStatus(String status) {
        return switch (status) {
            case "WAIT_BUYER_PAY" -> "PENDING_PAY";
            case "WAIT_SELLER_SEND_GOODS" -> "PAID";
            case "WAIT_BUYER_CONFIRM_GOODS" -> "SHIPPED";
            case "TRADE_FINISHED" -> "COMPLETED";
            case "TRADE_CLOSED" -> "CLOSED";
            default -> "UNKNOWN";
        };
    }

    private List<Product> parseProductList(JsonNode list) {
        List<Product> products = new ArrayList<>();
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
        product.setProductId(getStr(node, "num_iid"));
        product.setPlatform(PLATFORM_ID);
        product.setTitle(getStr(node, "title"));
        product.setSubtitle(getStr(node, "sub_title"));
        product.setPrice(new BigDecimal(getStr(node, "price", "0")));
        product.setStock(getInt(node, "num"));
        product.setTotalSales(getInt(node, "sold_quantity"));
        product.setMainImageUrl(getStr(node, "pic_url"));
        product.setStatus("LISTING");
        product.setStatusText("在售");
        return product;
    }

    private List<Inventory> parseInventoryList(JsonNode item, String productId) {
        List<Inventory> list = new ArrayList<>();
        if (item == null || item.isMissingNode()) return list;
        JsonNode skuList = item.path("skus").path("sku");
        if (skuList.isArray()) {
            for (JsonNode node : skuList) {
                Inventory inv = new Inventory();
                inv.setProductId(productId);
                inv.setSkuId(getStr(node, "sku_id"));
                inv.setSkuDesc(getStr(node, "properties_name"));
                inv.setPlatform(PLATFORM_ID);
                inv.setAvailableStock(getInt(node, "quantity"));
                inv.setTotalStock(getInt(node, "quantity"));
                list.add(inv);
            }
        } else {
            Inventory inv = new Inventory();
            inv.setProductId(productId);
            inv.setProductName(getStr(item, "title"));
            inv.setPlatform(PLATFORM_ID);
            inv.setAvailableStock(getInt(item, "num"));
            inv.setTotalStock(getInt(item, "num"));
            list.add(inv);
        }
        return list;
    }

    private Logistics parseLogistics(JsonNode result, String orderId) {
        Logistics logistics = new Logistics();
        logistics.setOrderId(orderId);
        logistics.setPlatform(PLATFORM_ID);

        JsonNode data = result.path("logistics_trace_search_response");
        logistics.setTrackingNo(getStr(data, "mail_no"));
        logistics.setCompany(getStr(data, "company_name"));
        logistics.setStatusText("查询中");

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

    private ShopInfo parseShopInfo(JsonNode seller) {
        ShopInfo shop = new ShopInfo();
        shop.setPlatform(PLATFORM_ID);
        shop.setShopName(getStr(seller, "shop_title"));
        shop.setContactName(getStr(seller, "nick"));
        shop.setProductCount(getInt(seller, "item_count"));
        shop.setScore(getDouble(seller, "score"));
        shop.setStatus("ACTIVE");
        return shop;
    }
}
