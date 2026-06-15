package com.claude.stack.zh.ecommerce.config;

import java.util.HashMap;
import java.util.Map;

/**
 * 平台配置管理 — 从环境变量读取各平台的 API 凭证。
 *
 * <p>环境变量命名规则：{PLATFORM}_{KEY}
 * <ul>
 *   <li>PDD_CLIENT_ID / PDD_CLIENT_SECRET / PDD_ACCESS_TOKEN</li>
 *   <li>DOUYIN_APP_KEY / DOUYIN_APP_SECRET / DOUYIN_ACCESS_TOKEN / DOUYIN_SHOP_ID</li>
 *   <li>TMALL_APP_KEY / TMALL_APP_SECRET / TMALL_ACCESS_TOKEN / TMALL_SESSION_KEY</li>
 *   <li>JD_APP_KEY / JD_APP_SECRET / JD_ACCESS_TOKEN / JD_SHOP_ID</li>
 * </ul>
 */
public class PlatformConfig {

    private final Map<String, Map<String, String>> configs = new HashMap<>();

    public PlatformConfig() {
        loadPlatform("pdd",
                "CLIENT_ID", "CLIENT_SECRET", "ACCESS_TOKEN", "MALL_ID");
        loadPlatform("douyin",
                "APP_KEY", "APP_SECRET", "ACCESS_TOKEN", "SHOP_ID");
        loadPlatform("tmall",
                "APP_KEY", "APP_SECRET", "ACCESS_TOKEN", "SESSION_KEY");
        loadPlatform("jd",
                "APP_KEY", "APP_SECRET", "ACCESS_TOKEN", "SHOP_ID", "UNION_ID");
    }

    private void loadPlatform(String platform, String... keys) {
        Map<String, String> config = new HashMap<>();
        String prefix = platform.toUpperCase() + "_";
        for (String key : keys) {
            String envKey = prefix + key;
            String value = System.getenv(envKey);
            config.put(key, value != null ? value : "");
        }
        configs.put(platform, config);
    }

    /**
     * 获取指定平台的配置值。
     */
    public String get(String platform, String key) {
        Map<String, String> config = configs.get(platform);
        return config != null ? config.getOrDefault(key, "") : "";
    }

    /**
     * 判断指定平台是否已配置（至少有 APP_KEY 和 ACCESS_TOKEN）。
     */
    public boolean isConfigured(String platform) {
        Map<String, String> config = configs.get(platform);
        if (config == null) return false;

        // 检查关键凭证是否非空
        String keyOrId = config.getOrDefault("APP_KEY", config.getOrDefault("CLIENT_ID", ""));
        String token = config.getOrDefault("ACCESS_TOKEN", "");
        return !keyOrId.isEmpty() && !token.isEmpty();
    }

    /**
     * 获取所有平台配置状态。
     */
    public Map<String, Boolean> getAllStatus() {
        Map<String, Boolean> status = new HashMap<>();
        for (String platform : configs.keySet()) {
            status.put(platform, isConfigured(platform));
        }
        return status;
    }

    /**
     * 获取指定平台的全部配置（副本）。
     */
    public Map<String, String> getConfig(String platform) {
        Map<String, String> config = configs.get(platform);
        return config != null ? new HashMap<>(config) : new HashMap<>();
    }
}
