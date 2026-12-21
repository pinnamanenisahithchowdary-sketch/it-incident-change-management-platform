# Build stage: Maven + JDK 17. Dependencies are downloaded at build time.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q package -DskipTests

# Runtime stage: JRE only.
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/incident-change-platform-0.1.0.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
