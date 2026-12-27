FROM node:22-alpine AS client
WORKDIR /client
COPY client/package*.json ./
RUN npm ci
COPY client/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS server
WORKDIR /app
COPY backend/pom.xml ./
COPY backend/src ./src
COPY --from=client /client/dist ./src/main/resources/static
RUN mvn -q -B package

FROM eclipse-temurin:21-jre
COPY --from=server /app/target/backend-0.0.1-SNAPSHOT.jar /app.jar
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-jar", "/app.jar"]
