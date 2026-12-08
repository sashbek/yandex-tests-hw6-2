# syntax=docker/dockerfile:1.7

# BUILD
FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /workspace

ARG REVISION=1.0.0
ARG BUILD_COMMIT=unknown

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw
RUN ./mvnw -B -q dependency:go-offline

COPY src/ src/

RUN ./mvnw -B -q -DskipTests \
      -Drevision="${REVISION}" \
      -Dbuild.commit="${BUILD_COMMIT}" \
      clean package \
 && cp target/*.jar /workspace/app.jar

# RUNTIME
FROM eclipse-temurin:21-jre-jammy AS runtime

RUN groupadd --system --gid 1001 app \
 && useradd  --system --uid 1001 --gid app --home /app --shell /usr/sbin/nologin app

WORKDIR /app
COPY --from=build --chown=app:app /workspace/app.jar /app/app.jar

USER app
EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-jar", "/app/app.jar"]