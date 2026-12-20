FROM maven:3.10.2-eclipse-temurin-27@sha256:f290c21ed5f807f94c4d9cb4bfd7d73fa2be3b3905ee508130352935eea0e23f AS build
WORKDIR /work
COPY pom.xml .
COPY src/main src/main
RUN --mount=type=cache,id=vericred-maven,target=/root/.m2/repository,sharing=locked mvn -B -Dmaven.test.skip=true package
FROM eclipse-temurin:21-jre@sha256:6685f53f44eb3e4878625c6995e05384066e9d400df2eb18fcc7888740492ec7
WORKDIR /app
COPY --from=build /work/target/credential-verification-*.jar /app/service.jar
USER 10001
ENTRYPOINT ["java","-XX:MaxRAMPercentage=70","-jar","/app/service.jar"]
