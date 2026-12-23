# 仕組みの入れ物。jar は ./gradlew containerFiles が先に作る。
FROM eclipse-temurin:25-jre-noble AS layers
WORKDIR /work
COPY build/libs/bouquet.jar bouquet.jar
# 部品と自分のコードを別の層に分け、版ごとに増える量を減らす。
RUN java -Djarmode=tools -jar bouquet.jar extract --destination app

FROM eclipse-temurin:25-jre-noble
WORKDIR /app
COPY --from=layers /work/app/lib lib
COPY build/classes/java/healthCheck healthcheck
COPY --from=layers /work/app/bouquet.jar bouquet.jar

# 管理者ではない使い手。./bouquet は、動かした人の番号に替えて logs/ と photos/ に書く。
USER 10001:10001

# Java の中で使うメモリは、入れ物に許した量の 40% まで。残りは、写真を広げるときなどに Java の外で使う。
# 足りなくなったら、動かし続けずに終わる。
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=40", "-XX:+ExitOnOutOfMemoryError", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-jar", "/app/bouquet.jar"]
CMD ["serve"]
