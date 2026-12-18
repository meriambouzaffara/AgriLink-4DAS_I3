FROM eclipse-temurin:17
WORKDIR /app
EXPOSE 8085
COPY target/cooperative-management-service-0.0.1-SNAPSHOT.jar cooperative-management-service.jar
ENTRYPOINT ["java", "-jar", "cooperative-management-service.jar"]
