#!/usr/bin/env bash
# ./bouquet のテスト（NFR3.11、NFR4.3、NFR6.1、NFR9.1、NFR9.3、NFR9.4、NFR9.8、NFR14.1 から NFR14.5）。
#
# 今のコードを build/bouquet-test/ に写し、別の名前（bouquet-pure-trial）の入れ物と置き場所で動かす。
# ふだん使う bouquet-pure の入れ物、置き場所、.env、logs、backups、photos には触らない。
# 後半は、Unit ① の版を Git の履歴から取り出して作り、今の版に上げ、戻し、もう一度上げる。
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
# Unit ① を終えたときのコード。
readonly UNIT1=507e37f
# Unit ② を終えたときのコード。
readonly UNIT2=5e7b334
# 試しの担当者のパスワード。この試しの中だけで使い、終わると消える。
readonly PASSPHRASE="試しの 合言葉 2026 花"

PASSED=0
FAILED=0
OUTPUT=""
STATUS=0
HOLDER=""
WATCHER=""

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

# 覚えた Cookie を使って開く。ブラウザの代わり。
visit() { curl -sS --max-time 60 --cookie "$COPY/cookies" --cookie-jar "$COPY/cookies" "$@"; }

# 画面のフォームが持つ、見えない値。
hidden() {
  visit "http://127.0.0.1:$PORT$1" | sed -n "s/.*name=\"$2\"[^>]*value=\"\([^\"]*\)\".*/\1/p" | head -n 1
}

# フォームを送る。答えの番号と進む先を OUTPUT に、画面を answer に残す。
send() {
  local path="$1"
  shift
  run visit --output "$COPY/answer" --write-out '%{http_code} %{redirect_url}' "$@" "http://127.0.0.1:$PORT$path"
}

# 写真のあるフォームとして、商品 HT001 を保存する。
save_product_with_photo() {
  local edit=/basic-info/products/HT001/edit
  send "$edit" --form-string "_csrf=$(hidden "$edit" _csrf)" --form-string "version=$(hidden "$edit" version)" \
    --form-string "readPhoto=$(hidden "$edit" readPhoto)" --form-string "name=春のブーケ" \
    --form-string "description=" --form-string "priceIncludingTax=3300" --form-string "recipeItem=BA001" \
    --form-string "recipeQuantity=4" --form-string "photoDescription=赤い花束" --form "photo=@$1;type=$2"
}

# 商品の一覧に出ている、写真の番号。
photo_in_list() {
  visit "http://127.0.0.1:$PORT/basic-info/products?stopped=true" |
    sed -n 's|.*/product-photos/\([0-9a-f]*\)/small.*|\1|p' | head -n 1
}

# 写真の、答えの番号と大きさ。
photo_answer() {
  visit --output /dev/null --write-out '%{http_code} %{content_type} %{size_download}' \
    "http://127.0.0.1:$PORT/product-photos/$1"
}

# 待ち受けの確かめを続ける。成功は「.」、失敗は「x」を残す。
watch_health() {
  : >"$COPY/health"
  while :; do
    if is_ready; then printf . >>"$COPY/health"; else printf x >>"$COPY/health"; fi
    sleep 0.2
  done
}

stop_watching() {
  if [ -n "$WATCHER" ]; then
    kill "$WATCHER" 2>/dev/null
    wait "$WATCHER" 2>/dev/null
    WATCHER=""
  fi
}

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
  stop_watching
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
check "写真の置き場所は、持ち主だけが読み書きできる" same "$(mode_of "$COPY/photos" 2>&1)" 700
check "写真の置き場所を、自分の番号で作る" same "$(owner_of "$COPY/photos" 2>&1)" "$(id -u)"
run git -C "$ROOT" check-ignore photos/0.jpg
check "写真を Git に入れない" succeeded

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
check "画面の仕組みのメモリは 1.5 GB まで" same "$(docker inspect --format '{{.HostConfig.Memory}}' "$APP")" 1610612736
check "保存場所のメモリは 1 GB まで" same "$(docker inspect --format '{{.HostConfig.Memory}}' "$DB")" 1073741824
check "受け取り中の場所は 64 MB まで" same "$(docker exec "$APP" df -k /tmp | awk 'NR == 2 { print $2 }')" 65536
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
send /login --data-urlencode "_csrf=$(hidden /login _csrf)" \
  --data-urlencode "staffId=sato" --data-urlencode "password=$TEMPORARY"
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
# 写しの一覧の終わりが遅れて届くことがある。途中で読むのをやめると、正しい写しを失敗と見てしまう。
mkdir "$COPY/slow"
cat >"$COPY/slow/docker" <<'SH'
#!/usr/bin/env bash
# 写しの一覧だけ、終わりの行を遅らせる docker。
case "$*" in
  *"pg_restore --list"*)
    "$REAL_DOCKER" "$@" || exit
    sleep 1
    echo "; 一覧の終わり"
    ;;
  *) exec "$REAL_DOCKER" "$@" ;;
