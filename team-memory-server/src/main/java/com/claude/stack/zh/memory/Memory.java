package com.claude.stack.zh.memory;

/**
 * 团队记忆数据模型
 *
 * <p>对应 SQLite 中 team_memories 表的一条记录。
 *
 * @param id               自增主键
 * @param projectName      项目名称
 * @param decisionContent  决策 / 记忆内容
 * @param tags             逗号分隔的标签（如 "架构,数据库,缓存"）
 * @param updatedAt        更新时间
 */
public record Memory(
        int id,
        String projectName,
        String decisionContent,
        String tags,
        String updatedAt
) {

    /**
     * 格式化为可读文本（用于 MCP 工具返回）
     */
    public String toDisplayString() {
        return String.format("  [%d] %s | 标签：%s%n       %s",
                id, updatedAt, tags, decisionContent);
    }

    /**
     * 格式化为跨项目搜索结果的可读文本
     */
    public String toSearchDisplayString() {
        return String.format("  [%d] 项目：%s | 标签：%s | %s%n       %s",
                id, projectName, tags, updatedAt, decisionContent);
    }
}
