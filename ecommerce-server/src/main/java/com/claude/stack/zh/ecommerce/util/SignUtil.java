package com.claude.stack.zh.ecommerce.util;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;

/**
 * 电商平台签名工具集。
 *
 * <p>各平台签名算法不同，此工具类封装常用签名模式。
 */
public class SignUtil {

    /**
     * 参数按 key 排序拼接后做 MD5（拼多多风格）。
     *
     * <p>格式: secret + key1value1key2value2... + secret → MD5 大写
     */
    public static String signMd5(TreeMap<String, String> params, String clientSecret) {
        StringBuilder sb = new StringBuilder(clientSecret);
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                sb.append(entry.getKey()).append(entry.getValue());
            }
        }
        sb.append(clientSecret);
        return md5(sb.toString()).toUpperCase();
    }

    /**
     * 参数按 key 排序拼接后做 HMAC-SHA256（抖音/天猫风格）。
     *
     * <p>格式: key1value1key2value2... → HMAC-SHA256(secret)
     */
    public static String signHmacSha256(TreeMap<String, String> params, String secret) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                sb.append(entry.getKey()).append(entry.getValue());
            }
        }
        return hmacSha256(sb.toString(), secret);
    }

    /**
     * 参数按 key 排序拼接后做 MD5（京东风格）。
     *
     * <p>格式: secret + key1value1key2value2... + secret → MD5 大写
     * （与拼多多类似，但参数排序规则可能不同）
     */
    public static String signJd(TreeMap<String, String> params, String appSecret) {
        return signMd5(params, appSecret);
    }

    // ── 底层加密方法 ──────────────────────────────────────────

    public static String md5(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(digest);
        } catch (Exception e) {
            throw new RuntimeException("MD5 签名失败", e);
        }
    }

    public static String hmacSha256(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            byte[] digest = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(digest);
        } catch (Exception e) {
            throw new RuntimeException("HMAC-SHA256 签名失败", e);
        }
    }

    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(digest);
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 签名失败", e);
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
