FROM amazoncorretto:25-alpine AS build

WORKDIR /build

RUN apk add --no-cache maven

COPY pom.xml .
RUN mvn dependency:go-offline -B

COPY src ./src
# The integration tests need Docker for Testcontainers, which a Docker build cannot reach.
RUN mvn clean package -DskipTests -B

FROM amazoncorretto:25-alpine AS development

WORKDIR /app

RUN apk add --no-cache curl bash

COPY --from=build /build/target/*.jar app.jar

USER nobody

EXPOSE 8092

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD curl -f http://localhost:${PORT:-8092}/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]

FROM amazoncorretto:25-alpine AS production

WORKDIR /app

RUN apk add --no-cache curl

COPY --from=build /build/target/*.jar app.jar

USER nobody

EXPOSE 8092

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD curl -f http://localhost:${PORT:-8092}/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
