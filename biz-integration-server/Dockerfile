# ═══════════════════════════════════════════════════════════════
#  biz-integration-server Dockerfile
#  多阶段构建：Maven 编译 → JDK 17 运行时
#
#  构建命令（在项目根目录执行）：
#    docker build -f biz-integration-server/Dockerfile -t biz-integration-server .
# ═══════════════════════════════════════════════════════════════

# ── Stage 1: 构建阶段 ──────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-17 AS builder

WORKDIR /build

# 复制所有模块的 POM（满足父 POM reactor 解析）
COPY pom.xml ./pom.xml
COPY biz-integration-server/pom.xml ./biz-integration-server/pom.xml
COPY team-memory-server/pom.xml ./team-memory-server/pom.xml
COPY code-context-server/pom.xml ./code-context-server/pom.xml
COPY ecommerce-server/pom.xml ./ecommerce-server/pom.xml
COPY customer-service-server/pom.xml ./customer-service-server/pom.xml

# 预下载依赖（利用缓存层）
RUN --mount=type=cache,target=/root/.m2 \
    mvn dependency:go-offline -pl biz-integration-server -am -q 2>/dev/null || true

# 复制源代码
COPY biz-integration-server/src ./biz-integration-server/src

# 编译打包
RUN --mount=type=cache,target=/root/.m2 \
    mvn clean package -DskipTests -pl biz-integration-server -am -q && \
    cp biz-integration-server/target/biz-integration-server-0.1.0.jar /app.jar

# ── Stage 2: 运行阶段 ──────────────────────────────────────────
FROM eclipse-temurin:17-jre-alpine

# 安装 tzdata 支持时区
RUN apk add --no-cache tzdata && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone

# 创建非 root 用户运行
RUN addgroup -S app && adduser -S app -G app

WORKDIR /app
COPY --from=builder /app.jar /app/biz-integration-server.jar

# 切换到非 root 用户
USER app

# ── 环境变量（可通过 docker run -e 覆盖）─────────────────────
ENV BIZ_API_BASE_URL="http://localhost:8080"
ENV BIZ_API_TOKEN=""
ENV QWEATHER_API_KEY="5eab4a929a6e49a787d2aa8450bee519"

# JVM 参数（可通过 docker run -e JAVA_OPTS 覆盖）
ENV JAVA_OPTS="-Xms128m -Xmx256m"

# SSE 模式端口
EXPOSE 8081

# MCP Server 默认以 SSE 模式启动，端口 8081
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/biz-integration-server.jar --transport=sse --port=8081"]
