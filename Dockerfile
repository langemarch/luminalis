# Luminalis — Java 21 + Spring Boot 3.3.5 Çok Aşamalı Üretim Dockerfile
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache tzdata curl \
    && cp /usr/share/zoneinfo/Europe/Istanbul /etc/localtime \
    && echo "Europe/Istanbul" > /etc/timezone

ENV TZ=Europe/Istanbul \
    LANG=C.UTF-8 \
    PORT=8000 \
    JAVA_OPTS="-XX:MaxRAMPercentage=65.0 -Dfile.encoding=UTF-8"

COPY --from=build /app/target/luminalis-backend-1.0.0.jar app.jar
EXPOSE 8000

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD curl -fsS http://localhost:8000/api/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
