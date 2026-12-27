# デモ環境（Heroku Container Registry）用のイメージ。架空のデータだけで動く
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties *.lockfile ./
COPY gradle gradle
COPY config config
COPY src/main src/main
# 検査とテストはここでは動かさない（CI の verify が先に通っている）
# Windows で取り出した行末（CRLF）でも動くように、行末をそろえる
RUN sed -i 's/\r$//' gradlew \
 && ./gradlew --no-daemon -q bootJar -x test \
 && cp "$(ls build/libs/*.jar | grep -v plain | head -n 1)" /src/bouquet.jar

FROM eclipse-temurin:25-jre AS demo
RUN useradd --system --create-home bouquet
WORKDIR /app
COPY --from=build /src/bouquet.jar bouquet.jar
COPY docker-entrypoint.sh docker-entrypoint.sh
RUN sed -i 's/\r$//' docker-entrypoint.sh && chmod 555 docker-entrypoint.sh
USER bouquet
# demo のプロファイルで、起動のたびに架空のデータから作り直す。待ち受ける番号は、置き場所の PORT から読む
ENV SPRING_PROFILES_ACTIVE=demo
ENV JAVA_TOOL_OPTIONS="-Xmx300m -XX:+UseSerialGC -Xss512k -XX:ReservedCodeCacheSize=64m -XX:MaxMetaspaceSize=192m"
ENTRYPOINT ["/app/docker-entrypoint.sh"]
