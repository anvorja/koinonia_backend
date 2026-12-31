# Build from the root of the repository: docker build -f deployment/Dockerfile .
# The jar is the same for every processor, so it is built once, without emulation.
FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace
COPY . .
RUN ./gradlew --no-daemon :app-service:bootJar -x test \
    && java -Djarmode=tools -jar applications/app-service/build/libs/koinonia_backend.jar \
        extract --layers --launcher --destination /layers

# pg_dump, for the copies that the super administrator downloads. Only copied, so no processor is emulated.
FROM postgres:17.12-alpine AS postgres

FROM gcr.io/distroless/java21-debian13:nonroot
WORKDIR /app
COPY --from=build /layers/dependencies/ ./
COPY --from=build /layers/spring-boot-loader/ ./
COPY --from=build /layers/snapshot-dependencies/ ./
COPY --from=build /layers/application/ ./
COPY --from=postgres /usr/local/bin/pg_dump /opt/postgres/bin/
COPY --from=postgres /lib/ld-musl-*.so.1 /usr/lib/
COPY --from=postgres /usr/local/lib/libpq.so.5 /usr/lib/libzstd.so.1 /usr/lib/liblz4.so.1 /usr/lib/libz.so.1 \
    /usr/lib/libcrypto.so.3 /usr/lib/libssl.so.3 /usr/lib/libgssapi_krb5.so.2 /usr/lib/libkrb5.so.3 \
    /usr/lib/libk5crypto.so.3 /usr/lib/libkrb5support.so.0 /usr/lib/libcom_err.so.2 /usr/lib/libldap.so.2 \
    /usr/lib/liblber.so.2 /usr/lib/libsasl2.so.3 /usr/lib/libkeyutils.so.1 /opt/postgres/lib/
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
# The image has no shell: the platform checks /actuator/health/readiness.
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
