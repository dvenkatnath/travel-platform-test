# syntax=docker/dockerfile:1.7
# Builds every Spring Boot service from source once, then one small runtime image per service.
# Build from the repo root: docker build -f infra/server/java.Dockerfile --target booking .

FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon --quiet bootJar -x test \
 && mkdir /out \
 && for m in tenant-config supplier-gateway srp-decision booking payments loyalty; do \
      cp "$(find services -path "*/$m/build/libs/*" -name "$m-*.jar" ! -name '*-sources.jar' ! -name '*-plain.jar' | head -n 1)" "/out/$m.jar"; \
    done

FROM eclipse-temurin:21-jre AS runtime
RUN useradd --system --uid 10001 app
WORKDIR /app
USER app
# Each container gets a memory limit in compose; the heap follows it.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

FROM runtime AS tenant-config
COPY --from=build /out/tenant-config.jar /app/app.jar

FROM runtime AS supplier-gateway
COPY --from=build /out/supplier-gateway.jar /app/app.jar

FROM runtime AS srp-decision
COPY --from=build /out/srp-decision.jar /app/app.jar

FROM runtime AS booking
COPY --from=build /out/booking.jar /app/app.jar

FROM runtime AS payments
COPY --from=build /out/payments.jar /app/app.jar

FROM runtime AS loyalty
COPY --from=build /out/loyalty.jar /app/app.jar
