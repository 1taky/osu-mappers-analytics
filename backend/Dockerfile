FROM maven:3-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/osu-sync.jar /app/osu-sync.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/osu-sync.jar"]
CMD ["serve"]
