# Stage 1: build the jar with Maven (so you don't need Java installed to use Docker).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q package -DskipTests

# Stage 2: a small image with only the Java runtime and the jar.
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 querymitra
COPY --from=build /build/target/querymitra-*.jar app.jar
USER querymitra
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
