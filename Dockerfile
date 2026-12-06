FROM maven:3.9-eclipse-temurin-21@sha256:99e61abcff91a9b1333463bd8451fb18495d6eba9250ac66a338b518f8278320 AS build
WORKDIR /work
COPY pom.xml .
COPY src/main src/main
RUN --mount=type=cache,id=vericred-maven,target=/root/.m2/repository,sharing=locked mvn -B -Dmaven.test.skip=true package
FROM eclipse-temurin:21-jre@sha256:6685f53f44eb3e4878625c6995e05384066e9d400df2eb18fcc7888740492ec7
WORKDIR /app
COPY --from=build /work/target/credential-verification-*.jar /app/service.jar
USER 10001
ENTRYPOINT ["java","-XX:MaxRAMPercentage=70","-jar","/app/service.jar"]
