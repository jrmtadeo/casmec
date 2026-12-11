FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /workspace/target/casmec-1.0.0.jar /app/casmec.jar
ENV CASMEC_API_HOST=0.0.0.0
CMD ["java", "-jar", "/app/casmec.jar", "--api-only"]
