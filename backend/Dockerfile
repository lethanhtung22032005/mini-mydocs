FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q package -DskipTests
# Tách thư viện ra khỏi jar để container đổi file chỉ lấy đúng vài thư viện nó cần
RUN java -Djarmode=tools -jar target/mini-mydocs.jar extract --destination target/tach

# LibreOffice đọc file Word của người lạ nên ở riêng: không mạng, không thấy file, CSDL hay khóa bí mật (docs/05-bao-mat.md)
FROM eclipse-temurin:21-jre AS converter
# ocrmypdf, tesseract: đọc chữ trong PDF scan tiếng Việt, Anh, Nhật
# font thay Calibri/Times/Arial và chữ Nhật, Trung. Không cài Caladea (thay Cambria): thiếu chữ Việt nên mỗi từ bị vẽ
# bằng hai font, trích chữ ra thứ tự sai
RUN apt-get update && apt-get install -y --no-install-recommends libreoffice-writer-nogui \
        ocrmypdf tesseract-ocr-vie tesseract-ocr-jpn \
        fonts-liberation fonts-crosextra-carlito fonts-noto-cjk \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 app && mkdir -p /run/converter && chown app /run/converter
COPY --from=build /app/target/tach/mini-mydocs.jar /app/
COPY --from=build /app/target/tach/lib/slf4j-api-*.jar /app/target/tach/lib/logback-*.jar /app/lib/
USER app
ENV HOME=/tmp
HEALTHCHECK --interval=10s --timeout=5s --start-period=30s CMD test -S /run/converter/office.sock
ENTRYPOINT ["java", "-Xmx96m", "-cp", "/app/mini-mydocs.jar:/app/lib/*", \
    "com.minimydocs.processing.ConverterServer", "/run/converter/office.sock"]

FROM eclipse-temurin:21-jre AS backend
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 app && mkdir -p /data/storage /run/converter \
    && chown app /data/storage /run/converter
COPY --from=build /app/target/mini-mydocs.jar /app/app.jar
USER app
ENV STORAGE_DIR=/data/storage HOME=/tmp
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=5s --start-period=60s --retries=10 \
    CMD curl -fs http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=65", "-jar", "/app/app.jar"]
