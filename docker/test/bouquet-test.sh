#!/usr/bin/env bash
# ./bouquet のテスト（NFR4.3、NFR6.1、NFR9.1、NFR9.3、NFR14.1 から NFR14.3）。
#
# 今のコードを build/bouquet-test/ に写し、別の名前（bouquet-pure-trial）の入れ物と置き場所で動かす。
# ふだん使う bouquet-pure の入れ物、置き場所、.env、logs、backups には触らない。
# 終わったら、自分が作った入れ物、置き場所、版だけを、名前を指定して消す。
#
# 使い方: docker/test/bouquet-test.sh
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
COPY="$ROOT/build/bouquet-test"
readonly ROOT COPY
export BOUQUET_PROJECT=bouquet-pure-trial
readonly APP="$BOUQUET_PROJECT-app-1"
readonly DB="$BOUQUET_PROJECT-db-1"
readonly IMAGE="$BOUQUET_PROJECT-app"

PASSED=0
FAILED=0
OUTPUT=""
STATUS=0
HOLDER=""

# ---- 道具 ----

# 命令を動かし、番号と、標準出力とエラーを合わせた文を覚える。
run() {
  OUTPUT="$("$@" 2>&1)"
  STATUS=$?
}

bouquet() {
  run "$COPY/bouquet" "$@"
}

pass() {
  PASSED=$((PASSED + 1))
  printf '  成功: %s\n' "$1"
}

# 記録は公開されるため、仮のパスワードの行は出さない。
fail() {
  FAILED=$((FAILED + 1))
  printf '  失敗: %s\n' "$1"
  printf '    番号: %s\n' "$STATUS"
  printf '%s\n' "$OUTPUT" | grep -v '仮のパスワード:' | tail -n 25 | sed 's/^/    | /'
}

check() {
  local about="$1"
  shift
  if "$@"; then pass "$about"; else fail "$about"; fi
}

succeeded() { [ "$STATUS" -eq 0 ]; }
refused() { [ "$STATUS" -ne 0 ]; }
says() { [[ "$OUTPUT" == *"$1"* ]]; }
same() { [ "$1" = "$2" ]; }
differ() { [ "$1" != "$2" ]; }

refused_saying() { refused && says "$1"; }
succeeded_saying() { succeeded && says "$1"; }

# その番号のファイルの許し（8 進）。macOS と Linux で書き方が違う。
mode_of() { stat -c '%a' "$1" 2>/dev/null || stat -f '%Lp' "$1"; }
owner_of() { stat -c '%u' "$1" 2>/dev/null || stat -f '%u' "$1"; }

free_port() {
  python3 -c 'import socket; s = socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1])'
}

env_value() { sed -n "s/^$1=//p" "$COPY/.env"; }

use_port() {
  sed "s/^APP_PORT=.*/APP_PORT=$1/" "$COPY/.env" >"$COPY/.env.next"
  cat "$COPY/.env.next" >"$COPY/.env"
  rm "$COPY/.env.next"
}

current() { cat "$COPY/.bouquet/current" 2>/dev/null; }

get() { curl -sS --max-time 10 "http://127.0.0.1:$PORT$1"; }

