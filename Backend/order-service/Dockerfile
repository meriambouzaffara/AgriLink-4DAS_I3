FROM maven:3.9-eclipse-temurin-17-alpine AS build
WORKDIR /app

# Keep dependency resolution cached when only source files change.
COPY pom.xml ./
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
COPY --from=build --chown=appuser:appgroup /app/target/order-service-0.0.1-SNAPSHOT.jar app.jar

USER appuser

# The integration profile defaults to 8087; standalone defaults to 8083.
EXPOSE 8087
ENTRYPOINT ["java", "-jar", "app.jar"]
