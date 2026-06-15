package com.claude.stack.zh.biz;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * 和风天气 API 客户端
 *
 * <p>封装对和风天气（QWeather）的 HTTP 调用，支持：
 * <ul>
 *   <li>城市搜索（GeoAPI）</li>
 *   <li>实时天气查询</li>
 *   <li>多日天气预报（3/7天）</li>
 * </ul>
 *
 * <p>API Key 可通过构造函数传入，或通过环境变量 {@code QWEATHER_API_KEY} 配置。
 */
public class WeatherClient {

    private static final Logger log = LoggerFactory.getLogger(WeatherClient.class);

    /** 城市搜索 API */
    private static final String GEO_API = "https://geoapi.qweather.com/v2";
    /** 天气数据 API（开发版，免费版使用此域名） */
    private static final String DEV_API = "https://devapi.qweather.com/v7";

    private final String apiKey;
    private final OkHttpClient httpClient;
    private final ObjectMapper mapper;

    public WeatherClient(String apiKey) {
        this.apiKey = apiKey;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build();
        this.mapper = new ObjectMapper();
    }

    /**
     * 从环境变量 QWEATHER_API_KEY 读取 API Key。
     */
    public WeatherClient() {
        this(System.getenv().getOrDefault("QWEATHER_API_KEY", ""));
    }

    // ──────────────────────────────────────────────────────────
    //  公开方法
    // ──────────────────────────────────────────────────────────

    /**
     * 搜索城市，获取城市 ID（后续天气查询使用）。
     *
     * @param location 城市名称，如「北京」「Shanghai」
     * @return 城市 ID，未找到返回 null
     */
    public String searchCityId(String location) {
        String url = String.format("%s/city/lookup?location=%s&key=%s&number=1",
                GEO_API, encode(location), apiKey);

        JsonNode root = doGetJson(url);
        if (root == null) return null;

        String code = root.path("code").asText();
        if (!"200".equals(code)) {
            log.warn("城市搜索失败, code={}, location={}", code, location);
            return null;
        }

        JsonNode firstCity = root.path("location").get(0);
        if (firstCity == null) return null;

        String id = firstCity.path("id").asText();
        String name = firstCity.path("name").asText();
        String adm2 = firstCity.path("adm2").asText();
        String adm1 = firstCity.path("adm1").asText();
        log.info("城市匹配: {} -> id={}, {}/{}/{}", location, id, adm1, adm2, name);
        return id;
    }

    /**
     * 查询实时天气。
     *
     * @param location 城市名称或城市 ID
     * @return 格式化后的天气文本
     */
    public String getNowWeather(String location) {
        String locationId = resolveLocation(location);
        if (locationId == null) {
            return "未找到城市: " + location;
        }

        String url = String.format("%s/weather/now?location=%s&key=%s&lang=zh",
                DEV_API, locationId, apiKey);

        JsonNode root = doGetJson(url);
        if (root == null) return "天气数据获取失败";

        String code = root.path("code").asText();
        if (!"200".equals(code)) {
            return "天气查询失败，错误码: " + code;
        }

        JsonNode now = root.path("now");
        String updateTime = root.path("updateTime").asText("");

        return String.format(
                """
                实时天气（更新时间: %s）
                ━━━━━━━━━━━━━━━━━━━━━━━━
                温度: %s°C（体感 %s°C）
                天气: %s
                风向: %s  风力: %s级
                湿度: %s%%
                降水: %smm
                能见度: %skm
                气压: %shPa
                云量: %s""",
                updateTime,
                now.path("temp").asText("N/A"),
                now.path("feelsLike").asText("N/A"),
                now.path("text").asText("N/A"),
                now.path("windDir").asText("N/A"),
                now.path("windScale").asText("N/A"),
                now.path("humidity").asText("N/A"),
                now.path("precip").asText("0"),
                now.path("vis").asText("N/A"),
                now.path("pressure").asText("N/A"),
                now.path("cloud").asText("N/A")
        );
    }

    /**
     * 查询多日天气预报。
     *
     * @param location 城市名称或城市 ID
     * @param days     预报天数，支持 3 或 7
     * @return 格式化后的天气预报文本
     */
    public String getWeatherForecast(String location, int days) {
        String locationId = resolveLocation(location);
        if (locationId == null) {
            return "未找到城市: " + location;
        }

        // 和风天气免费接口支持 3d 和 7d
        String dayPath = (days >= 7) ? "7d" : "3d";
        String url = String.format("%s/weather/%s?location=%s&key=%s&lang=zh",
                DEV_API, dayPath, locationId, apiKey);

        JsonNode root = doGetJson(url);
        if (root == null) return "天气预报获取失败";

        String code = root.path("code").asText();
        if (!"200".equals(code)) {
            return "天气预报查询失败，错误码: " + code;
        }

        JsonNode daily = root.path("daily");
        if (!daily.isArray() || daily.isEmpty()) {
            return "无预报数据";
        }

        int showDays = Math.min(days, daily.size());
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("天气预报（未来 %d 天）\n", showDays));
        sb.append("━".repeat(30));

        for (int i = 0; i < showDays; i++) {
            JsonNode day = daily.get(i);
            sb.append(String.format(
                    """
                    
                    
                    📅 %s
                    白天: %s  %s°C ~ %s°C  %s
                    夜间: %s  %s°C  %s
                    湿度: %s%%  降水概率: %smm
                    风: %s %s级""",
                    day.path("fxDate").asText("N/A"),
                    day.path("textDay").asText("N/A"),
                    day.path("tempMin").asText("N/A"),
                    day.path("tempMax").asText("N/A"),
                    day.path("iconDay").asText(""),
                    day.path("textNight").asText("N/A"),
                    day.path("tempMin").asText("N/A"),
                    day.path("iconNight").asText(""),
                    day.path("humidity").asText("N/A"),
                    day.path("precip").asText("0"),
                    day.path("windDirDay").asText("N/A"),
                    day.path("windScaleDay").asText("N/A")
            ));
        }

        return sb.toString();
    }

    // ──────────────────────────────────────────────────────────
    //  内部方法
    // ──────────────────────────────────────────────────────────

    /**
     * 解析位置：如果输入是纯数字（城市 ID），直接使用；否则先搜索城市获取 ID。
     */
    private String resolveLocation(String location) {
        if (location == null || location.isBlank()) return null;

        // 如果看起来像坐标 (经度,纬度) 或纯数字 ID，直接使用
        if (location.matches("[\\d,.-]+")) {
            return location;
        }

        // 否则先搜索城市 ID
        return searchCityId(location);
    }

    private JsonNode doGetJson(String url) {
        Request request = new Request.Builder().url(url).get().build();

        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            String content = body != null ? body.string() : "";

            if (!response.isSuccessful()) {
                log.error("HTTP 请求失败: {} -> {}", url, response.code());
                return null;
            }

            return mapper.readTree(content);
        } catch (IOException e) {
            log.error("请求异常: {}", url, e);
            return null;
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
