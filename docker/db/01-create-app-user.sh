#!/bin/bash
# 保存場所の最初の起動のときだけ動き、ふだん使う使い手 bouquet_app を作る。
# 表ごとの権限は、表を作る変更（db/migration）の中で与える。
set -euo pipefail

if [ -z "${DB_APP_PASSWORD:-}" ]; then
  echo "DB_APP_PASSWORD がありません。" >&2
  exit 1
fi

# 値は psql の変数として渡し、文をつないで作らない。
psql --set=ON_ERROR_STOP=1 --username="$POSTGRES_USER" --dbname="$POSTGRES_DB" \
  --set=app_password="$DB_APP_PASSWORD" --set=database="$POSTGRES_DB" <<'SQL'
CREATE ROLE bouquet_app LOGIN PASSWORD :'app_password'
  NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION;
REVOKE ALL ON DATABASE :"database" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"database" TO bouquet_app;
GRANT USAGE ON SCHEMA public TO bouquet_app;
SQL
