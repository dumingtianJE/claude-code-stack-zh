package com.claude.stack.zh.context;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 代码索引器 —— 文件遍历 + 文本切块
 *
 * <p>职责：递归遍历指定目录，读取支持的代码文件，按 ~500 字符切块，
 * 尽量在换行符处切分以保持代码完整性。
 */
public class CodeIndexer {

    /** 支持索引的文件后缀 */
    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of(".py", ".js", ".ts", ".md", ".java");

    /** 需要忽略的目录名 */
    private static final Set<String> IGNORED_DIRS = Set.of(
            "node_modules", ".git", "venv", ".venv", "__pycache__",
            "dist", "build", "target", ".idea", ".vscode"
    );

    /** 每个代码块的近似字符数 */
    private static final int CHUNK_SIZE = 500;

    /**
     * 递归遍历指定目录，读取支持的代码文件并切块。
     *
     * @param dirPath 要索引的目录路径
     * @return 切块后的 CodeChunk 列表
     */
    public List<CodeChunk> indexDirectory(String dirPath) {
        Path root = Paths.get(dirPath).toAbsolutePath().normalize();
        List<CodeChunk> chunks = new ArrayList<>();

        try {
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    String dirName = dir.getFileName().toString();
                    if (IGNORED_DIRS.contains(dirName)) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    String fileName = file.getFileName().toString();
                    String ext = getExtension(fileName);

                    if (!SUPPORTED_EXTENSIONS.contains(ext)) {
                        return FileVisitResult.CONTINUE;
                    }

                    try {
                        String content = Files.readString(file, StandardCharsets.UTF_8);
                        String relativePath = root.relativize(file).toString().replace('\\', '/');
                        List<String> textChunks = splitIntoChunks(content);

                        for (int i = 0; i < textChunks.size(); i++) {
                            // 估算起始行号
                            int precedingChars = 0;
                            for (int j = 0; j < i; j++) {
                                precedingChars += textChunks.get(j).length();
                            }
                            int startLine = countNewlines(content, precedingChars) + 1;

                            String chunkId = relativePath + "_" + i;
                            chunks.add(new CodeChunk(chunkId, textChunks.get(i), relativePath, startLine));
                        }
                    } catch (IOException e) {
                        // 无法读取的文件直接跳过
                    }

                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new RuntimeException("遍历目录失败: " + dirPath, e);
        }

        return chunks;
    }

    /**
     * 将文本按 ~500 字符切块，尽量在换行符处切分以保持代码完整性。
     *
     * <p>策略：
     * <ol>
     *   <li>优先在换行符处切分，避免切断一行代码</li>
     *   <li>如果某行超过 CHUNK_SIZE，强制切分</li>
     *   <li>返回切块列表，每个块尽量接近 CHUNK_SIZE 字符</li>
     * </ol>
     */
    List<String> splitIntoChunks(String text) {
        List<String> chunks = new ArrayList<>();
        StringBuilder currentChunk = new StringBuilder();
        int currentLen = 0;

        String[] lines = text.split("\n", -1);
        for (int lineIdx = 0; lineIdx < lines.length; lineIdx++) {
            String line = lines[lineIdx];
            // 保留换行符（除了最后一行可能没有）
            if (lineIdx < lines.length - 1) {
                line = line + "\n";
            }
            int lineLen = line.length();

            // 如果当前行本身超过 CHUNK_SIZE，强制切分
            if (lineLen > CHUNK_SIZE) {
                if (currentLen > 0) {
                    chunks.add(currentChunk.toString());
                    currentChunk = new StringBuilder();
                    currentLen = 0;
                }
                for (int i = 0; i < line.length(); i += CHUNK_SIZE) {
                    chunks.add(line.substring(i, Math.min(i + CHUNK_SIZE, line.length())));
                }
                continue;
            }

            // 如果加入这一行会超过 CHUNK_SIZE，先存当前块
            if (currentLen + lineLen > CHUNK_SIZE && currentLen > 0) {
                chunks.add(currentChunk.toString());
                currentChunk = new StringBuilder();
                currentLen = 0;
            }

            currentChunk.append(line);
            currentLen += lineLen;
        }

        if (currentLen > 0) {
            chunks.add(currentChunk.toString());
        }

        return chunks;
    }

    private static String getExtension(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex >= 0 ? fileName.substring(dotIndex).toLowerCase() : "";
    }

    private static int countNewlines(String text, int upToChars) {
        int count = 0;
        int limit = Math.min(upToChars, text.length());
        for (int i = 0; i < limit; i++) {
            if (text.charAt(i) == '\n') {
                count++;
            }
        }
        return count;
    }
}
