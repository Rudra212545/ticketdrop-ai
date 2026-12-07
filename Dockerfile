# ==============================================================================
# TicketDrop AI — Multi-Stage Java 21 Dockerfile for Hugging Face Docker Space
# Runs core-service (:8081), ai-service (:8083), and api-gateway (:7860)
# ==============================================================================

# Stage 1: Build Spring Boot fat JARs using Maven Wrapper
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /build

COPY backend/mvnw backend/mvnw
COPY backend/.mvn backend/.mvn
COPY backend/pom.xml backend/pom.xml
COPY backend/common-events/pom.xml backend/common-events/pom.xml
COPY backend/api-gateway/pom.xml backend/api-gateway/pom.xml
COPY backend/core-service/pom.xml backend/core-service/pom.xml
COPY backend/async-worker-service/pom.xml backend/async-worker-service/pom.xml
COPY backend/ai-service/pom.xml backend/ai-service/pom.xml

# Normalize line endings on mvnw in case repo was checked out on Windows
RUN sed -i 's/\r$//' backend/mvnw && chmod +x backend/mvnw

COPY backend/common-events/src backend/common-events/src
COPY backend/api-gateway/src backend/api-gateway/src
COPY backend/core-service/src backend/core-service/src
COPY backend/ai-service/src backend/ai-service/src

WORKDIR /build/backend
RUN ./mvnw -B clean package -DskipTests -pl common-events,core-service,ai-service,api-gateway

# Stage 2: Lightweight Java 21 Runtime Image (non-root UID 1000 for HF Spaces)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN apk add --no-cache wget && adduser -D -u 1000 hfuser

COPY --from=builder /build/backend/core-service/target/core-service-*.jar /app/core-service.jar
COPY --from=builder /build/backend/ai-service/target/ai-service-*.jar /app/ai-service.jar
COPY --from=builder /build/backend/api-gateway/target/api-gateway-*.jar /app/api-gateway.jar
COPY deploy/hf-start.sh /app/hf-start.sh

RUN sed -i 's/\r$//' /app/hf-start.sh && chmod +x /app/hf-start.sh && chown -R hfuser:hfuser /app

USER hfuser
ENV PORT=7860
EXPOSE 7860

ENTRYPOINT ["/app/hf-start.sh"]
