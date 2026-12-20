FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace
COPY pom.xml mvnw ./
COPY .mvn/wrapper/ .mvn/wrapper/
RUN sed -i 's/\r$//' mvnw && sh ./mvnw -B -ntp --version
COPY src ./src
RUN sh ./mvnw -B -ntp verify

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --uid 10001 --create-home campus && mkdir -p /app/uploads && chown -R campus:campus /app
COPY --from=build --chown=campus:campus /workspace/target/campus-portal-*.jar /app/app.jar
USER campus
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
