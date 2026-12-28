FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
# LibreOffice đổi file Word sang PDF; font thay Calibri/Cambria/Times và chữ Nhật, Trung
RUN apt-get update && apt-get install -y --no-install-recommends curl libreoffice-writer-nogui \
        fonts-liberation fonts-crosextra-carlito fonts-crosextra-caladea fonts-noto-cjk \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 app && mkdir -p /data/storage && chown app /data/storage
COPY --from=build /app/target/mini-mydocs.jar /app/app.jar
USER app
ENV STORAGE_DIR=/data/storage HOME=/tmp
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=5s --start-period=60s --retries=10 \
    CMD curl -fs http://localhost:8080/actuator/health || exit 1
# Chừa một nửa RAM cho phần ngoài heap và hai tiến trình LibreOffice chạy cùng container
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-jar", "/app/app.jar"]
