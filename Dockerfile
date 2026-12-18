FROM node:22-alpine AS ui
WORKDIR /ui
COPY web/package*.json ./
RUN npm ci
COPY web/ .
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
COPY --from=ui /ui/dist web/dist
RUN mvn -B package

FROM eclipse-temurin:21-jre
RUN mkdir /data && chown 10001 /data
COPY --from=build /app/target/interviews-1.0.jar /app.jar
USER 10001
ENV DB_PATH=/data/interviews.db
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=65","-jar","/app.jar"]
