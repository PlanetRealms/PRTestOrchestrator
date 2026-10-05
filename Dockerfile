FROM eclipse-temurin:25-jdk AS build

WORKDIR /build

# Gradle wrapper + project configuration
COPY gradlew .
COPY gradle ./gradle
COPY build.gradle* settings.gradle* ./

RUN chmod +x gradlew

# Local manually provided dependencies.
# Gradle loads every *.jar from ./libs.
COPY libs ./libs

# Application sources
COPY src ./src
COPY infra-config ./infra-config

# Build the application distribution
RUN ./gradlew --no-daemon clean installDist

# Normalize the generated Gradle distribution directory
# so the runtime stage does not depend on the project name.
RUN DIST_DIR="$(find build/install -mindepth 1 -maxdepth 1 -type d | head -n 1)" \
    && test -n "$DIST_DIR" \
    && cp -a "$DIST_DIR" /orchestrator


FROM eclipse-temurin:25-jre

WORKDIR /app

COPY --from=build /orchestrator /app/orchestrator
COPY --from=build /build/infra-config /app/infra-config

# Gradle generates a launcher script based on the application/project name.
# Expose it under a stable command name.
RUN LAUNCHER="$(find /app/orchestrator/bin \
        -maxdepth 1 \
        -type f \
        ! -name '*.bat' \
        | head -n 1)" \
    && test -n "$LAUNCHER" \
    && ln -s "$LAUNCHER" /usr/local/bin/test-orchestrator

ENTRYPOINT ["test-orchestrator"]