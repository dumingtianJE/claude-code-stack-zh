# ═══════════════════════════════════════════════════════════════
#  ecommerce-server Dockerfile
#  多阶段构建：Maven 编译 → JDK 17 运行时
#
#  构建命令（在项目根目录执行）：
#    docker build -f ecommerce-server/Dockerfile -t ecommerce-server .
# ═══════════════════════════════════════════════════════════════

# ── Stage 1: 构建阶段 ──────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-17 AS builder

WORKDIR /build

# 复制所有模块的 POM（满足父 POM reactor 解析）
COPY pom.xml ./pom.xml
COPY ecommerce-server/pom.xml ./ecommerce-server/pom.xml
COPY biz-integration-server/pom.xml ./biz-integration-server/pom.xml
COPY team-memory-server/pom.xml ./team-memory-server/pom.xml
COPY code-context-server/pom.xml ./code-context-server/pom.xml
COPY customer-service-server/pom.xml ./customer-service-server/pom.xml

# 预下载依赖（利用缓存层）
RUN --mount=type=cache,target=/root/.m2 \
    mvn dependency:go-offline -pl ecommerce-server -am -q 2>/dev/null || true

# 复制源代码
COPY ecommerce-server/src ./ecommerce-server/src

# 编译打包
RUN --mount=type=cache,target=/root/.m2 \
    mvn clean package -DskipTests -pl ecommerce-server -am -q && \
    cp ecommerce-server/target/ecommerce-server-0.1.0.jar /app.jar

# ── Stage 2: 运行阶段 ──────────────────────────────────────────
FROM eclipse-temurin:17-jre-alpine

# 安装 tzdata 支持时区
RUN apk add --no-cache tzdata && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone

# 创建非 root 用户运行
RUN addgroup -S app && adduser -S app -G app

WORKDIR /app
COPY --from=builder /app.jar /app/ecommerce-server.jar

# 切换到非 root 用户
USER app

# ── 环境变量（可通过 docker run -e 覆盖）─────────────────────
# 拼多多
ENV PDD_CLIENT_ID=""
ENV PDD_CLIENT_SECRET=""
ENV PDD_ACCESS_TOKEN=""

# 抖音电商
ENV DOUYIN_APP_KEY=""
ENV DOUYIN_APP_SECRET=""
ENV DOUYIN_ACCESS_TOKEN=""
ENV DOUYIN_SHOP_ID=""

# 天猫/淘宝
ENV TMALL_APP_KEY=""
ENV TMALL_APP_SECRET=""
ENV TMALL_ACCESS_TOKEN=""
ENV TMALL_SESSION_KEY=""

# 京东
ENV JD_APP_KEY=""
ENV JD_APP_SECRET=""
ENV JD_ACCESS_TOKEN=""
ENV JD_SHOP_ID=""

# JVM 参数
ENV JAVA_OPTS="-Xms128m -Xmx256m"

# SSE 模式端口（可通过 docker run -p 覆盖）
EXPOSE 8082

# MCP Server 默认以 SSE 模式启动，端口 8082
# 如需 stdio 模式，覆盖 CMD 为: ["java", "-jar", "/app/ecommerce-server.jar"]
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/ecommerce-server.jar --transport=sse --port=8082"]
