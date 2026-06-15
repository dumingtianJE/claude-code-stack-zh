package com.claude.stack.zh.ecommerce;

import com.claude.stack.zh.ecommerce.adapter.*;
import com.claude.stack.zh.ecommerce.config.PlatformConfig;
import com.claude.stack.zh.ecommerce.model.*;
import com.claude.stack.zh.ecommerce.sse.JavalinMcpSseServer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import java.math.BigDecimal;
import java.util.*;

/**
 * 电商多平台 MCP Server — 统一对接拼多多/抖音/天猫/京东。
 *
 * <p>通过平台适配器模式，将各电商平台 API 统一为 12 个 MCP 工具，
 * 供电商管理智能体调用。
 *
 * <p>工具列表:
 * <ul>
 *   <li>ecom_platforms — 列出平台及配置状态</li>
 *   <li>ecom_order_list — 查询订单列表</li>
 *   <li>ecom_order_detail — 查询订单详情</li>
 *   <li>ecom_order_count — 订单数量统计</li>
 *   <li>ecom_product_list — 查询商品列表</li>
 *   <li>ecom_product_detail — 查询商品详情</li>
 *   <li>ecom_price_update — 更新商品价格</li>
 *   <li>ecom_product_status — 商品上架/下架</li>
 *   <li>ecom_inventory — 查询库存</li>
 *   <li>ecom_inventory_update — 更新库存</li>
 *   <li>ecom_logistics — 查询物流</li>
 *   <li>ecom_shop_info — 查询店铺信息</li>
 * </ul>
 */
public class EcommerceMcpServer {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final PlatformConfig platformConfig = new PlatformConfig();
    private static final Map<String, EcommerceAdapter> adapters = new LinkedHashMap<>();

    public static void main(String[] args) throws Exception {
        // 注册所有平台适配器
        adapters.put("pdd", new PddAdapter(platformConfig));
        adapters.put("douyin", new DouyinAdapter(platformConfig));
        adapters.put("tmall", new TmallAdapter(platformConfig));
        adapters.put("jd", new JdAdapter(platformConfig));

        // 解析传输模式参数
        String transport = "stdio";
        int port = 8082;
        for (int i = 0; i < args.length; i++) {
            if (args[i].startsWith("--transport=")) {
                transport = args[i].substring("--transport=".length());
            } else if (args[i].startsWith("--port=")) {
                port = Integer.parseInt(args[i].substring("--port=".length()));
            }
        }

        if ("sse".equalsIgnoreCase(transport)) {
            runSseMode(port);
        } else {
            runStdioMode();
        }
    }

