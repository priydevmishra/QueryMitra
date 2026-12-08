# Built from the project root (see docker-compose.yml), so it can see both frontend/ and backend/.

# Stage 1: build the React UI.
FROM node:24-alpine AS ui
WORKDIR /ui
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
# vite.config.js writes the build into ../backend/src/main/resources/static
RUN mkdir -p /backend/src/main/resources && npm run build

# Stage 2: build the jar with Maven (so you don't need Java installed to use Docker).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY backend/pom.xml .
RUN mvn -q dependency:go-offline
COPY backend/src ./src
COPY --from=ui /backend/src/main/resources/static ./src/main/resources/static
RUN mvn -q package -DskipTests

# Stage 3: a small image with only the Java runtime and the jar.
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 querymitra && mkdir /app/data && chown querymitra /app/data
COPY --from=build /build/target/querymitra-*.jar app.jar
# The sample glossary, so a server (like Render) has it too. docker-compose mounts your own copy over it.
COPY glossary.txt /app/glossary.txt
USER querymitra
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
