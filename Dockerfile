FROM eclipse-temurin:17-jdk-jammy AS build

WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -DskipTests dependency:go-offline

COPY src/ src/
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:17-jre-alpine AS runtime

RUN addgroup -S payments && adduser -S payments -G payments

WORKDIR /app

COPY --from=build --chown=payments:payments \
    /workspace/target/payments-api-0.0.1-SNAPSHOT.jar \
    /app/payments-api.jar

USER payments:payments

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/payments-api.jar"]
