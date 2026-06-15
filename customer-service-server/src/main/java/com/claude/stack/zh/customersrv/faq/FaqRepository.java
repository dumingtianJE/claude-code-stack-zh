package com.claude.stack.zh.customersrv.faq;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * FAQ 知识库 — 内置电商常见问答 + 自定义知识。
 *
 * <p>基于关键词匹配的 FAQ 检索引擎，支持：
 * <ul>
 *   <li>内置电商通用 FAQ（物流/退货/付款/发票等）</li>
 *   <li>动态添加自定义 FAQ 条目</li>
 *   <li>关键词 + 模糊匹配</li>
 *   <li>按分类筛选</li>
 * </ul>
 */
public class FaqRepository {

    /** FAQ 条目: id → FaqEntry */
    private final Map<String, FaqEntry> entries = new ConcurrentHashMap<>();
    private int nextId = 1;

    public FaqRepository() {
        loadBuiltInFaq();
    }

    // ── 公共 API ──────────────────────────────────────────────

    /**
     * 根据问题关键词搜索 FAQ。
     */
    public List<FaqEntry> search(String keyword, String category, int maxResults) {
        List<FaqEntry> results = new ArrayList<>();
        String lowerKeyword = keyword.toLowerCase();

        for (FaqEntry entry : entries.values()) {
            // 分类过滤
            if (category != null && !category.isEmpty()
                    && !category.equalsIgnoreCase(entry.category)) continue;

            // 关键词匹配（问题或关键词命中）
            if (matchQuestion(entry, lowerKeyword)) {
                results.add(entry);
            }
        }

        // 按匹配度排序（精确匹配优先）
        results.sort((a, b) -> {
            boolean aExact = a.question.toLowerCase().contains(lowerKeyword);
            boolean bExact = b.question.toLowerCase().contains(lowerKeyword);
            return Boolean.compare(bExact, aExact);
        });

        return results.subList(0, Math.min(maxResults, results.size()));
    }

    /**
     * 添加自定义 FAQ 条目。
     */
    public String addEntry(String question, String answer, String category, List<String> keywords) {
        String id = "faq_" + (nextId++);
        FaqEntry entry = new FaqEntry(id, question, answer, category, keywords != null ? keywords : List.of());
        entries.put(id, entry);
        return id;
    }

    /**
     * 删除 FAQ 条目。
     */
    public boolean removeEntry(String id) {
        return entries.remove(id) != null;
    }

    /**
     * 获取所有 FAQ 条目。
     */
    public List<FaqEntry> listAll(String category) {
        if (category == null || category.isEmpty()) return new ArrayList<>(entries.values());
        return entries.values().stream()
                .filter(e -> category.equalsIgnoreCase(e.category))
                .toList();
    }

    /**
     * 获取 FAQ 统计信息。
     */
    public Map<String, Integer> getStats() {
        Map<String, Integer> stats = new LinkedHashMap<>();
        stats.put("总条目数", entries.size());
        Map<String, Long> byCat = new LinkedHashMap<>();
        for (FaqEntry e : entries.values()) {
            byCat.merge(e.category, 1L, Long::sum);
        }
        byCat.forEach((k, v) -> stats.put(k, v.intValue()));
        return stats;
    }

    // ── 内置 FAQ ──────────────────────────────────────────────