esac
SH
chmod +x "$COPY/slow/docker"
BOUQUET_VERSION=third run env "REAL_DOCKER=$(command -v docker)" "PATH=$COPY/slow:$PATH" "$COPY/bouquet" upgrade
check "表の変更がある版に上げる" succeeded
check "一覧の終わりが遅れて届いても、先に写しを取る" same "$(backups)" 1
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

bouquet stop

# ---- Unit ① の版から上げる（NFR9.8、NFR14.4） ----

echo "Unit ① の版"
clean_up
mkdir -p "$COPY"
git -C "$ROOT" archive "$UNIT1" bouquet compose.yaml Dockerfile .dockerignore .env.example docker gradle gradlew \
  build.gradle.kts settings.gradle.kts gradle.lockfile buildscript-gradle.lockfile src/main src/healthCheck |
  tar -xf - -C "$COPY"
BOUQUET_VERSION=unit1 bouquet setup
check "Unit ① の版を用意する" succeeded
use_port "$PORT"
bouquet create-admin sato 佐藤
TEMPORARY="$(printf '%s\n' "$OUTPUT" | sed -n 's/^仮のパスワード: //p')"
bouquet start
check "Unit ① の版で起動する" succeeded
send /login --data-urlencode "_csrf=$(hidden /login _csrf)" \
  --data-urlencode "staffId=sato" --data-urlencode "password=$TEMPORARY"
send /password --data-urlencode "_csrf=$(hidden /password _csrf)" \
  --data-urlencode "newPassword=$PASSPHRASE" --data-urlencode "newPasswordAgain=$PASSPHRASE"
check "パスワードを決めて入る" says "303 "
sql "INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at) VALUES ('S1', '花の市場', '03', 'sato', now());
     INSERT INTO item (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit, updated_by, updated_at)
     VALUES ('BA001', 'バラ 赤', 'S1', 3, 2, 100, 'sato', now())" >/dev/null
send /basic-info/products/new --data-urlencode "_csrf=$(hidden /basic-info/products/new _csrf)" \
  --data-urlencode "productCode=HT001" --data-urlencode "name=春のブーケ" --data-urlencode "description=" \
  --data-urlencode "priceIncludingTax=3300" --data-urlencode "recipeItem=BA001" --data-urlencode "recipeQuantity=4"
check "Unit ① の版で商品を登録する" says "saved=registered"

echo "今の版に上げる"
rm -r "$COPY/src" "$COPY/docker"
copy_sources
BOUQUET_VERSION=unit2 bouquet upgrade
check "Unit ① の版から上げる" succeeded
check "表が変わるため、先に写しを取る" same "$(backups)" 1
run visit "http://127.0.0.1:$PORT/basic-info/products"
check "ログインが続き、登録した商品が一覧に出る" says "春のブーケ"
bouquet stop

# ---- 上限の大きさの写真（NFR3.11、NFR9.4） ----

echo "上限の大きさの写真"
bouquet start
check "写真を送る前に起動し直す" succeeded
STARTED="$(docker inspect --format '{{.State.StartedAt}}' "$APP")"
watch_health &
WATCHER=$!
for kind in jpeg png; do
  run java "$ROOT/docker/test/BigPhoto.java" "$kind" "$COPY/big.$kind"
  check "5,000 万画素の $kind を作る" succeeded
  BEGUN=$SECONDS
  save_product_with_photo "$COPY/big.$kind" "image/$kind"
  check "5,000 万画素の $kind を保存する" says "saved=changed"
  echo "  $kind の保存にかかった時間: およそ $((SECONDS - BEGUN)) 秒"
done
stop_watching
check "写真を保存する間も、待ち受けの確かめに成功し続ける" test -z "$(tr -d . <"$COPY/health")"
check "待ち受けの確かめを、何回も行った" test "$(wc -c <"$COPY/health")" -ge 10
check "仕組みは終わっていない" same "$(docker inspect --format '{{.State.StartedAt}}' "$APP")" "$STARTED"
check "メモリ不足で止められた処理がない" same \
  "$(docker exec "$APP" sed -n 's/^oom_kill //p' /sys/fs/cgroup/memory.events)" 0
