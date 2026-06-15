package com.claude.stack.zh.memory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 团队记忆存储类 —— SQLite CRUD 操作
 *
 * <p>纯数据逻辑层，负责团队记忆的增删查改，不涉及任何 MCP 协议逻辑。
 *
 * <p>表结构：
 * <pre>
 * id               INTEGER   主键，自增
 * project_name     TEXT      项目名称
 * decision_content TEXT      决策 / 记忆内容
 * tags             TEXT      标签，逗号分隔
 * updated_at       TIMESTAMP 默认当前时间
 * </pre>
 */
public class MemoryRepository {

    private final String dbPath;

    /**
     * 初始化存储实例，自动建表。
     *
     * @param dbPath SQLite 数据库文件路径，默认 team_memory.db
     */
    public MemoryRepository(String dbPath) {
        this.dbPath = dbPath;
        ensureTable();
    }

    public MemoryRepository() {
        this("team_memory.db");
    }

    // ──────────────────────────────────────────────────────────
    //  内部：获取连接 & 建表
    // ──────────────────────────────────────────────────────────

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + dbPath);
    }

    /**
     * 确保 team_memories 表存在。
     */
    private void ensureTable() {
        String sql = """
                CREATE TABLE IF NOT EXISTS team_memories (
                    id               INTEGER   PRIMARY KEY AUTOINCREMENT,
                    project_name     TEXT      NOT NULL,
                    decision_content TEXT      NOT NULL,
                    tags             TEXT      DEFAULT '',
                    updated_at       TIMESTAMP DEFAULT (datetime('now', 'localtime'))
                )
                """;
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        } catch (SQLException e) {
            throw new RuntimeException("无法初始化 team_memories 表", e);
        }
    }

    // ──────────────────────────────────────────────────────────
    //  CRUD 操作
    // ──────────────────────────────────────────────────────────

    /**
     * 新增一条团队记忆。
     *
     * @param projectName     项目名称
     * @param decisionContent 决策 / 记忆内容
     * @param tags            逗号分隔的标签字符串
     * @return 新插入记录的自增 id
     */
    public int addMemory(String projectName, String decisionContent, String tags) {
        String sql = "INSERT INTO team_memories (project_name, decision_content, tags) VALUES (?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, projectName);
            ps.setString(2, decisionContent);
            ps.setString(3, tags != null ? tags : "");
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("新增团队记忆失败", e);
        }
        return -1;
    }

    /**
     * 根据项目名称查询所有相关记忆，按更新时间倒序排列。
     *
     * @param projectName 项目名称
     * @return 匹配的记录列表
     */
    public List<Memory> getMemoriesByProject(String projectName) {
        String sql = """
                SELECT id, project_name, decision_content, tags, updated_at
                FROM team_memories
                WHERE project_name = ?
                ORDER BY updated_at DESC
                """;
        List<Memory> result = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, projectName);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("查询项目记忆失败", e);
        }
        return result;
    }

    /**
     * 根据标签模糊搜索记忆（跨项目）。
     *
     * <p>匹配策略：精确匹配 / 标签在开头 / 标签在中间 / 标签在末尾
     *
     * @param tag 要搜索的标签关键词
     * @return 匹配的记录列表，按更新时间倒序
     */
    public List<Memory> searchMemoriesByTag(String tag) {
        String sql = """
                SELECT id, project_name, decision_content, tags, updated_at
                FROM team_memories
                WHERE tags = ?
                   OR tags LIKE ?
                   OR tags LIKE ?
                   OR tags LIKE ?
                ORDER BY updated_at DESC
                """;
        List<Memory> result = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tag);                           // 精确匹配
            ps.setString(2, tag + ",%");                    // 标签在开头
            ps.setString(3, "%," + tag + ",%");             // 标签在中间
            ps.setString(4, "%," + tag);                    // 标签在末尾
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("按标签搜索记忆失败", e);
        }
        return result;
    }

    /**
     * 根据记录 id 删除一条记忆。
     *
     * @param memoryId 要删除的记录 id
     * @return true 表示成功删除，false 表示未找到对应记录
     */
    public boolean deleteMemory(int memoryId) {
        String sql = "DELETE FROM team_memories WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, memoryId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("删除记忆失败", e);
        }
    }

    // ──────────────────────────────────────────────────────────
    //  内部：ResultSet → Memory 映射
    // ──────────────────────────────────────────────────────────

    private Memory mapRow(ResultSet rs) throws SQLException {
        return new Memory(
                rs.getInt("id"),
                rs.getString("project_name"),
                rs.getString("decision_content"),
                rs.getString("tags"),
                rs.getString("updated_at")
        );
    }
}
