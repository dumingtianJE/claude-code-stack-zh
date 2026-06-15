package com.claude.stack.zh.context;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 向量存储与检索 —— 基于 TF-IDF + 余弦相似度
 *
 * <p>替代 Python 版的 ChromaDB 实现，零外部依赖。
 * 数据持久化到 JSON 文件（./code_index_data/）。
 *
 * <p>实现原理：
 * <ol>
 *   <li>分词：将代码块按空白符 + 标点符号拆分为 token</li>
 *   <li>构建词汇表：收集所有不重复的 token</li>
 *   <li>计算 TF-IDF 向量：TF = 词频，IDF = 逆文档频率</li>
 *   <li>检索：计算查询向量与所有文档向量的余弦相似度，返回 top-k</li>
 * </ol>
 */
public class VectorStore {

    private static final String DATA_DIR = "./code_index_data";
    private static final String CHUNKS_FILE = "chunks.json";
    private static final String VOCAB_FILE = "vocab.json";

    private final ObjectMapper mapper;

    /** 所有代码块 */
    private List<CodeChunk> chunks = new ArrayList<>();

    /** 词汇表：token → 索引 */
    private Map<String, Integer> vocabulary = new LinkedHashMap<>();

    /** 每个代码块的 TF-IDF 向量（稀疏表示：token索引 → tfidf值） */
    private List<Map<Integer, Double>> vectors = new ArrayList<>();

    public VectorStore() {
        this.mapper = new ObjectMapper();
        this.mapper.enable(SerializationFeature.INDENT_OUTPUT);
        loadFromDisk();
    }

    // ──────────────────────────────────────────────────────────
    //  索引（入库）
    // ──────────────────────────────────────────────────────────

    /**
     * 将代码块列表加入索引。
     *
     * @param newChunks 切块后的代码块列表
     */
    public void addChunks(List<CodeChunk> newChunks) {
        // 移除已有的同 id 块（支持重新索引）
        Set<String> newIds = newChunks.stream().map(CodeChunk::getId).collect(Collectors.toSet());
        chunks.removeIf(c -> newIds.contains(c.getId()));

        chunks.addAll(newChunks);
        rebuildIndex();
        saveToDisk();
    }

    /**
     * 重建整个 TF-IDF 索引。
     */
    private void rebuildIndex() {
        // 1. 构建词汇表
        vocabulary.clear();
        List<List<String>> allTokens = new ArrayList<>();

        for (CodeChunk chunk : chunks) {
            List<String> tokens = tokenize(chunk.getContent());
            allTokens.add(tokens);
            for (String token : tokens) {
                vocabulary.putIfAbsent(token, vocabulary.size());
            }
        }

        // 2. 计算 TF-IDF 向量
        vectors.clear();
        int docCount = chunks.size();

        for (int i = 0; i < docCount; i++) {
            List<String> tokens = allTokens.get(i);
            Map<Integer, Double> tfMap = computeTf(tokens);

            // 乘以 IDF
            Map<Integer, Double> tfidf = new HashMap<>();
            for (Map.Entry<Integer, Double> entry : tfMap.entrySet()) {
                int tokenIdx = entry.getKey();
                String token = getTokenByIndex(tokenIdx);
                double idf = computeIdf(token, allTokens, docCount);
                tfidf.put(tokenIdx, entry.getValue() * idf);
            }

            // L2 归一化
            double norm = Math.sqrt(tfidf.values().stream().mapToDouble(v -> v * v).sum());
            if (norm > 0) {
                tfidf.replaceAll((k, v) -> v / norm);
            }

            vectors.add(tfidf);
        }
    }

    // ──────────────────────────────────────────────────────────
    //  检索
    // ──────────────────────────────────────────────────────────

    /**
     * 根据自然语言查询，检索最相关的代码块。
     *
     * @param query 自然语言查询
     * @param topK  返回结果数量
     * @return 按相关性排序的代码块列表
     */
    public List<CodeChunk> search(String query, int topK) {
        if (chunks.isEmpty() || vocabulary.isEmpty()) {
            return Collections.emptyList();
        }

        // 1. 将查询转为 TF-IDF 向量
        List<String> queryTokens = tokenize(query);
        Map<Integer, Double> queryTf = computeTf(queryTokens);

        // 计算查询的 IDF（使用已有词汇表的文档频率）
        Map<Integer, Double> queryVector = new HashMap<>();
        int docCount = chunks.size();
        for (Map.Entry<Integer, Double> entry : queryTf.entrySet()) {
            int tokenIdx = entry.getKey();
            String token = getTokenByIndex(tokenIdx);
            if (token != null) {
                double idf = computeIdf(token, getAllTokenLists(), docCount);
                queryVector.put(tokenIdx, entry.getValue() * idf);
            }
        }

        // L2 归一化
        double norm = Math.sqrt(queryVector.values().stream().mapToDouble(v -> v * v).sum());
        if (norm > 0) {
            queryVector.replaceAll((k, v) -> v / norm);
        }

        // 2. 计算余弦相似度（向量已归一化，点积即余弦相似度）
        List<double[]> scored = new ArrayList<>();
        for (int i = 0; i < vectors.size(); i++) {
            double similarity = dotProduct(queryVector, vectors.get(i));
            scored.add(new double[]{i, similarity});
        }

        // 3. 按相似度降序排序，取 topK
        scored.sort((a, b) -> Double.compare(b[1], a[1]));

        List<CodeChunk> results = new ArrayList<>();
        for (int i = 0; i < Math.min(topK, scored.size()); i++) {
            int idx = (int) scored.get(i)[0];
            if (scored.get(i)[1] > 0) {
                results.add(chunks.get(idx));
            }
        }

        return results;
    }

