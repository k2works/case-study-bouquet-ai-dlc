# 仕組みの入れ物。jar は ./gradlew containerFiles が先に作る。
FROM eclipse-temurin:25-jre-noble AS layers
WORKDIR /work
COPY build/libs/bouquet.jar bouquet.jar
# 部品と自分のコードを別の層に分け、版ごとに増える量を減らす。
RUN java -Djarmode=tools -jar bouquet.jar extract --destination app

FROM eclipse-temurin:25-jre-noble

# 控えを取る道具（pg_dump、pg_restore）。保存場所と同じ版 18 を、PostgreSQL の配布元から入れる。
# 署名の鍵は、指紋を照合してから固定する（要レビュー確認: 指紋は配布元の公開情報と人が照らす）。
# 入れ終わったら、道具を入れるための curl と gnupg、apt の一覧を消す。
RUN set -eux; \
    apt-get update; \
    apt-get install -y --no-install-recommends ca-certificates curl gnupg; \
    curl -fsSL --retry 3 -o /tmp/pgdg.asc https://www.postgresql.org/media/keys/ACCC4CF8.asc; \
    gpg --show-keys --with-colons /tmp/pgdg.asc | awk -F: '$1 == "fpr" { print $10; exit }' | grep -qx 'B97B0AFCAA1A47F044F244A07FCC7D46ACCC4CF8'; \
    gpg --dearmor --output /usr/share/keyrings/pgdg.gpg /tmp/pgdg.asc; \
    echo "deb [signed-by=/usr/share/keyrings/pgdg.gpg] https://apt.postgresql.org/pub/repos/apt noble-pgdg main" > /etc/apt/sources.list.d/pgdg.list; \
    apt-get update; \
    apt-get install -y --no-install-recommends postgresql-client-18; \
    pg_dump --version | grep -q '^pg_dump (PostgreSQL) 18'; \
    pg_restore --version | grep -q '^pg_restore (PostgreSQL) 18'; \
    apt-get purge -y --auto-remove curl gnupg; \
    rm -rf /var/lib/apt/lists/* /tmp/pgdg.asc

# どの命令を持つ版か。./bouquet が、版の名前や Git の番号ではなく、この印で見分ける。
LABEL bouquet.commands="u8"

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
