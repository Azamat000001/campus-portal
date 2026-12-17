FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --uid 10001 --create-home campus && mkdir -p /app/uploads && chown -R campus:campus /app
COPY --from=build --chown=campus:campus /workspace/target/campus-portal-*.jar /app/app.jar
USER campus
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
