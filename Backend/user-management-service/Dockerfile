
FROM eclipse-temurin:17
WORKDIR /app
EXPOSE 8083
COPY target/user-management-service-0.0.1-SNAPSHOT.jar user-management-service.jar
ENTRYPOINT ["java", "-jar", "user-management-service.jar"]
