# Shared multi-stage Dockerfile for every Spring Boot service in this repo.
# Build with:  docker build --build-arg SERVICE=userService -t connectionhub/user-service .

# ---------- build stage ----------
FROM maven:3.9-eclipse-temurin-21 AS build
ARG SERVICE
WORKDIR /workspace

# Resolve dependencies first so they are cached between source-only changes
COPY ${SERVICE}/pom.xml .
RUN mvn -B -q dependency:go-offline -Djib.skip=true || true

COPY ${SERVICE}/src ./src
# jib is bound to the package phase in the poms and would try to push to Docker Hub; skip it
RUN mvn -B -q package -DskipTests -Djib.skip=true \
    && cp target/*.jar /workspace/app.jar

# ---------- runtime stage ----------
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app app
WORKDIR /app
COPY --from=build /workspace/app.jar app.jar
USER app

# Size the heap from the container memory limit
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
