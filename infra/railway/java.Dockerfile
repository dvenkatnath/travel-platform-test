# Railway: one Spring Boot service per Railway service. The service's SERVICE variable picks which
# one (tenant-config, supplier-gateway, srp-decision, booking, payments, loyalty); Railway passes
# service variables to the build as build arguments.
# Uses the Gradle wrapper jar directly, so it builds whether or not the gradlew script is present.
FROM eclipse-temurin:21-jdk AS build
ARG SERVICE
WORKDIR /src
COPY . .
RUN test -n "$SERVICE" || (echo "Set the SERVICE variable" && exit 1); \
    java -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain \
      --no-daemon --quiet ":${SERVICE}:bootJar" -x test \
 && cp "$(find services -path "*/${SERVICE}/build/libs/*" -name "${SERVICE}-*.jar" ! -name '*-sources.jar' ! -name '*-plain.jar' | head -n 1)" /app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app
WORKDIR /app
COPY --from=build /app.jar /app/app.jar
COPY infra/railway/tenants.yaml /config/tenants.yaml
USER app
# Bind on IPv4 and IPv6 so Railway's private network reaches the service either way.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError -Djava.net.preferIPv4Stack=false"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