    private void loadBuiltInFaq() {
        // 物流相关
        add("我的快递到哪了？怎么查询物流？",
                "您可以在订单详情页点击【查看物流】按钮，查看实时物流轨迹。"
                        + "如果物流信息超过48小时未更新，请联系快递公司客服或店铺客服协助处理。",
                "物流", List.of("快递", "物流", "到哪了", "查询", "发货"));

        add("多久能发货？什么时候发货？",
                "一般情况下，订单付款后24小时内发货（节假日顺延）。"
                        + "预售商品按商品页面标注的发货时间发出。您可以在订单详情页查看预计发货时间。",
                "物流", List.of("发货", "多久", "什么时候", "几天"));

        add("可以修改收货地址吗？",
                "如果订单尚未发货，您可以在订单详情页修改收货地址。"
                        + "如果已经发货，请联系快递公司协商转寄，可能产生额外运费。",
                "物流", List.of("地址", "修改", "收货", "转寄"));

        // 退货退款
        add("怎么申请退货退款？",
                "请在订单详情页点击【申请售后】按钮，选择【退货退款】类型，"
                        + "填写退货原因并提交。卖家审核通过后，按系统提供的退货地址寄回商品。"
                        + "卖家收到退货后，退款将在1-5个工作日内原路退回。",
                "售后", List.of("退货", "退款", "申请", "售后"));

        add("退货运费谁出？",
                "如果是商品质量问题或发错货，退货运费由卖家承担。"
                        + "如果是买家个人原因（不想要了、拍错了），退货运费由买家承担。"
                        + "部分商品支持运费险，可抵扣退货运费，具体以商品页面标注为准。",
                "售后", List.of("运费", "谁出", "退货", "承担"));

        add("退款什么时候到账？",
                "退款到账时间取决于支付方式：\n"
                        + "- 支付宝/微信：1-3个工作日\n"
                        + "- 银行卡：3-7个工作日\n"
                        + "- 信用卡：5-15个工作日\n"
                        + "退款进度可在订单详情页查看。",
                "售后", List.of("退款", "到账", "多久", "时间"));

        // 商品相关
        add("商品可以开发票吗？",
                "大部分商品支持开具电子发票。您可以在订单完成后，"
                        + "在订单详情页点击【申请开票】按钮。发票通常在1-3个工作日内发送到您的邮箱。"
                        + "如需增值税专用发票，请联系客服提供开票信息。",
                "商品", List.of("发票", "开票", "增值税", "电子发票"));

        add("怎么修改订单？可以加商品吗？",
                "订单付款后不支持直接修改商品或追加商品。建议您：\n"
                        + "1. 取消当前订单，重新下单\n"
                        + "2. 单独下单需要追加的商品\n"
                        + "未付款的订单可以直接取消后重新下单。",
                "商品", List.of("修改", "订单", "加商品", "取消"));

        // 支付相关
        add("支持哪些付款方式？",
                "支持的付款方式因平台而异：\n"
                        + "- 拼多多：微信支付、支付宝、银行卡\n"
                        + "- 抖音：抖音支付、微信、支付宝、银行卡\n"
                        + "- 天猫：支付宝、花呗、银行卡\n"
                        + "- 京东：京东支付、微信、支付宝、银行卡",
                "支付", List.of("付款", "支付", "微信", "支付宝", "花呗"));

        add("分期付款怎么操作？",
                "支持分期的商品，在下单时选择【分期付款】选项。"
                        + "可选3期/6期/12期，部分商品支持免息分期。"
                        + "具体期数和费率以支付页面显示为准。",
                "支付", List.of("分期", "免息", "花呗", "白条"));

        // 账号相关
        add("怎么联系人工客服？",
                "您可以通过以下方式联系人工客服：\n"
                        + "1. 在店铺页面点击【联系客服】按钮\n"
                        + "2. 在订单详情页点击【咨询客服】\n"
                        + "3. 拨打平台官方客服电话\n"
                        + "人工客服工作时间一般为 9:00-22:00。",
                "客服", List.of("人工", "客服", "联系", "电话"));
    }

    // ── 内部方法 ──────────────────────────────────────────────

    private String add(String question, String answer, String category, List<String> keywords) {
        String id = "builtin_" + (nextId++);
        entries.put(id, new FaqEntry(id, question, answer, category, keywords));
        return id;
    }

    private boolean matchQuestion(FaqEntry entry, String lowerKeyword) {
        // 1. 问题文本直接包含关键词
        if (entry.question.toLowerCase().contains(lowerKeyword)) return true;
        // 2. 关键词列表命中
        for (String kw : entry.keywords) {
            if (kw.toLowerCase().contains(lowerKeyword) || lowerKeyword.contains(kw.toLowerCase())) {
                return true;
            }
        }
        // 3. 答案文本包含（弱匹配）
        return entry.answer.toLowerCase().contains(lowerKeyword);
    }

    // ── 内部类 ────────────────────────────────────────────────

    public static class FaqEntry {
        public final String id;
        public final String question;
        public final String answer;
        public final String category;
        public final List<String> keywords;

        public FaqEntry(String id, String question, String answer,
                         String category, List<String> keywords) {
            this.id = id;
            this.question = question;
            this.answer = answer;
            this.category = category;
            this.keywords = keywords;
        }

        @Override
        public String toString() {
            return "Q: " + question + "\nA: " + answer + "\n分类: " + category;
        }
    }
}