echo "  使ったメモリの最大: $(($(docker exec "$APP" cat /sys/fs/cgroup/memory.peak) / 1048576)) MB（許した量は 1,536 MB）"
PHOTO="$(photo_in_list)"
check "一覧に写真が出る" test -n "$PHOTO"
SEEN="$(photo_answer "$PHOTO")"
OUTPUT="$SEEN"
check "写真が見える" says "200 image/"
check "写真のファイルを、自分の番号で書く" same "$(owner_of "$(find "$COPY/photos" -name "$PHOTO.*")")" "$(id -u)"
bouquet stop
bouquet start
check "入れ物を作り直しても、同じ写真が見える" same "$(photo_answer "$PHOTO")" "$SEEN"

# ---- 戻して、もう一度上げる（NFR9.8、NFR14.4） ----

echo "Unit ① の版に戻し、もう一度上げる"
send /staff-members/new --data-urlencode "_csrf=$(hidden /staff-members/new _csrf)" \
  --data-urlencode "staffId=tanaka" --data-urlencode "name=田中"
TANAKA="$(sed -n 's/.*data-testid="temporary-password">\([^<]*\)<.*/\1/p' "$COPY/answer")"
check "担当者を登録し、仮のパスワードを受け取る" test -n "$TANAKA"
send /staff-members/tanaka/stop --data-urlencode "_csrf=$(hidden /staff-members/tanaka/stop _csrf)" \
  --data-urlencode "version=$(hidden /staff-members/tanaka/stop version)"
check "担当者を停止する" says "saved=stopped"
send /basic-info/items/BA001/stop --data-urlencode "_csrf=$(hidden /basic-info/items/BA001/stop _csrf)" \
  --data-urlencode "version=$(hidden /basic-info/items/BA001/stop version)"
check "単品を停止する" says "saved=stopped"

bouquet rollback unit1
check "Unit ① の版に戻す" succeeded
run visit "http://127.0.0.1:$PORT/basic-info/items"
check "戻した版の一覧に、停止した単品も出る" says "バラ 赤"
mv "$COPY/cookies" "$COPY/cookies-sato"
send /login --data-urlencode "_csrf=$(hidden /login _csrf)" \
  --data-urlencode "staffId=tanaka" --data-urlencode "password=$TANAKA"
check "停止した担当者は、戻した版でも入れない" test "${OUTPUT#303}" = "$OUTPUT"
mv "$COPY/cookies-sato" "$COPY/cookies"
EDIT=/basic-info/products/HT001/edit
send "$EDIT" --data-urlencode "_csrf=$(hidden "$EDIT" _csrf)" --data-urlencode "version=$(hidden "$EDIT" version)" \
  --data-urlencode "name=夏のブーケ" --data-urlencode "description=" --data-urlencode "priceIncludingTax=3500" \
  --data-urlencode "recipeItem=BA001" --data-urlencode "recipeQuantity=5"
check "戻した版で、写真のある商品を直す" says "saved=changed"

BOUQUET_VERSION=again bouquet upgrade
check "もう一度上げる" succeeded
check "表はもう変わっているため、写しを増やさない" same "$(backups)" 1
run visit "http://127.0.0.1:$PORT/basic-info/products"
check "戻した間に直した値が残る" says "夏のブーケ"
check "写真が残っている" same "$(photo_in_list)" "$PHOTO"
check "写真がもう一度見える" same "$(photo_answer "$PHOTO")" "$SEEN"
check "単品は停止したままである" says "停止中の単品 BA001 を使うため、注文できません。"

# ---- Unit ② の版から Unit ③ に上げる（NFR14.6、NFR9.9） ----

echo "Unit ② の版"
clean_up
mkdir -p "$COPY"
git -C "$ROOT" archive "$UNIT2" bouquet compose.yaml Dockerfile .dockerignore .env.example docker gradle gradlew \
  build.gradle.kts settings.gradle.kts gradle.lockfile buildscript-gradle.lockfile src/main src/healthCheck |
  tar -xf - -C "$COPY"
BOUQUET_VERSION=unit2base bouquet setup
check "Unit ② の版を用意する" succeeded
use_port "$PORT"
bouquet create-admin sato 佐藤
TEMPORARY="$(printf '%s\n' "$OUTPUT" | sed -n 's/^仮のパスワード: //p')"
bouquet start
check "Unit ② の版で起動する" succeeded
send /login --data-urlencode "_csrf=$(hidden /login _csrf)" \
  --data-urlencode "staffId=sato" --data-urlencode "password=$TEMPORARY"
send /password --data-urlencode "_csrf=$(hidden /password _csrf)" \
  --data-urlencode "newPassword=$PASSPHRASE" --data-urlencode "newPasswordAgain=$PASSPHRASE"
