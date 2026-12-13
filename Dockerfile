# Build the application with the same Java release used by CI.
FROM maven:3.9.11-eclipse-temurin-21-alpine AS build
WORKDIR /workspace
COPY pom.xml .
RUN mvn --batch-mode --no-transfer-progress dependency:go-offline
COPY src ./src
RUN mvn --batch-mode --no-transfer-progress -DskipTests package

# Run as an unprivileged user in a minimal JRE image.
FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S -g 10001 deviceflow \
    && adduser -S -D -H -u 10001 -G deviceflow deviceflow
WORKDIR /app
COPY --from=build --chown=deviceflow:deviceflow /workspace/target/deviceflow-0.1.0-SNAPSHOT.jar /app/app.jar
USER deviceflow
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
  CMD wget -q -O /dev/null http://127.0.0.1:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
