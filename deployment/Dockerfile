# Build from the root of the repository: docker build -f deployment/Dockerfile .
# The jar is the same for every processor, so it is built once, without emulation.
FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace
COPY . .
RUN ./gradlew --no-daemon :app-service:bootJar -x test \
    && java -Djarmode=tools -jar applications/app-service/build/libs/koinonia_backend.jar \
        extract --layers --launcher --destination /layers

FROM gcr.io/distroless/java21-debian12:nonroot
WORKDIR /app
COPY --from=build /layers/dependencies/ ./
COPY --from=build /layers/spring-boot-loader/ ./
COPY --from=build /layers/snapshot-dependencies/ ./
COPY --from=build /layers/application/ ./
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
# The image has no shell: the platform checks /actuator/health/readiness.
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
