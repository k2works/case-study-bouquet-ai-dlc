#!/usr/bin/env bash
# デモ用の入れ物を、この PC の中だけで動かして確かめる。通常の ./bouquet とは別で、データは入れ物を消すと消える。
# 使い方: docker/demo/local.sh up | down
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/../.."

readonly NETWORK=bouquet-demo-local
readonly DB=bouquet-demo-local-db
readonly APP=bouquet-demo-local-app
readonly IMAGE=bouquet-demo-local
readonly PORT_ON_PC="${DEMO_PORT:-8081}"

case "${1:-}" in
  up)
    docker network inspect "$NETWORK" >/dev/null 2>&1 || docker network create "$NETWORK" >/dev/null
    if ! docker container inspect "$DB" >/dev/null 2>&1; then
      password="$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')"
      docker run -d --name "$DB" --network "$NETWORK" -e POSTGRES_PASSWORD="$password" \
        -e POSTGRES_DB=bouquet postgres:18.7 >/dev/null
      echo "$password" >"/tmp/$DB.password"
      chmod 600 "/tmp/$DB.password"
    fi
    password="$(cat "/tmp/$DB.password")"
    until docker exec "$DB" pg_isready -h 127.0.0.1 -U postgres -d bouquet >/dev/null 2>&1; do sleep 1; done
    # Heroku Postgres と同じ形にする。使い手は 1 つだけで、使い手を作れず、中のデータベースの持ち主でしかない。
    docker exec -i "$DB" psql -U postgres -v ON_ERROR_STOP=1 -q <<SQL
SELECT 'CREATE ROLE demo_owner LOGIN PASSWORD ''${password}'' NOSUPERUSER NOCREATEROLE NOCREATEDB' WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'demo_owner') \\gexec
SELECT 'CREATE DATABASE demo OWNER demo_owner' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'demo') \\gexec
SQL
    ./gradlew --console=plain demoFiles
    docker build -f Dockerfile.demo -t "$IMAGE" .
    docker rm -f "$APP" >/dev/null 2>&1 || true
    # PC の中の保存場所は暗号化なし。待ち受けは、この PC の中だけに限る。
    docker run -d --name "$APP" --network "$NETWORK" -p "127.0.0.1:${PORT_ON_PC}:8080" \
      -e PORT=8080 -e DB_SSLMODE=disable \
      -e DATABASE_URL="postgres://demo_owner:${password}@${DB}:5432/demo" "$IMAGE" >/dev/null
    echo "起動しています。1 分ほどで http://127.0.0.1:${PORT_ON_PC}/login が開きます。記録は docker logs ${APP} で見ます。"
    ;;
  down)
    docker rm -f "$APP" "$DB" >/dev/null 2>&1 || true
    docker network rm "$NETWORK" >/dev/null 2>&1 || true
    rm -f "/tmp/$DB.password"
    echo "消しました。"
    ;;
  *)
    echo "使い方: docker/demo/local.sh up | down" >&2
    exit 2
    ;;
esac
