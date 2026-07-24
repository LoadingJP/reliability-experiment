# syntax=docker/dockerfile:1.7

FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml pom.xml
COPY event-contract/pom.xml event-contract/pom.xml
COPY event-consumer/pom.xml event-consumer/pom.xml
COPY experiment-runner/pom.xml experiment-runner/pom.xml
COPY fraud-service/pom.xml fraud-service/pom.xml
COPY payment-service/pom.xml payment-service/pom.xml
RUN mvn -B -pl fraud-service -am dependency:go-offline

COPY fraud-service/src fraud-service/src
RUN mvn -B -pl fraud-service -am -DskipTests package

FROM eclipse-temurin:21-jre-jammy

LABEL org.opencontainers.image.title="fraud-service" \
      org.opencontainers.image.description="Fraud Service runtime for the reliability experiment testbed" \
      org.opencontainers.image.source="https://github.com/LoadingJP/reliability-experiment" \
      org.opencontainers.image.version="0.1.0-SNAPSHOT"

ENV APP_HOME=/app \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --home-dir /app --shell /usr/sbin/nologin app \
    && mkdir -p /app /tmp/app \
    && chown -R app:app /app /tmp/app

WORKDIR /app
COPY --from=build --chown=app:app /workspace/fraud-service/target/fraud-service.jar /app/app.jar

USER app
EXPOSE 8081

HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=12 \
    CMD curl -fsS http://localhost:8081/actuator/health | grep -q '"status":"UP"'

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
