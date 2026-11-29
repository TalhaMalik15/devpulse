# DevPulse container image: one image with the API and the dashboard inside.
#
# Multi-stage build: each stage has only the tools it needs, and the final image contains just a
# Java runtime and the jar. No Node, no Gradle, no source code, no build caches: smaller to ship,
# and less software that could have vulnerabilities. See docs/decisions/013-containers-and-ci.md.
#
# Build:  docker build -t devpulse .        Run with PostgreSQL:  docker compose up
# Base image versions are pinned exactly (each published at least 7 days before it was chosen).

# ---- Stage 1: build the React dashboard --------------------------------------------------------
FROM node:26.13.1-alpine AS frontend
WORKDIR /app/frontend
# Dependencies first, so this slow layer is cached until package-lock.json changes.
COPY frontend/package.json frontend/package-lock.json frontend/.npmrc ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
# Writes the built dashboard to /app/backend/src/main/resources/static (see vite.config.ts).
RUN npm run build

# ---- Stage 2: build the Spring Boot jar --------------------------------------------------------
FROM eclipse-temurin:21.0.13.1_2-jdk-alpine AS backend
WORKDIR /app
COPY gradlew settings.gradle.kts gradle.properties ./
COPY gradle/ gradle/
COPY backend/build.gradle.kts backend/
# Download Gradle and all dependencies in their own cached layer.
RUN ./gradlew --no-daemon :backend:dependencies > /dev/null
COPY backend/src/ backend/src/
COPY --from=frontend /app/backend/src/main/resources/static/ backend/src/main/resources/static/
# Tests run in CI, not here: the image build only packages code that CI has already checked.
RUN ./gradlew --no-daemon :backend:bootJar

# ---- Stage 3: the runtime image ------------------------------------------------------------------
FROM eclipse-temurin:21.0.13.1_2-jre-alpine
# Run as an unprivileged user: if the app were ever compromised, the attacker isn't root.
# A fixed numeric id, so file ownership means the same thing on any host.
RUN addgroup -S -g 10001 devpulse && adduser -S -u 10001 -G devpulse -H -s /sbin/nologin devpulse
WORKDIR /app
COPY --from=backend --chown=10001:10001 /app/backend/build/libs/devpulse.jar app.jar
USER 10001:10001

# Inside a container the app must listen on all interfaces; the host decides what's exposed
# (docker-compose.yml publishes it on 127.0.0.1 only). Use at most 75% of the container's memory.
ENV SPRING_PROFILES_ACTIVE=prod \
    SERVER_ADDRESS=0.0.0.0 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080

# Docker marks the container unhealthy if the health endpoint stops answering.
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD ["wget", "-q", "-O", "/dev/null", "http://127.0.0.1:8080/api/health"]

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
