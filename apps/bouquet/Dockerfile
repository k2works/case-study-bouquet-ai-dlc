# デモ環境（Heroku Container Registry）用のイメージ。架空のデータだけで動く。ふだんの開発用の Dockerfile はリポジトリの最上位にある
FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /src
COPY pom.xml checkstyle.xml ./
RUN mvn -B -ntp -q dependency:go-offline
COPY src ./src
RUN mvn -B -ntp -q package -DskipTests -Dcheckstyle.skip -Dspotless.check.skip=true -Djacoco.skip=true

FROM eclipse-temurin:25-jre AS demo
RUN useradd --system --create-home bouquet
WORKDIR /app
COPY --from=build /src/target/bouquet.jar bouquet.jar
USER bouquet
# データは dyno の中の一時の場所に作る。起動のたびに、架空のデータから作り直す
ENV BOUQUET_VAR_DIR=/tmp/bouquet-demo
# 起動の引数 demo で、架空のデータとスタッフを用意し、ログイン画面に入れておく。PORT があれば、その番号で外に開く
CMD ["java", "-Xmx300m", "-XX:+UseSerialGC", "-Xss512k", "-XX:ReservedCodeCacheSize=64m", "-XX:MaxMetaspaceSize=192m", "-jar", "bouquet.jar", "demo"]
