# Base image for every stage. Keep its major in step with .java-version and
# <java.version> in pom.xml. Dependabot moves the tag here, the only image line
# it reads in this file.
FROM amazoncorretto:25.0.5-alpine3.24 AS corretto

FROM corretto AS build

WORKDIR /build

COPY mvnw pom.xml ./
COPY .mvn ./.mvn
RUN ./mvnw dependency:go-offline -B

COPY src ./src
COPY config ./config
# The integration tests need Docker for Testcontainers, which a Docker build cannot reach.
RUN ./mvnw clean package -DskipTests -B

FROM corretto AS development

WORKDIR /app

RUN apk add --no-cache curl bash

COPY --from=build /build/target/*.jar app.jar

USER nobody

EXPOSE 8092

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD curl -f http://localhost:${PORT:-8092}/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]

FROM corretto AS production

WORKDIR /app

RUN apk add --no-cache curl

COPY --from=build /build/target/*.jar app.jar

USER nobody

EXPOSE 8092

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD curl -f http://localhost:${PORT:-8092}/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
