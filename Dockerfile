# §8.4 多階段建置：先用 Maven 打包，再用只有 JRE 的映像檔執行（映像檔比較小，也不含原始碼與建置工具）。
#
#   docker build -t intern-search .
#   docker run -p 8081:8081 -e TAVILY_API_KEY=tvly-... intern-search
#
# 金鑰只用環境變數 TAVILY_API_KEY 傳入；secret.properties、cache/ 不會被複製進映像檔（見 .dockerignore）。

# ---- 1. 建置 ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
# 先只複製 pom.xml 下載相依套件，原始碼改動時這一層可以沿用快取
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
# 測試在開發時與 PR 前執行（mvn test），建置映像檔時略過以加快部署
RUN mvn -q -B -DskipTests package

# ---- 2. 執行 ----
FROM eclipse-temurin:17-jre
WORKDIR /app
# 不用 root 執行；cache/ 要能寫入（Tavily 與 HTML 快取，容器重啟後會清空）
RUN useradd --system --uid 10001 app && mkdir -p /app/cache && chown app:app /app/cache
COPY --from=build /src/target/app.jar app.jar
# Stage 1、2 的網址檔（/api/stage1、/api/stage2 使用）
COPY data ./data
USER app

# 免費方案只有 512 MB 記憶體。2026-12-06 實測（「行銷」+ 自動延伸、偏好搜尋、/api/stage2）：
# heap 上限 150 MB 就能跑完，整個程序最多 294 MB；上限 200 MB 時 345 MB。
# 所以 heap 用容器記憶體的 50%（512 MB → 256 MB），其餘留給 metaspace、執行緒堆疊、程式碼快取；
# SerialGC 的額外記憶體最少；記憶體不足時直接結束，讓平台重啟，而不是卡住。
ENV JAVA_OPTS="-XX:MaxRAMPercentage=50 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError -Xss512k -XX:ReservedCodeCacheSize=64m -XX:MaxMetaspaceSize=128m -XX:TieredStopAtLevel=1"
# 平台會用環境變數 PORT 指定埠號（application.properties：server.port=${PORT:8081}）
EXPOSE 8081
CMD ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