    private static void runStdioMode() throws Exception {
        StdioServerTransportProvider transport = new StdioServerTransportProvider();

        McpSyncServer server = McpServer.sync(transport)
                .serverInfo("电商多平台 MCP 服务", "0.3.0")
                .tools(
                        listPlatformsTool(),
                        orderListTool(),
                        orderDetailTool(),
                        orderCountTool(),
                        productListTool(),
                        productDetailTool(),
                        priceUpdateTool(),
                        productStatusTool(),
                        inventoryQueryTool(),
                        inventoryUpdateTool(),
                        logisticsTool(),
                        shopInfoTool()
                )
                .build();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.err.println("[ecommerce-server] 正在关闭 MCP 服务...");
            server.close();
        }));

        Thread.currentThread().join();
    }

    private static void runSseMode(int port) throws Exception {
        JavalinMcpSseServer sseServer = new JavalinMcpSseServer("电商多平台 MCP 服务", "0.3.0");

        // 注册 12 个电商工具
        sseServer.addTool("ecom_platforms",
                "列出所有支持的电商平台及其配置状态。",
                schemaJson(Map.of("type", "object", "properties", Map.of())),
                args -> {
                    StringBuilder sb = new StringBuilder("支持的电商平台:\n\n");
                    Map<String, Boolean> statusMap = platformConfig.getAllStatus();
                    String[][] info = {
                            {"pdd", "拼多多", "PDD_CLIENT_ID, PDD_CLIENT_SECRET, PDD_ACCESS_TOKEN"},
                            {"douyin", "抖音电商", "DOUYIN_APP_KEY, DOUYIN_APP_SECRET, DOUYIN_ACCESS_TOKEN"},
                            {"tmall", "天猫/淘宝", "TMALL_APP_KEY, TMALL_APP_SECRET, TMALL_ACCESS_TOKEN, TMALL_SESSION_KEY"},
                            {"jd", "京东", "JD_APP_KEY, JD_APP_SECRET, JD_ACCESS_TOKEN"}
                    };
                    for (String[] p : info) {
                        boolean configured = statusMap.getOrDefault(p[0], false);
                        sb.append(configured ? "[已配置] " : "[未配置] ").append(p[1]).append(" (").append(p[0]).append(")\n")
                                .append("  环境变量: ").append(p[2]).append("\n\n");
                    }
                    long configured = statusMap.values().stream().filter(v -> v).count();
                    sb.append("已配置: ").append(configured).append("/").append(statusMap.size()).append(" 个平台");
                    return sb.toString();
                });

        sseServer.addTool("ecom_order_list",
                "查询电商平台订单列表。支持按状态、时间范围、关键词筛选。",
                schemaJson(Map.of("type", "object", "properties", Map.of(
                        "platform", Map.of("type", "string", "description", "平台标识: pdd / douyin / tmall / jd"),
                        "status", Map.of("type", "string", "description", "订单状态(可选): PENDING_PAY / PAID / SHIPPED / COMPLETED / REFUNDING / CLOSED"),
                        "start_time", Map.of("type", "string", "description", "开始时间(可选), 格式: yyyy-MM-dd HH:mm:ss"),
                        "end_time", Map.of("type", "string", "description", "结束时间(可选), 格式: yyyy-MM-dd HH:mm:ss"),
                        "keyword", Map.of("type", "string", "description", "搜索关键词(可选)"),
                        "page", Map.of("type", "integer", "description", "页码, 默认 1"),
                        "page_size", Map.of("type", "integer", "description", "每页数量, 默认 20")
                ), "required", List.of("platform"))),
                args -> {
                    EcommerceAdapter adapter = getAdapter(args);
                    int page = getInt(args, "page", 1);
                    int pageSize = getInt(args, "page_size", 20);
                    List<Order> orders = adapter.queryOrders(
                            getStr(args, "status"), getStr(args, "start_time"),
                            getStr(args, "end_time"), getStr(args, "keyword"), page, pageSize);
                    return formatOrderList(orders, adapter.getPlatformName(), page);
                });

        sseServer.addTool("ecom_order_detail",
                "查询单个订单的完整详情。",
                schemaJson(Map.of("type", "object", "properties", Map.of(
                        "platform", Map.of("type", "string", "description", "平台标识: pdd / douyin / tmall / jd"),
                        "order_id", Map.of("type", "string", "description", "平台订单号")
                ), "required", List.of("platform", "order_id"))),
                args -> {
                    EcommerceAdapter adapter = getAdapter(args);
                    Order order = adapter.getOrderDetail(getStr(args, "order_id"));
                    return order != null ? order.toString() : "未找到订单: " + getStr(args, "order_id");
                });

        sseServer.addTool("ecom_order_count",
                "获取平台订单数量统计。",
                schemaJson(Map.of("type", "object", "properties", Map.of(
                        "platform", Map.of("type", "string", "description", "平台标识: pdd / douyin / tmall / jd"),
                        "status", Map.of("type", "string", "description", "订单状态(可选)")
                ), "required", List.of("platform"))),
                args -> {
                    EcommerceAdapter adapter = getAdapter(args);
                    int count = adapter.getOrderCount(getStr(args, "status"));
                    String label = getStr(args, "status").isEmpty() ? "全部订单" : getStr(args, "status");
                    return adapter.getPlatformName() + " " + label + "数量: " + count;
                });

        sseServer.addTool("ecom_product_list",
                "查询电商平台商品列表。",
                schemaJson(Map.of("type", "object", "properties", Map.of(
                        "platform", Map.of("type", "string", "description", "平台标识: pdd / douyin / tmall / jd"),
                        "status", Map.of("type", "string", "description", "商品状态(可选): LISTING / DELISTED"),
                        "keyword", Map.of("type", "string", "description", "搜索关键词(可选)"),
                        "page", Map.of("type", "integer", "description", "页码, 默认 1"),
                        "page_size", Map.of("type", "integer", "description", "每页数量, 默认 20")
                ), "required", List.of("platform"))),
                args -> {
                    EcommerceAdapter adapter = getAdapter(args);
                    int page = getInt(args, "page", 1);
                    int pageSize = getInt(args, "page_size", 20);
                    List<Product> products = adapter.queryProducts(
                            getStr(args, "status"), getStr(args, "keyword"), page, pageSize);
                    return formatProductList(products, adapter.getPlatformName(), page);
                });

        sseServer.addTool("ecom_product_detail",
                "查询单个商品的完整详情。",
                schemaJson(Map.of("type", "object", "properties", Map.of(
                        "platform", Map.of("type", "string", "description", "平台标识: pdd / douyin / tmall / jd"),
                        "product_id", Map.of("type", "string", "description", "平台商品 ID")
                ), "required", List.of("platform", "product_id"))),
                args -> {
                    EcommerceAdapter adapter = getAdapter(args);
                    Product product = adapter.getProductDetail(getStr(args, "product_id"));
                    return product != null ? product.toString() : "未找到商品: " + getStr(args, "product_id");
                });

        sseServer.addTool("ecom_price_update",
                "更新商品价格。注意：此操作会直接影响平台展示价格。",
                schemaJson(Map.of("type", "object", "properties", Map.of(
                        "platform", Map.of("type", "string", "description", "平台标识: pdd / douyin / tmall / jd"),
                        "product_id", Map.of("type", "string", "description", "平台商品 ID"),
                        "price", Map.of("type", "number", "description", "新价格（单位：元）")
                ), "required", List.of("platform", "product_id", "price"))),
                args -> {
                    EcommerceAdapter adapter = getAdapter(args);
                    double priceVal = getDouble(args, "price", 0);
                    if (priceVal <= 0) throw new IllegalArgumentException("价格必须大于 0，当前: " + priceVal);
                    return adapter.updatePrice(getStr(args, "product_id"), BigDecimal.valueOf(priceVal));
                });

        sseServer.addTool("ecom_product_status",
                "商品上架或下架操作。",
                schemaJson(Map.of("type", "object", "properties", Map.of(
                        "platform", Map.of("type", "string", "description", "平台标识: pdd / douyin / tmall / jd"),
                        "product_id", Map.of("type", "string", "description", "平台商品 ID"),
                        "action", Map.of("type", "string", "description", "操作: listing(上架) / delisting(下架)")
                ), "required", List.of("platform", "product_id", "action"))),
                args -> {
                    EcommerceAdapter adapter = getAdapter(args);
                    boolean listing = "listing".equalsIgnoreCase(getStr(args, "action"));
                    return adapter.updateProductStatus(getStr(args, "product_id"), listing);
                });

        sseServer.addTool("ecom_inventory",
                "查询商品库存信息。",
                schemaJson(Map.of("type", "object", "properties", Map.of(
                        "platform", Map.of("type", "string", "description", "平台标识: pdd / douyin / tmall / jd"),
                        "product_id", Map.of("type", "string", "description", "平台商品 ID（可选）")
                ), "required", List.of("platform"))),
                args -> {
                    EcommerceAdapter adapter = getAdapter(args);
                    List<Inventory> inventories = adapter.queryInventory(getStr(args, "product_id"));
                    return formatInventoryList(inventories, adapter.getPlatformName());
                });

        sseServer.addTool("ecom_inventory_update",
                "更新商品库存数量。",
                schemaJson(Map.of("type", "object", "properties", Map.of(
                        "platform", Map.of("type", "string", "description", "平台标识: pdd / douyin / tmall / jd"),
                        "product_id", Map.of("type", "string", "description", "平台商品 ID"),
                        "sku_id", Map.of("type", "string", "description", "SKU ID（可选）"),
                        "quantity", Map.of("type", "integer", "description", "新库存数量")
                ), "required", List.of("platform", "product_id", "quantity"))),
                args -> {
                    int quantity = getInt(args, "quantity", 0);
                    if (quantity < 0) throw new IllegalArgumentException("库存数量不能为负数: " + quantity);
                    EcommerceAdapter adapter = getAdapter(args);
                    return adapter.updateInventory(getStr(args, "product_id"), getStr(args, "sku_id"), quantity);
                });

        sseServer.addTool("ecom_logistics",
                "查询订单物流信息。",
                schemaJson(Map.of("type", "object", "properties", Map.of(
                        "platform", Map.of("type", "string", "description", "平台标识: pdd / douyin / tmall / jd"),
                        "order_id", Map.of("type", "string", "description", "平台订单号"),
                        "tracking_no", Map.of("type", "string", "description", "物流单号（可选）")
                ), "required", List.of("platform", "order_id"))),
                args -> {
                    EcommerceAdapter adapter = getAdapter(args);
                    Logistics logistics = adapter.getLogistics(getStr(args, "order_id"), getStr(args, "tracking_no"));
                    return logistics != null ? logistics.toString() : "未找到物流信息";
                });

        sseServer.addTool("ecom_shop_info",
                "查询当前授权店铺的基本信息。",
                schemaJson(Map.of("type", "object", "properties", Map.of(
                        "platform", Map.of("type", "string", "description", "平台标识: pdd / douyin / tmall / jd")
                ), "required", List.of("platform"))),
                args -> {
                    EcommerceAdapter adapter = getAdapter(args);
                    ShopInfo shop = adapter.getShopInfo();
                    return shop != null ? shop.toString() : "获取店铺信息失败";
                });

        // 启动 SSE 服务器
        sseServer.start(port);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.err.println("[ecommerce-server] 正在关闭 SSE 服务...");
            sseServer.stop();
        }));

        sseServer.join();
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 1: 列出已配置平台
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification listPlatformsTool() {
        Tool tool = new Tool(
                "ecom_platforms",
                "列出所有支持的电商平台及其配置状态（是否已接入）。"
                        + " 返回各平台的接入状态和所需环境变量清单。",
                schemaJson(Map.of("type", "object", "properties", Map.of()))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> {
            StringBuilder sb = new StringBuilder("支持的电商平台:\n\n");
            Map<String, Boolean> statusMap = platformConfig.getAllStatus();
            String[][] platformInfo = {
                    {"pdd", "拼多多", "PDD_CLIENT_ID, PDD_CLIENT_SECRET, PDD_ACCESS_TOKEN"},
                    {"douyin", "抖音电商", "DOUYIN_APP_KEY, DOUYIN_APP_SECRET, DOUYIN_ACCESS_TOKEN"},
                    {"tmall", "天猫/淘宝", "TMALL_APP_KEY, TMALL_APP_SECRET, TMALL_ACCESS_TOKEN, TMALL_SESSION_KEY"},
                    {"jd", "京东", "JD_APP_KEY, JD_APP_SECRET, JD_ACCESS_TOKEN"}
            };
            for (String[] info : platformInfo) {
                boolean configured = statusMap.getOrDefault(info[0], false);
                sb.append(configured ? "[已配置] " : "[未配置] ")
                        .append(info[1]).append(" (").append(info[0]).append(")\n")
                        .append("  环境变量: ").append(info[2]).append("\n\n");
            }
            long configured = statusMap.values().stream().filter(v -> v).count();
            sb.append("已配置: ").append(configured).append("/").append(statusMap.size()).append(" 个平台");
            return textResult(sb.toString());
        });
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 2: 查询订单列表
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification orderListTool() {
        Tool tool = new Tool(
                "ecom_order_list",
                "查询电商平台订单列表。支持按状态、时间范围、关键词筛选。"
                        + " 返回订单号、状态、金额、商品明细、收货信息等。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台标识: pdd(拼多多) / douyin(抖音) / tmall(天猫) / jd(京东)"),
                                "status", Map.of("type", "string",
                                        "description", "订单状态(可选): PENDING_PAY(待付款) / PAID(已付款) / SHIPPED(已发货) / COMPLETED(已完成) / REFUNDING(退款中) / CLOSED(已关闭)"),
                                "start_time", Map.of("type", "string",
                                        "description", "开始时间(可选), 格式: yyyy-MM-dd HH:mm:ss"),
                                "end_time", Map.of("type", "string",
                                        "description", "结束时间(可选), 格式: yyyy-MM-dd HH:mm:ss"),
                                "keyword", Map.of("type", "string",
                                        "description", "搜索关键词(可选): 订单号或商品名"),
                                "page", Map.of("type", "integer",
                                        "description", "页码, 默认 1"),
                                "page_size", Map.of("type", "integer",
                                        "description", "每页数量, 默认 20")
                        ),
                        "required", List.of("platform")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> safe(() -> {
            EcommerceAdapter adapter = getAdapter(args);
            int page = getInt(args, "page", 1);
            int pageSize = getInt(args, "page_size", 20);
            List<Order> orders = adapter.queryOrders(
                    getStr(args, "status"), getStr(args, "start_time"),
                    getStr(args, "end_time"), getStr(args, "keyword"),
                    page, pageSize);
            return textResult(formatOrderList(orders, adapter.getPlatformName(), page));
        }));
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 3: 查询订单详情
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification orderDetailTool() {
        Tool tool = new Tool(
                "ecom_order_detail",
                "查询单个订单的完整详情，包括商品明细、收货地址、物流信息等。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台标识: pdd / douyin / tmall / jd"),
                                "order_id", Map.of("type", "string",
                                        "description", "平台订单号")
                        ),
                        "required", List.of("platform", "order_id")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> safe(() -> {
            EcommerceAdapter adapter = getAdapter(args);
            Order order = adapter.getOrderDetail(getStr(args, "order_id"));
            if (order == null) return textResult("未找到订单: " + getStr(args, "order_id"));
            return textResult(order.toString());
        }));
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 4: 订单数量统计
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification orderCountTool() {
        Tool tool = new Tool(
                "ecom_order_count",
                "获取平台订单数量统计，可按状态分类统计。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台标识: pdd / douyin / tmall / jd"),
                                "status", Map.of("type", "string",
                                        "description", "订单状态(可选): PENDING_PAY / PAID / SHIPPED / COMPLETED / REFUNDING / CLOSED")
                        ),
                        "required", List.of("platform")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> safe(() -> {
            EcommerceAdapter adapter = getAdapter(args);
            int count = adapter.getOrderCount(getStr(args, "status"));
            String statusDesc = getStr(args, "status");
            String label = statusDesc.isEmpty() ? "全部订单" : statusDesc;
            return textResult(adapter.getPlatformName() + " " + label + "数量: " + count);
        }));
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 5: 查询商品列表
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification productListTool() {
        Tool tool = new Tool(
                "ecom_product_list",
                "查询电商平台商品列表。支持按状态、关键词筛选。"
                        + " 返回商品名称、价格、库存、销量等信息。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台标识: pdd / douyin / tmall / jd"),
                                "status", Map.of("type", "string",
                                        "description", "商品状态(可选): LISTING(在售) / DELISTED(下架)"),
                                "keyword", Map.of("type", "string",
                                        "description", "搜索关键词(可选)"),
                                "page", Map.of("type", "integer",
                                        "description", "页码, 默认 1"),
                                "page_size", Map.of("type", "integer",
                                        "description", "每页数量, 默认 20")
                        ),
                        "required", List.of("platform")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> safe(() -> {
            EcommerceAdapter adapter = getAdapter(args);
            int page = getInt(args, "page", 1);
            int pageSize = getInt(args, "page_size", 20);
            List<Product> products = adapter.queryProducts(
                    getStr(args, "status"), getStr(args, "keyword"),
                    page, pageSize);
            return textResult(formatProductList(products, adapter.getPlatformName(), page));
        }));
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 6: 查询商品详情
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification productDetailTool() {
        Tool tool = new Tool(
                "ecom_product_detail",
                "查询单个商品的完整详情，包括 SKU、价格、库存、销量等。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台标识: pdd / douyin / tmall / jd"),
                                "product_id", Map.of("type", "string",
                                        "description", "平台商品 ID")
                        ),
                        "required", List.of("platform", "product_id")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> safe(() -> {
            EcommerceAdapter adapter = getAdapter(args);
            Product product = adapter.getProductDetail(getStr(args, "product_id"));
            if (product == null) return textResult("未找到商品: " + getStr(args, "product_id"));
            return textResult(product.toString());
        }));
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 7: 更新商品价格
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification priceUpdateTool() {
        Tool tool = new Tool(
                "ecom_price_update",
                "更新商品价格。注意：此操作会直接影响平台展示价格，请谨慎使用。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台标识: pdd / douyin / tmall / jd"),
                                "product_id", Map.of("type", "string",
                                        "description", "平台商品 ID"),
                                "price", Map.of("type", "number",
                                        "description", "新价格（单位：元），如 99.90")
                        ),
                        "required", List.of("platform", "product_id", "price")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> safe(() -> {
            EcommerceAdapter adapter = getAdapter(args);
            double priceVal = getDouble(args, "price", 0);
            if (priceVal <= 0) throw new IllegalArgumentException("价格必须大于 0，当前: " + priceVal);
            return textResult(adapter.updatePrice(getStr(args, "product_id"),
                    BigDecimal.valueOf(priceVal)));
        }));
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 8: 商品上架/下架
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification productStatusTool() {
        Tool tool = new Tool(
                "ecom_product_status",
                "商品上架或下架操作。上架后商品在平台可见，下架后不可购买。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台标识: pdd / douyin / tmall / jd"),
                                "product_id", Map.of("type", "string",
                                        "description", "平台商品 ID"),
                                "action", Map.of("type", "string",
                                        "description", "操作: listing(上架) / delisting(下架)")
                        ),
                        "required", List.of("platform", "product_id", "action")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> safe(() -> {
            EcommerceAdapter adapter = getAdapter(args);
            boolean listing = "listing".equalsIgnoreCase(getStr(args, "action"));
            return textResult(adapter.updateProductStatus(getStr(args, "product_id"), listing));
        }));
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 9: 查询库存
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification inventoryQueryTool() {
        Tool tool = new Tool(
                "ecom_inventory",
                "查询商品库存信息，包括各 SKU 的可用库存、锁定库存、总库存。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台标识: pdd / douyin / tmall / jd"),
                                "product_id", Map.of("type", "string",
                                        "description", "平台商品 ID（可选，为空查全部）")
                        ),
                        "required", List.of("platform")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> safe(() -> {
            EcommerceAdapter adapter = getAdapter(args);
            List<Inventory> inventories = adapter.queryInventory(getStr(args, "product_id"));
            return textResult(formatInventoryList(inventories, adapter.getPlatformName()));
        }));
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 10: 更新库存
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification inventoryUpdateTool() {
        Tool tool = new Tool(
                "ecom_inventory_update",
                "更新商品库存数量。支持指定 SKU 级别或商品级别。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台标识: pdd / douyin / tmall / jd"),
                                "product_id", Map.of("type", "string",
                                        "description", "平台商品 ID"),
                                "sku_id", Map.of("type", "string",
                                        "description", "SKU ID（可选，不填则更新商品总库存）"),
                                "quantity", Map.of("type", "integer",
                                        "description", "新库存数量")
                        ),
                        "required", List.of("platform", "product_id", "quantity")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> safe(() -> {
            int quantity = getInt(args, "quantity", 0);
            if (quantity < 0) throw new IllegalArgumentException("库存数量不能为负数: " + quantity);
            EcommerceAdapter adapter = getAdapter(args);
            return textResult(adapter.updateInventory(
                    getStr(args, "product_id"), getStr(args, "sku_id"),
                    quantity));
        }));
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 11: 查询物流
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification logisticsTool() {
        Tool tool = new Tool(
                "ecom_logistics",
                "查询订单物流信息，包括物流单号、物流公司、当前状态和物流轨迹。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台标识: pdd / douyin / tmall / jd"),
                                "order_id", Map.of("type", "string",
                                        "description", "平台订单号"),
                                "tracking_no", Map.of("type", "string",
                                        "description", "物流单号（可选，为空则从订单中获取）")
                        ),
                        "required", List.of("platform", "order_id")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> safe(() -> {
            EcommerceAdapter adapter = getAdapter(args);
            Logistics logistics = adapter.getLogistics(
                    getStr(args, "order_id"), getStr(args, "tracking_no"));
            if (logistics == null) return textResult("未找到物流信息");
            return textResult(logistics.toString());
        }));
    }

    // ──────────────────────────────────────────────────────────
    //  Tool 12: 查询店铺信息
    // ──────────────────────────────────────────────────────────

    private static McpServerFeatures.SyncToolSpecification shopInfoTool() {
        Tool tool = new Tool(
                "ecom_shop_info",
                "查询当前授权店铺的基本信息，包括店铺名称、类型、评分、商品数量等。",
                schemaJson(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "platform", Map.of("type", "string",
                                        "description", "平台标识: pdd / douyin / tmall / jd")
                        ),
                        "required", List.of("platform")
                ))
        );
        return new McpServerFeatures.SyncToolSpecification(tool, (exchange, args) -> safe(() -> {
            EcommerceAdapter adapter = getAdapter(args);
            ShopInfo shop = adapter.getShopInfo();
            if (shop == null) return textResult("获取店铺信息失败");
            return textResult(shop.toString());
        }));
    }

    // ── 辅助方法 ──────────────────────────────────────────────

    /**
     * 安全包装工具调用，捕获所有异常并返回友好错误消息。
     */
    @FunctionalInterface
    interface SafeCall {
        CallToolResult call() throws Exception;
    }

    private static CallToolResult safe(SafeCall action) {
        try {
            return action.call();
        } catch (IllegalArgumentException | IllegalStateException e) {
            return errorResult(e.getMessage());
        } catch (Exception e) {
            return errorResult("操作失败: " + e.getMessage());
        }
    }

    private static CallToolResult errorResult(String message) {
        return new CallToolResult(List.of(new TextContent("[ERROR] " + message)), true);
    }

    private static EcommerceAdapter getAdapter(Map<String, Object> args) {
        String platform = getStr(args, "platform");
        if (platform.isEmpty()) {
            throw new IllegalArgumentException("缺少必要参数: platform (pdd/douyin/tmall/jd)");
        }
        EcommerceAdapter adapter = adapters.get(platform.toLowerCase());
        if (adapter == null) {
            throw new IllegalArgumentException("不支持的平台: " + platform
                    + "。支持: " + String.join(", ", adapters.keySet()));
        }
        if (!adapter.isConfigured()) {
            throw new IllegalStateException(adapter.getPlatformName()
                    + " 尚未配置 API 凭证，请先设置对应的环境变量");
        }
        return adapter;
    }

    private static CallToolResult textResult(String text) {
        return new CallToolResult(List.of(new TextContent(text)), false);
    }

    private static String formatOrderList(List<Order> orders, String platform, int page) {
        if (orders == null || orders.isEmpty()) {
            return platform + " 第" + page + "页无订单数据";
        }
        StringBuilder sb = new StringBuilder(platform + " 订单列表 (第" + page + "页):\n\n");
        for (int i = 0; i < orders.size(); i++) {
            sb.append(i + 1).append(". ").append(orders.get(i).toString()).append("\n");
        }
        sb.append("共 ").append(orders.size()).append(" 条");
        return sb.toString();
    }

    private static String formatProductList(List<Product> products, String platform, int page) {
        if (products == null || products.isEmpty()) {
            return platform + " 第" + page + "页无商品数据";
        }
        StringBuilder sb = new StringBuilder(platform + " 商品列表 (第" + page + "页):\n\n");
        for (int i = 0; i < products.size(); i++) {
            sb.append(i + 1).append(". ").append(products.get(i).toString()).append("\n");
        }
        sb.append("共 ").append(products.size()).append(" 条");
        return sb.toString();
    }

    private static String formatInventoryList(List<Inventory> list, String platform) {
        if (list == null || list.isEmpty()) {
            return platform + " 无库存数据";
        }
        StringBuilder sb = new StringBuilder(platform + " 库存信息:\n\n");
        for (int i = 0; i < list.size(); i++) {
            sb.append(i + 1).append(". ").append(list.get(i).toString()).append("\n");
        }
        sb.append("共 ").append(list.size()).append(" 条");
        return sb.toString();
    }

    private static String schemaJson(Map<String, Object> schema) {
        try {
            return JSON.writeValueAsString(schema);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("JSON Schema 序列化失败", e);
        }
    }

    private static String getStr(Map<String, Object> args, String key) {
        Object value = args.get(key);
        return value != null ? value.toString() : "";
    }

    private static int getInt(Map<String, Object> args, String key, int defaultValue) {
        Object value = args.get(key);
        if (value == null) return defaultValue;
        if (value instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static double getDouble(Map<String, Object> args, String key, double defaultValue) {
        Object value = args.get(key);
        if (value == null) return defaultValue;
        if (value instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(value.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
