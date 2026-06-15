package com.claude.stack.zh.context;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 代码块数据模型
 *
 * <p>表示从代码文件中切分出来的一个文本块，附带来源信息。
 */
public class CodeChunk {

    private final String id;
    private final String content;
    private final String filePath;
    private final int startLine;

    @JsonCreator
    public CodeChunk(
            @JsonProperty("id") String id,
            @JsonProperty("content") String content,
            @JsonProperty("filePath") String filePath,
            @JsonProperty("startLine") int startLine) {
        this.id = id;
        this.content = content;
        this.filePath = filePath;
        this.startLine = startLine;
    }

    public String getId() {
        return id;
    }

    public String getContent() {
        return content;
    }

    public String getFilePath() {
        return filePath;
    }

    public int getStartLine() {
        return startLine;
    }

    @Override
    public String toString() {
        return String.format("─── %s ───%n📄 文件：%s  |  行号：%d%n%s",
                id, filePath, startLine, content);
    }
}
