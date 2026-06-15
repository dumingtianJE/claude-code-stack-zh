package com.claude.stack.zh.ecommerce.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 电商通用 API 客户端。
 *
 * <p>封装各平台 HTTP 调用的公共逻辑：签名、请求、响应解析、重试。
 * <p>内部使用共享 {@link OkHttpClient} 实例，复用连接池与线程池。
 */
public class EcommerceApiClient {

    private static final Logger log = LoggerFactory.getLogger(EcommerceApiClient.class);
    private static final MediaType FORM_TYPE = MediaType.parse("application/x-www-form-urlencoded; charset=utf-8");
    private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");

    /** 全局共享 OkHttpClient（连接池 + 线程池复用，各适配器共用） */
    private static volatile OkHttpClient sharedHttpClient;

    /** 最大重试次数（含首次请求，共 3 次） */
    private static final int MAX_RETRIES = 3;

    /** 重试基础等待时间（毫秒） */
    private static final long RETRY_BASE_DELAY_MS = 500;

    private final OkHttpClient httpClient;
    private final ObjectMapper mapper;

    public EcommerceApiClient() {
        this.httpClient = getSharedHttpClient();
        this.mapper = new ObjectMapper();
    }

    /**
     * 获取全局共享的 OkHttpClient 实例（双重检查锁定懒加载）。
     */
    private static OkHttpClient getSharedHttpClient() {
        if (sharedHttpClient == null) {
            synchronized (EcommerceApiClient.class) {
                if (sharedHttpClient == null) {
                    sharedHttpClient = new OkHttpClient.Builder()
                            .connectTimeout(15, TimeUnit.SECONDS)
                            .readTimeout(30, TimeUnit.SECONDS)
                            .writeTimeout(30, TimeUnit.SECONDS)
                            .connectionPool(new ConnectionPool(20, 5, TimeUnit.MINUTES))
                            .retryOnConnectionFailure(true)
                            .build();
                }
            }
        }
        return sharedHttpClient;
    }

    // ── GET 请求 ──────────────────────────────────────────────

    /**
     * 发送 GET 请求并返回 JSON。
     */
    public JsonNode get(String url, Map<String, String> headers) throws IOException {
        Request.Builder builder = new Request.Builder().url(url).get();
        if (headers != null) headers.forEach(builder::addHeader);
        return execute(builder.build());
    }

    // ── POST 请求 ─────────────────────────────────────────────

    /**
     * 发送 POST 请求（JSON Body）。
     */
    public JsonNode postJson(String url, String jsonBody, Map<String, String> headers) throws IOException {
        RequestBody body = RequestBody.create(jsonBody, JSON_TYPE);
        Request.Builder builder = new Request.Builder().url(url).post(body);
        if (headers != null) headers.forEach(builder::addHeader);
        return execute(builder.build());
    }

    /**
     * 发送 POST 请求（Form Body）。
     */
    public JsonNode postForm(String url, Map<String, String> params, Map<String, String> headers) throws IOException {
        FormBody.Builder formBuilder = new FormBody.Builder();
        if (params != null) params.forEach(formBuilder::add);
        Request.Builder builder = new Request.Builder().url(url).post(formBuilder.build());
        if (headers != null) headers.forEach(builder::addHeader);
        return execute(builder.build());
    }

    /**
     * 发送 POST 请求（自定义 RequestBody，用于签名场景）。
     */
    public JsonNode post(String url, RequestBody body, Map<String, String> headers) throws IOException {
        Request.Builder builder = new Request.Builder().url(url).post(body);
        if (headers != null) headers.forEach(builder::addHeader);
        return execute(builder.build());
    }

    // ── PUT 请求 ──────────────────────────────────────────────

    /**
     * 发送 PUT 请求（JSON Body）。
     */
    public JsonNode putJson(String url, String jsonBody, Map<String, String> headers) throws IOException {
        RequestBody body = RequestBody.create(jsonBody, JSON_TYPE);
        Request.Builder builder = new Request.Builder().url(url).put(body);
        if (headers != null) headers.forEach(builder::addHeader);
        return execute(builder.build());
    }

    // ── 内部方法 ──────────────────────────────────────────────

    /**
     * 执行 HTTP 请求，失败时按指数退避重试（最多 {@link #MAX_RETRIES} 次）。
     * <p>仅对 IO 异常和 5xx 服务端错误重试，4xx 客户端错误直接抛出。
     */
    private JsonNode execute(Request request) throws IOException {
        log.debug("API 请求: {} {}", request.method(), request.url());
        IOException lastException = null;

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try (Response response = httpClient.newCall(request).execute()) {
                ResponseBody responseBody = response.body();
                String content = responseBody != null ? responseBody.string() : "";

                if (response.isSuccessful()) {
                    return mapper.readTree(content);
                }

                // 4xx 客户端错误不重试
                if (response.code() >= 400 && response.code() < 500) {
                    log.error("API 请求客户端错误: HTTP {} - {}", response.code(), content);
                    throw new IOException("HTTP " + response.code() + ": " + content);
                }

                // 5xx 服务端错误可重试
                log.warn("API 请求服务端错误(第{}次): HTTP {} - {}", attempt, response.code(), content);
                lastException = new IOException("HTTP " + response.code() + ": " + content);
            } catch (IOException e) {
                log.warn("API 请求IO异常(第{}次): {} - {}", attempt, request.url(), e.getMessage());
                lastException = e;
            }

            // 非最后一次则等待重试
            if (attempt < MAX_RETRIES) {
                long delay = RETRY_BASE_DELAY_MS * (1L << (attempt - 1)); // 指数退避: 500ms, 1000ms
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new IOException("重试等待被中断", ie);
                }
            }
        }

        throw new IOException("API 请求失败（已重试 " + MAX_RETRIES + " 次）: "
                + (lastException != null ? lastException.getMessage() : "未知错误"), lastException);
    }

    /**
     * 构建查询参数字符串（自动 URL 编码）。
     */
    public static String buildQueryString(Map<String, String> params) {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (entry.getValue() == null) continue;
            if (!first) sb.append("&");
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
              .append("=")
              .append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
            first = false;
        }
        return sb.toString();
    }

    public ObjectMapper getMapper() {
        return mapper;
    }
}
