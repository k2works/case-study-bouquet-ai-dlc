# build: 実行可能 jar と、デモ用の依存（H2）を作る
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew --no-daemon dependencies > /dev/null 2>&1 || true
COPY src src
RUN ./gradlew --no-daemon bootJar copyDemoLibs -x test

# runtime: 本番の成果物。H2 を含まない
FROM eclipse-temurin:25-jre AS runtime
WORKDIR /app
COPY --from=build /workspace/build/libs/*.jar app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# demo: runtime に H2 を足す（Heroku のデモ環境。SPRING_PROFILES_ACTIVE=dev）
FROM runtime AS demo
COPY --from=build /workspace/build/demo-lib /app/demo-lib
ENTRYPOINT ["java", "-Dloader.path=/app/demo-lib", "-cp", "/app/app.jar", "org.springframework.boot.loader.launch.PropertiesLauncher"]