    /**
     * 当前索引的代码块总数。
     */
    public int size() {
        return chunks.size();
    }

    // ──────────────────────────────────────────────────────────
    //  TF-IDF 计算
    // ──────────────────────────────────────────────────────────

    /**
     * 分词：按空白符和常见标点符号拆分，转为小写。
     */
    private List<String> tokenize(String text) {
        String[] parts = text.toLowerCase().split("[\\s,.:;!?(){}\\[\\]<>\"'`/\\\\|@#$%^&*+=~\\-]+");
        List<String> tokens = new ArrayList<>();
        for (String part : parts) {
            if (!part.isEmpty() && part.length() >= 2) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    /**
     * 计算词频 (TF)：每个 token 在文档中出现的次数 / 文档总 token 数。
     * 返回稀疏向量（token索引 → tf值）。
     */
    private Map<Integer, Double> computeTf(List<String> tokens) {
        Map<String, Integer> counts = new HashMap<>();
        for (String token : tokens) {
            counts.merge(token, 1, Integer::sum);
        }
        Map<Integer, Double> tf = new HashMap<>();
        double total = tokens.size();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            Integer idx = vocabulary.get(entry.getKey());
            if (idx != null) {
                tf.put(idx, entry.getValue() / total);
            }
        }
        return tf;
    }

    /**
     * 计算逆文档频率 (IDF)：log(总文档数 / 包含该 token 的文档数 + 1)。
     */
    private double computeIdf(String token, List<List<String>> allTokens, int docCount) {
        long docFreq = allTokens.stream()
                .filter(tokens -> tokens.contains(token))
                .count();
        return Math.log((double) (docCount + 1) / (docFreq + 1)) + 1;
    }

    private String getTokenByIndex(int index) {
        for (Map.Entry<String, Integer> entry : vocabulary.entrySet()) {
            if (entry.getValue() == index) {
                return entry.getKey();
            }
        }
        return null;
    }

    private List<List<String>> getAllTokenLists() {
        return chunks.stream()
                .map(c -> tokenize(c.getContent()))
                .collect(Collectors.toList());
    }

    /**
     * 两个稀疏向量的点积。
     */
    private double dotProduct(Map<Integer, Double> a, Map<Integer, Double> b) {
        double sum = 0;
        // 遍历较小的 map
        Map<Integer, Double> smaller = a.size() <= b.size() ? a : b;
        Map<Integer, Double> larger = a.size() <= b.size() ? b : a;
        for (Map.Entry<Integer, Double> entry : smaller.entrySet()) {
            Double val = larger.get(entry.getKey());
            if (val != null) {
                sum += entry.getValue() * val;
            }
        }
        return sum;
    }

    // ──────────────────────────────────────────────────────────
    //  持久化（JSON 文件）
    // ──────────────────────────────────────────────────────────

    private void saveToDisk() {
        try {
            Path dir = Paths.get(DATA_DIR);
            Files.createDirectories(dir);
            mapper.writeValue(dir.resolve(CHUNKS_FILE).toFile(), chunks);
            mapper.writeValue(dir.resolve(VOCAB_FILE).toFile(), vocabulary);
        } catch (IOException e) {
            System.err.println("⚠️ 索引持久化失败: " + e.getMessage());
        }
    }

    private void loadFromDisk() {
        try {
            Path chunksPath = Paths.get(DATA_DIR, CHUNKS_FILE);
            Path vocabPath = Paths.get(DATA_DIR, VOCAB_FILE);

            if (Files.exists(chunksPath) && Files.exists(vocabPath)) {
                chunks = mapper.readValue(chunksPath.toFile(), new TypeReference<>() {});
                vocabulary = mapper.readValue(vocabPath.toFile(), new TypeReference<>() {});
                rebuildIndex();
            }
        } catch (IOException e) {
            System.err.println("⚠️ 索引加载失败，将使用空索引: " + e.getMessage());
            chunks = new ArrayList<>();
            vocabulary = new LinkedHashMap<>();
        }
    }
}
