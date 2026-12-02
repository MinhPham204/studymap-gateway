# Match the Java 21 and Maven images used by the other StudyMap services.
FROM maven:3.9.11-amazoncorretto-21-al2023 AS builder
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn clean package -DskipTests

FROM eclipse-temurin:21-jdk-alpine-3.22
WORKDIR /app
COPY --from=builder /app/target/*.jar api-gateway.jar

EXPOSE 8090
ENTRYPOINT ["java", "-jar", "/app/api-gateway.jar"]
