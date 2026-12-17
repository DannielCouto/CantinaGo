FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
# Pick up OS security fixes released after the base image (Trivy scan in CI). Pebble, the base image's
# service manager, is never used here (java is the entrypoint) and its Go build carries CVEs.
RUN apt-get update && apt-get upgrade -y && rm -rf /var/lib/apt/lists/* /usr/bin/pebble
WORKDIR /app
RUN useradd --system --uid 1001 app
COPY --from=build /app/target/cantinago-backend-*.jar app.jar
USER app
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=5 \
  CMD curl -fs http://localhost:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
