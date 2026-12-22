FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B package

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN mkdir -p /app/data/db /app/results && chown -R 10001:10001 /app
COPY --from=build /build/target/etf-momentum-system-1.0.0.jar /app/app.jar
USER 10001:10001
ENV SPRING_PROFILES_ACTIVE=hosted
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=55", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