is_ready() { [ "$(curl -s -o /dev/null -w '%{http_code}' --max-time 10 "http://127.0.0.1:$PORT/health/ready")" = 200 ]; }

sql() { docker exec "$DB" psql -U bouquet_owner -d bouquet -tAc "$1"; }

backups() { find "$COPY/backups" -name '*.dump' 2>/dev/null | wc -l | tr -d ' '; }

images() { docker image ls "$IMAGE" --format '{{.Tag}}' | sort; }

release_port() {
  if [ -n "$HOLDER" ]; then
    kill "$HOLDER" 2>/dev/null
    wait "$HOLDER" 2>/dev/null
    HOLDER=""
  fi
}

hold_port() {
  python3 -c '
import socket, sys, time
kind = socket.AF_INET6 if ":" in sys.argv[1] else socket.AF_INET
held = socket.socket(kind)
held.bind((sys.argv[1], int(sys.argv[2])))
held.listen()
time.sleep(600)' "$1" "$2" &
  HOLDER=$!
  local i
  for i in 1 2 3 4 5 6 7 8 9 10; do
    if lsof -nP -a -p "$HOLDER" -iTCP:"$2" -sTCP:LISTEN >/dev/null 2>&1; then return 0; fi
    sleep "0.$i"
  done
  echo "テストの準備に失敗しました。番号 $2 を押さえられません。" >&2
  exit 1
}

# 自分が作ったものだけを消す。
clean_up() {
  release_port
  local name
  for name in $(docker ps -aq --filter "label=com.docker.compose.project=$BOUQUET_PROJECT"); do
    docker rm -f "$name" >/dev/null
  done
  docker network rm "${BOUQUET_PROJECT}_default" >/dev/null 2>&1
  docker volume rm "$BOUQUET_PROJECT-db-data" >/dev/null 2>&1
  for name in $(images); do
    docker image rm "$IMAGE:$name" >/dev/null
  done
  if [ -d "$COPY" ]; then rm -r "$COPY"; fi
}

copy_sources() {
  mkdir -p "$COPY"
  (cd "$ROOT" && git ls-files -co --exclude-standard -- \
    bouquet compose.yaml Dockerfile .dockerignore .env.example docker gradle gradlew \
    build.gradle.kts settings.gradle.kts gradle.lockfile buildscript-gradle.lockfile src/main src/healthCheck |
    tar -cf - -T -) | tar -xf - -C "$COPY"
}

trap clean_up EXIT
clean_up
copy_sources

# ---- 準備の前 ----

echo "準備の前"
bouquet
check "命令がなければ、使い方を示して断る" refused_saying "使い方"
bouquet unknown
check "知らない命令を断る" refused_saying "使い方"
bouquet start
check "準備の前の起動を断り、setup を案内する" refused_saying "./bouquet setup"

# ---- 準備（NFR14.1、NFR4.2） ----

echo "準備"
bouquet setup
check "setup が終わる" succeeded
check ".env は持ち主だけが読める" same "$(mode_of "$COPY/.env")" 600
check "パスワードを無作為に作る" test "$(env_value DB_OWNER_PASSWORD | wc -c)" -ge 32
check "2 つのパスワードは違う" differ "$(env_value DB_OWNER_PASSWORD)" "$(env_value DB_APP_PASSWORD)"
check "番号の初めは 8080" same "$(env_value APP_PORT)" 8080
check "パスワードを画面に出さない" test "${OUTPUT#*"$(env_value DB_OWNER_PASSWORD)"}" = "$OUTPUT"
is_git_version() { [[ "$(current)" =~ ^[0-9a-f]{12}(-[0-9]{8}-[0-9]{6})?$ ]]; }
check "版の名前は Git の番号 12 文字" is_git_version
BEFORE="$(cat "$COPY/.env")"
bouquet setup
check "もう一度の setup は、.env を変えない" same "$BEFORE" "$(cat "$COPY/.env")"

PORT="$(free_port)"
use_port "$PORT"

# ---- 最初の管理者（F1） ----

echo "管理者"
bouquet create-admin sato 佐藤
check "最初の管理者を作り、仮のパスワードを示す" succeeded_saying "仮のパスワード: "
bouquet create-admin suzuki 鈴木
check "2 人目は断る" refused_saying "管理者がすでにいる"
bouquet reset-admin-password sato
check "仮のパスワードを出し直す" succeeded_saying "仮のパスワード: "
bouquet reset-admin-password
check "担当者 ID がなければ断る" refused_saying "使い方"

# ---- 番号が使われているとき（Q2、NFR6.1） ----

echo "番号の重なり"
for address in 127.0.0.1 ::1; do
  hold_port "$address" "$PORT"
  bouquet start
  check "$address で使われている番号では起動せず、変え方を示す" refused_saying "APP_PORT"
  check "使っているものの名前を示す" says "ython"
  check "別の仕組みは止めない" kill -0 "$HOLDER"
  release_port
done

# ---- 起動（NFR6.1、NFR14.1） ----

echo "起動"
bouquet start
check "起動し、開く場所を示す" succeeded_saying "http://localhost:$PORT"
check "動いているかの確かめに成功する" is_ready
check "画面は 127.0.0.1 だけで待つ" same "$(docker port "$APP")" "8080/tcp -> 127.0.0.1:$PORT"
check "保存場所は公開しない" same "$(docker port "$DB")" ""
check "管理者ではない使い手で動く" same "$(docker exec "$APP" id -u)" "$(id -u)"
run docker exec "$APP" touch /app/x
check "仕組みの入れ物には書けない" refused
APP_ENV="$(docker inspect --format '{{range .Config.Env}}{{println .}}{{end}}' "$APP")"
check "画面の仕組みに、表の持ち主のパスワードを渡さない" test "${APP_ENV#*"$(env_value DB_OWNER_PASSWORD)"}" = "$APP_ENV"
check "メモリは 1 GB まで" same "$(docker inspect --format '{{.HostConfig.Memory}}' "$APP" "$DB" | sort -u)" 1073741824
check "動作の記録を logs/ に、自分の番号で書く" same "$(owner_of "$(find "$COPY/logs" -name '*.json' | head -n 1)")" "$(id -u)"
run get /login
check "ログインの画面が開く" says "業務用ログイン"
check "確認用の日付の帯は出ない" test "${OUTPUT#*確認用の日付}" = "$OUTPUT"
bouquet status
check "版と状態を示す" succeeded_saying "$(current)"
bouquet start
check "動いている間の start は、そのまま場所を示す" succeeded_saying "http://localhost:$PORT"

# ---- 確認用のデータ（F10） ----

echo "確認用のデータ"
bouquet check-data add BA001
check "ない単品を断る" refused_saying "単品が見つかりません"
sql "INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at) VALUES ('S1', '花の市場', '03', 'sato', now());
     INSERT INTO item (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit, updated_by, updated_at)
     VALUES ('BA001', 'バラ 赤', 'S1', 3, 2, 100, 'sato', now())" >/dev/null
bouquet check-data add BA001 --from 2026-04-01
check "基準の日を指定して入れる" succeeded_saying "確認用のデータを入れました"
bouquet check-data add BA001 --from 4/1
check "正しくない日付を断る" refused_saying "2026-04-01 の形"
bouquet check-data remove BA001
check "確認用のデータを消す" succeeded_saying "確認用のデータを消しました"
bouquet check-data add BA001
LOTS="$(sql 'SELECT count(*) FROM stock_lot')"
check "止める前の、確認用の入荷分がある" test "$LOTS" -gt 0

# 仮のパスワードで入り、ログインの値を覚える。
bouquet reset-admin-password sato
TEMPORARY="$(printf '%s\n' "$OUTPUT" | sed -n 's/^仮のパスワード: //p')"
visit() { curl -sS --max-time 10 --cookie "$COPY/cookies" --cookie-jar "$COPY/cookies" "$@"; }
CSRF="$(visit "http://127.0.0.1:$PORT/login" | sed -n 's/.*name="_csrf"[^>]*value="\([^"]*\)".*/\1/p' | head -n 1)"
run visit --output /dev/null --write-out '%{redirect_url}' --data-urlencode "_csrf=$CSRF" \
  --data-urlencode "staffId=sato" --data-urlencode "password=$TEMPORARY" "http://127.0.0.1:$PORT/login"
check "仮のパスワードで入り、決め直しに進む" says "/password"

# ---- 止める、確認用の日付（BR5.9、NFR9.1） ----

echo "止める、確認用の日付"
bouquet stop
check "止める" succeeded
check "入れ物が動いていない" same "$(docker ps -q --filter "name=$BOUQUET_PROJECT-")" ""
bouquet status
check "止まっていることを示し、0 でない番号で終わる" refused_saying "止まっています"
bouquet start --date 2026-13-01
check "ない日付では起動しない" refused_saying "2026-04-01 の形"
bouquet start --date 2026-04-01
check "確認用の日付で起動する" succeeded
run get /login
check "確認用の日付を画面に示す" says "今日は 4月1日（水）です"
check "止めてもデータは残る" same "$(sql 'SELECT count(*) FROM item')" 1
check "止めても確認用のデータは残る" same "$(sql 'SELECT count(*) FROM stock_lot')" "$LOTS"
run visit "http://127.0.0.1:$PORT/password"
check "止めてもログインは続く" says "新しいパスワードを決めてください"

# ---- 版を上げる、戻す（NFR14.2、NFR9.3） ----

echo "版を上げる、戻す"
FIRST="$(current)"
BOUQUET_VERSION=second bouquet upgrade
check "表の変更がない版に上げる" succeeded
check "表の変更がなければ、写しを取らない" same "$(backups)" 0
check "今の版が変わる" same "$(current)" second

cat >"$COPY/src/main/resources/db/migration/V900__trial.sql" <<'SQL'
-- 上げ戻しを確かめるための、試しの変更。build/ の下の写しにだけある。
ALTER TABLE item ADD COLUMN trial text NOT NULL DEFAULT '';
SQL
BOUQUET_VERSION=third bouquet upgrade
check "表の変更がある版に上げる" succeeded
check "先に写しを取る" same "$(backups)" 1
check "写しは持ち主だけが読める" same "$(mode_of "$(find "$COPY/backups" -name '*.dump')")" 600
check "新しい列がある" same "$(sql "SELECT count(*) FROM information_schema.columns WHERE column_name = 'trial'")" 1

bouquet rollback second
check "前の版に戻す" succeeded
check "今の版が戻る" same "$(current)" second
check "前の版が、新しい表のまま動く" is_ready
check "動いているのは前の版" same "$(docker inspect --format '{{.Config.Image}}' "$APP")" "$IMAGE:second"
check "戻してもデータは残る" same "$(sql 'SELECT count(*) FROM item')" 1
bouquet rollback nothing
check "ない版には戻さず、ある版を示す" refused_saying third

cat >"$COPY/src/main/resources/db/migration/V901__broken.sql" <<'SQL'
-- 失敗する変更。前の版で起動し直すことを確かめる。
SELECT 1 / 0;
SQL
BOUQUET_VERSION=broken bouquet upgrade
check "表の変更に失敗したら、失敗を示す" refused_saying "前の版"
check "前の版で動いている" is_ready
check "今の版は変わらない" same "$(current)" second
check "起動できなかった版は残さない" test -z "$(docker image ls -q "$IMAGE:broken")"
check "データは残る" same "$(sql 'SELECT count(*) FROM item')" 1
rm "$COPY/src/main/resources/db/migration/V901__broken.sql"

BOUQUET_VERSION=fourth bouquet upgrade
check "直した版に上げる" succeeded
check "残す版は新しいものから 3 個" same "$(images | tr '\n' ' ')" "fourth second third "
check "初めの版は消えている" test -z "$(docker image ls -q "$IMAGE:$FIRST")"

# ---- 表まで戻す（docs/operations.md の手順） ----

echo "表まで戻す"
docker stop "$APP" >/dev/null
sql "UPDATE item SET name = '壊れた名前'" >/dev/null
run docker exec -i "$DB" pg_restore --username=bouquet_owner --dbname=postgres \
  --clean --create --exit-on-error <"$(find "$COPY/backups" -name '*.dump' | sort | head -n 1)"
check "写しを入れる" succeeded
bouquet rollback second
check "写しを取ったときの版で起動する" succeeded
check "足した列がない、前の表に戻る" same "$(sql "SELECT count(*) FROM information_schema.columns WHERE column_name = 'trial'")" 0
check "写しのときのデータに戻る" same "$(sql 'SELECT name FROM item')" "バラ 赤"
check "戻した表で、確かめに成功する" is_ready
bouquet check-data add BA001
check "ふだんの使い手の許しも戻る" succeeded
run get /login
check "戻した後もログインの画面が開く" says "業務用ログイン"

# ---- 終わり ----

bouquet stop
echo "./bouquet のテスト: 成功 ${PASSED}、失敗 ${FAILED}"
[ "$FAILED" -eq 0 ]
