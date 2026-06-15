package com.claude.stack.zh.biz;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * 第三方业务 API 客户端
 *
 * <p>封装对外部业务系统的 HTTP 调用。后续根据实际对接的系统
 * 填充具体方法实现。
 *
 * <p>使用方式：
 * <pre>
 *   BizClient client = new BizClient("https://api.example.com", "your-api-token");
 *   String result = client.queryXxx(param);
 * </pre>
 */
public class BizClient {

    private static final Logger log = LoggerFactory.getLogger(BizClient.class);
    private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");

    private final String baseUrl;
    private final String apiToken;
    private final OkHttpClient httpClient;
    private final ObjectMapper mapper;

    /**
     * @param baseUrl  第三方系统 API 基础地址，如 "https://api.example.com/v1"
     * @param apiToken 认证令牌（Bearer Token），为空则不携带认证头
     */
    public BizClient(String baseUrl, String apiToken) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiToken = apiToken;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
        this.mapper = new ObjectMapper();
    }

    /**
     * 使用默认配置（从环境变量读取）。
     * 环境变量：BIZ_API_BASE_URL, BIZ_API_TOKEN
     */
    public BizClient() {
        this(
                System.getenv().getOrDefault("BIZ_API_BASE_URL", "http://localhost:8080"),
                System.getenv().getOrDefault("BIZ_API_TOKEN", "")
        );
    }

    // ──────────────────────────────────────────────────────────
    //  TODO: 在此添加具体的业务方法
    // ──────────────────────────────────────────────────────────

    /**
     * 示例方法：查询业务数据（待实现）
     *
     * @param id 业务数据 ID
     * @return 格式化后的查询结果文本
     */
    public String queryById(String id) {
        // TODO: 替换为实际 API 路径和参数
        String url = baseUrl + "/api/data/" + id;
        return doGet(url);
    }

    /**
     * 示例方法：创建业务数据（待实现）
     *
     * @param name    名称
     * @param content 内容
     * @return 操作结果文本
     */
    public String create(String name, String content) {
        // TODO: 替换为实际 API 路径和请求体
        String url = baseUrl + "/api/data";
        String body = String.format("{\"name\":\"%s\",\"content\":\"%s\"}", name, content);
        return doPost(url, body);
    }

    // ──────────────────────────────────────────────────────────
    //  HTTP 基础方法
    // ──────────────────────────────────────────────────────────

    /**
     * 发送 GET 请求。
     */
    protected String doGet(String url) {
        Request.Builder builder = new Request.Builder().url(url).get();
        addAuthHeader(builder);

        try (Response response = httpClient.newCall(builder.build()).execute()) {
            return formatResponse(response);
        } catch (IOException e) {
            log.error("GET 请求失败: {}", url, e);
            return "请求失败: " + e.getMessage();
        }
    }

    /**
     * 发送 POST 请求（JSON Body）。
     */
    protected String doPost(String url, String jsonBody) {
        RequestBody body = RequestBody.create(jsonBody, JSON_TYPE);
        Request.Builder builder = new Request.Builder().url(url).post(body);
        addAuthHeader(builder);

        try (Response response = httpClient.newCall(builder.build()).execute()) {
            return formatResponse(response);
        } catch (IOException e) {
            log.error("POST 请求失败: {}", url, e);
            return "请求失败: " + e.getMessage();
        }
    }

    /**
     * 发送 PUT 请求（JSON Body）。
     */
    protected String doPut(String url, String jsonBody) {
        RequestBody body = RequestBody.create(jsonBody, JSON_TYPE);
        Request.Builder builder = new Request.Builder().url(url).put(body);
        addAuthHeader(builder);

        try (Response response = httpClient.newCall(builder.build()).execute()) {
            return formatResponse(response);
        } catch (IOException e) {
            log.error("PUT 请求失败: {}", url, e);
            return "请求失败: " + e.getMessage();
        }
    }

    /**
     * 发送 DELETE 请求。
     */
    protected String doDelete(String url) {
        Request.Builder builder = new Request.Builder().url(url).delete();
        addAuthHeader(builder);

        try (Response response = httpClient.newCall(builder.build()).execute()) {
            return formatResponse(response);
        } catch (IOException e) {
            log.error("DELETE 请求失败: {}", url, e);
            return "请求失败: " + e.getMessage();
        }
    }

    // ──────────────────────────────────────────────────────────
    //  内部工具方法
    // ──────────────────────────────────────────────────────────

    private void addAuthHeader(Request.Builder builder) {
        if (apiToken != null && !apiToken.isEmpty()) {
            builder.addHeader("Authorization", "Bearer " + apiToken);
        }
    }

    private String formatResponse(Response response) throws IOException {
        ResponseBody body = response.body();
        String content = body != null ? body.string() : "";

        if (response.isSuccessful()) {
            // 尝试美化 JSON 输出
            try {
                JsonNode node = mapper.readTree(content);
                return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(node);
            } catch (Exception e) {
                return content;
            }
        } else {
            return String.format("HTTP %d: %s", response.code(), content);
        }
    }
}
