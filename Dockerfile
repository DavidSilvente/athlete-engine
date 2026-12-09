# Build stage: the JDK matches the Gradle toolchain (Java 25), so no toolchain download.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY . .
RUN ./gradlew :app:bootJar --no-daemon \
 && java -Djarmode=tools -jar app/build/libs/athlete-engine.jar extract --layers --launcher --destination /extracted

# Runtime stage: JRE only, non-root, Spring Boot layers ordered from least to most volatile.
FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 athlete
USER athlete
WORKDIR /app
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
EXPOSE 8080
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
