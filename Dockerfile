FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN mvn --batch-mode package dependency:copy-dependencies -DincludeScope=runtime

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/JobRecruitmentSystem-1.0-SNAPSHOT.jar app.jar
COPY --from=build /app/target/dependency lib
COPY --from=build /app/src/main/resources src/main/resources
USER 10001
CMD ["java", "-cp", "app.jar:lib/*", "com.recruitment.Main"]