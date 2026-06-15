# ═══════════════════════════════════════════════════════════════
#  customer-service-server Dockerfile
#  智能客服与售后处理 MCP 服务
# ═══════════════════════════════════════════════════════════════

FROM maven:3.9-eclipse-temurin-17 AS builder

WORKDIR /build

COPY pom.xml ./pom.xml
COPY customer-service-server/pom.xml ./customer-service-server/pom.xml
COPY ecommerce-server/pom.xml ./ecommerce-server/pom.xml
COPY biz-integration-server/pom.xml ./biz-integration-server/pom.xml
COPY team-memory-server/pom.xml ./team-memory-server/pom.xml
COPY code-context-server/pom.xml ./code-context-server/pom.xml

RUN --mount=type=cache,target=/root/.m2 \
    mvn dependency:go-offline -pl customer-service-server -am -q 2>/dev/null || true

COPY customer-service-server/src ./customer-service-server/src

RUN --mount=type=cache,target=/root/.m2 \
    mvn clean package -DskipTests -pl customer-service-server -am -q && \
    cp customer-service-server/target/customer-service-server-0.1.0.jar /app.jar

FROM eclipse-temurin:17-jre-alpine

RUN apk add --no-cache tzdata && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone

RUN addgroup -S app && adduser -S app -G app

WORKDIR /app
COPY --from=builder /app.jar /app/customer-service-server.jar

USER app

ENV JAVA_OPTS="-Xms128m -Xmx256m"

# SSE 模式端口
EXPOSE 8083

# MCP Server 默认以 SSE 模式启动，端口 8083
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/customer-service-server.jar --transport=sse --port=8083"]
