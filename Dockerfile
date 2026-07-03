# ========== 阶段 1：构建 ==========
FROM maven:3.9-eclipse-temurin-17 AS builder

WORKDIR /build

# 先只拷贝 pom，利用 Docker 缓存下载依赖
COPY pom.xml .
RUN mvn -B dependency:go-offline

# 拷贝源码并构建（跳过测试以加快镜像构建；CI 中单独跑测试）
COPY src ./src
RUN mvn -B clean package -DskipTests

# ========== 阶段 2：运行 ==========
FROM eclipse-temurin:17-jre

LABEL org.opencontainers.image.title="ai-review" \
      org.opencontainers.image.description="AI 代码审查服务" \
      org.opencontainers.image.source="https://github.com/binghe001"

WORKDIR /app

# 拷贝构建产物
COPY --from=builder /build/target/*.jar app.jar

# 默认端口（与 application.yml 一致）
ENV SERVER_PORT=5002 \
    TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms256m -Xmx512m"

EXPOSE 5002

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Dserver.port=${SERVER_PORT} -jar app.jar"]