check "パスワードを決めて入る" says "303 "
sql "INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at) VALUES ('S1', '花の市場', '03', 'sato', now());
     INSERT INTO item (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit, updated_by, updated_at)
     VALUES ('BA001', 'バラ 赤', 'S1', 3, 2, 100, 'sato', now());
     INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity, remaining_quantity, origin, purchase_number)
     VALUES ('LOT1', 'BA001', current_date - 5, current_date - 2, 100, 100, 'purchase', 'P-1');
     INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after, business_date, staff_id, recorded_at)
     VALUES ('CH1', 'LOT1', 'received', 100, 0, 100, current_date - 5, 'sato', now())" >/dev/null
check "Unit ② の版の表に、入荷分を入れる" same "$(sql 'SELECT count(*) FROM stock_lot')" 1

echo "Unit ③ に上げる"
rm -r "$COPY/src" "$COPY/docker"
copy_sources
BOUQUET_VERSION=unit3 bouquet upgrade
check "Unit ② の版から上げる" succeeded
check "表が変わるため、先に写しを取る" same "$(backups)" 1
check "送信の印の列が増える" same \
  "$(sql "SELECT count(*) FROM information_schema.columns WHERE table_name = 'stock_change' AND column_name = 'submission_key'")" 1
run visit "http://127.0.0.1:$PORT/items/BA001/forecast"
check "在庫予定が表示される" says "バラ 赤"
DISPOSE="/lots/LOT1/dispose?quantity=30"
send "/lots/LOT1/dispose" --data-urlencode "_csrf=$(hidden "$DISPOSE" _csrf)" \
  --data-urlencode "quantity=30" --data-urlencode "version=$(hidden "$DISPOSE" version)" \
  --data-urlencode "key=$(hidden "$DISPOSE" key)"
check "廃棄を記録する" says "saved=disposed"
CORRECT="/lots/LOT1/correction"
send "$CORRECT" --data-urlencode "_csrf=$(hidden "$CORRECT" _csrf)" \
  --data-urlencode "quantity=60" --data-urlencode "reason=miscounted" \
  --data-urlencode "version=$(hidden "$CORRECT" version)" --data-urlencode "key=$(hidden "$CORRECT" key)"
check "在庫数を修正する" says "saved=corrected"
check "残りは増減の合計と合う" same \
  "$(sql "SELECT remaining_quantity - (SELECT sum(quantity) FROM stock_change WHERE lot_id = 'LOT1') FROM stock_lot WHERE lot_id = 'LOT1'")" 0
check "廃棄と修正の増減が残る" same "$(sql "SELECT count(*) FROM stock_change WHERE kind IN ('disposed', 'miscounted')")" 2

mkdir -p "$COPY/backups"
(umask 077; docker exec "$DB" pg_dump --username=bouquet_owner --format=custom bouquet >"$COPY/backups/manual-trial.dump")
check "今の状態の写しを手で取る" test -s "$COPY/backups/manual-trial.dump"

bouquet rollback unit2base
check "Unit ② の版に戻す" succeeded
check "戻した版が、新しい表のままで起動する" is_ready
run visit "http://127.0.0.1:$PORT/items/BA001/forecast"
check "廃棄と修正の行がある状態でも、在庫予定が表示される" says "バラ 赤"
check "戻してもデータは残る" same "$(sql "SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'LOT1'")" 60

BOUQUET_VERSION=unit3again bouquet upgrade
check "もう一度上げる" succeeded
check "表はもう変わっているため、写しを増やさない" same "$(backups)" 2
check "戻した間も、残りは増減の合計と合う" same \
  "$(sql "SELECT remaining_quantity - (SELECT sum(quantity) FROM stock_change WHERE lot_id = 'LOT1') FROM stock_lot WHERE lot_id = 'LOT1'")" 0

docker stop "$APP" >/dev/null
sql "UPDATE stock_lot SET remaining_quantity = 1" >/dev/null
run docker exec -i "$DB" pg_restore --username=bouquet_owner --dbname=postgres \
  --clean --create --exit-on-error <"$COPY/backups/manual-trial.dump"
check "手で取った写しを入れる" succeeded
bouquet rollback unit3
check "写しを取ったときの版で起動する" succeeded
check "写しの後も、残りは増減の合計と合う" same \
  "$(sql "SELECT remaining_quantity - (SELECT sum(quantity) FROM stock_change WHERE lot_id = 'LOT1') FROM stock_lot WHERE lot_id = 'LOT1'")" 0
check "写しの後も、残りは 60 本" same "$(sql "SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'LOT1'")" 60

# ---- 終わり ----

bouquet stop
echo "./bouquet のテスト: 成功 ${PASSED}、失敗 ${FAILED}"
[ "$FAILED" -eq 0 ]
