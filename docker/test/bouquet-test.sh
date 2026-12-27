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
# Unit ③ を終えたときのコード。
readonly UNIT3=bf35954
# Unit ④ を終えたときのコード。
readonly UNIT4=f76d31b
# Unit ⑤ を終えたときのコード。
readonly UNIT5=4630030
# Unit ⑥ を終えたときのコード。
readonly UNIT6=c5589d8
# Unit ⑦ を終えたときのコード。
readonly UNIT7=514fba7
# 試しの担当者のパスワード。この試しの中だけで使い、終わると消える。
readonly PASSPHRASE="試しの 合言葉 2026 花"
# 試しの得意先のパスワードとメールアドレス。画面と記録には出さない。
readonly SHOP_PASSPHRASE="試しの お客の 合言葉 2026 花"
readonly SHOP_EMAIL="trial-customer@example.com"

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

# 得意先の画面の道具。担当者の Cookie と混ぜないため、別の Cookie 入れを使う。
shop_visit() { curl -sS --max-time 60 --cookie "$COPY/customer-cookies" --cookie-jar "$COPY/customer-cookies" "$@"; }

shop_hidden() {
  shop_visit "http://127.0.0.1:$PORT$1" | sed -n "s/.*name=\"$2\"[^>]*value=\"\([^\"]*\)\".*/\1/p" | head -n 1
}

shop_send() {
  local path="$1"
  shift
  run shop_visit --output "$COPY/answer" --write-out '%{http_code} %{redirect_url}' "$@" "http://127.0.0.1:$PORT$path"
}

# 直前の答えの画面にある、見えない値。
answer_hidden() { sed -n "s/.*name=\"$1\"[^>]*value=\"\([^\"]*\)\".*/\1/p" "$COPY/answer" | head -n 1; }

# 得意先として、HT001 を選び、確かめの画面を経て確定する。1 つめは届け日。答えの番号と進む先を OUTPUT に残す。
shop_place_order() {
  local csrf
  csrf="$(shop_hidden /shop/order _csrf)"
  shop_send /shop/order/review --data-urlencode "_csrf=$csrf" --data-urlencode "productCode=HT001" \
    --data-urlencode "deliveryDate=$1" --data-urlencode "recipientName=届け先 花子" \
    --data-urlencode "recipientAddress=東京都千代田区 1-1" --data-urlencode "recipientPhone=0312345678" \
    --data-urlencode "senderName=贈り主 太郎" --data-urlencode "message=おめでとう"
  SUBMISSION="$(answer_hidden submissionKey)"
  shop_send /shop/order --data-urlencode "_csrf=$(answer_hidden _csrf)" \
    --data-urlencode "submissionKey=$SUBMISSION" --data-urlencode "productCode=HT001" \
    --data-urlencode "deliveryDate=$1" --data-urlencode "recipientName=届け先 花子" \
    --data-urlencode "recipientAddress=東京都千代田区 1-1" --data-urlencode "recipientPhone=0312345678" \
    --data-urlencode "senderName=贈り主 太郎" --data-urlencode "message=おめでとう"
}

# 得意先として、新しく登録する。Cookie 入れは作り直す。
shop_register() {
  rm -f "$COPY/customer-cookies"
  shop_send /shop/register --dump-header "$COPY/headers" --data-urlencode "_csrf=$(shop_hidden /shop/register _csrf)" \
    --data-urlencode "name=試しの お客" --data-urlencode "email=$SHOP_EMAIL" \
    --data-urlencode "password=$SHOP_PASSPHRASE"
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
    sort -u | while IFS= read -r path; do [[ -e "$path" ]] && printf '%s\n' "$path"; done |
    tar -cf - -T -) | tar -xf - -C "$COPY"
}

# 古い単位の版の源を、コピーの src と docker に入れ直す。その単位の表の変更だけが当たる（後の単位の表の変更は、まだ無い）。
copy_sources_of() {
  rm -r "$COPY/src" "$COPY/docker"
  git -C "$ROOT" archive "$1" bouquet compose.yaml Dockerfile .dockerignore .env.example docker gradle gradlew \
    build.gradle.kts settings.gradle.kts gradle.lockfile buildscript-gradle.lockfile src/main src/healthCheck |
    tar -xf - -C "$COPY"
}

trap clean_up EXIT
clean_up
copy_sources

PORT="${PORT:-}"
# BOUQUET_TEST_ONLY=u8 のときは、Unit ⑧ の節だけを動かす（手元で節を作るときの近道。最後の確かめは全部を動かす）。
if [ "${BOUQUET_TEST_ONLY:-}" != u8 ]; then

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
check "版と状態を示す（控えがまだないため、控えの警告も出る）" says "$(current)"
check "控えがまだないと、警告して終了番号 1" refused_saying "控えを 2 日以上作れていません"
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
BOUQUET_VERSION=third bouquet upgrade
check "表の変更がある版に上げる" succeeded
check "先に写しを取る（一覧の確かめは BackupServiceTest が行う）" same "$(backups)" 1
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
# 表を戻した後は、表の形が今の版と合わないため、確かめ（rollback-check）を通らない。強制の指定で戻す。
bouquet rollback --force-rollback second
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

# ---- Unit ③ の版から Unit ④ に上げる（NFR14.7、NFR9.10） ----

echo "Unit ③ の版"
clean_up
mkdir -p "$COPY"
git -C "$ROOT" archive "$UNIT3" bouquet compose.yaml Dockerfile .dockerignore .env.example docker gradle gradlew \
  build.gradle.kts settings.gradle.kts gradle.lockfile buildscript-gradle.lockfile src/main src/healthCheck |
  tar -xf - -C "$COPY"
BOUQUET_VERSION=unit3base bouquet setup
check "Unit ③ の版を用意する" succeeded
use_port "$PORT"
bouquet create-admin sato 佐藤
TEMPORARY="$(printf '%s\n' "$OUTPUT" | sed -n 's/^仮のパスワード: //p')"
bouquet start
check "Unit ③ の版で起動する" succeeded
send /login --data-urlencode "_csrf=$(hidden /login _csrf)" \
  --data-urlencode "staffId=sato" --data-urlencode "password=$TEMPORARY"
send /password --data-urlencode "_csrf=$(hidden /password _csrf)" \
  --data-urlencode "newPassword=$PASSPHRASE" --data-urlencode "newPasswordAgain=$PASSPHRASE"
check "パスワードを決めて入る" says "303 "
# P000009 は、発注の表に行がない入荷予定。P-1 は、形に合わない入荷分の番号（最初の値の SQL が、形で絞ってから変えることの確かめ）。
sql "INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at) VALUES ('S1', '花の市場', '03', 'sato', now());
     INSERT INTO item (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit, updated_by, updated_at)
     VALUES ('BA001', 'バラ 赤', 'S1', 3, 2, 100, 'sato', now());
     INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity, remaining_quantity, origin, purchase_number)
     VALUES ('LOT1', 'BA001', current_date - 1, current_date + 2, 100, 100, 'purchase', 'P-1');
     INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after, business_date, staff_id, recorded_at)
     VALUES ('CH1', 'LOT1', 'received', 100, 0, 100, current_date - 1, 'sato', now());
     INSERT INTO planned_arrival (purchase_number, item_code, expected_arrival_date, quantity)
     VALUES ('P000009', 'BA001', current_date + 20, 100)" >/dev/null
check "Unit ③ の版の表に、入荷予定と入荷分を入れる" same "$(sql 'SELECT count(*) FROM planned_arrival')" 1
run visit "http://127.0.0.1:$PORT/items/BA001/forecast"
check "Unit ③ の版で、在庫予定が出る" says "バラ 赤"

echo "Unit ④ に上げる"
# Unit ④ の源で上げる。今の源では、番号 5 の表の変更も当たり、番号 4 だけを完全に戻す確かめが成り立たない。
copy_sources_of "$UNIT4"
BOUQUET_VERSION=unit4 bouquet upgrade
check "Unit ③ の版から上げる" succeeded
check "表が変わるため、先に写しを取る" same "$(backups)" 1
check "発注の表ができる" same "$(sql "SELECT to_regclass('purchase_order') IS NOT NULL")" t
check "数え場所の表ができる" same "$(sql "SELECT to_regclass('purchase_number_counter') IS NOT NULL")" t
check "数え場所の最初の値は、残っている入荷予定の 9（形に合わない P-1 で失敗しない）" same \
  "$(sql 'SELECT last_number FROM purchase_number_counter')" 9
check "アプリには、発注の表を消す権限がない" same \
  "$(sql "SELECT has_table_privilege('bouquet_app', 'purchase_order', 'DELETE')")" f
check "/health/ready が通る（発注の表の読み取りを含む）" is_ready
run visit "http://127.0.0.1:$PORT/items/BA001/forecast"
check "在庫予定が出る" says "バラ 赤"

RECORD=/purchases
ARRIVAL_DAY="$(sql 'SELECT current_date + 10')"
KEY1="$(hidden "$RECORD" key)"
send "$RECORD" --data-urlencode "_csrf=$(hidden "$RECORD" _csrf)" --data-urlencode "item=BA001" \
  --data-urlencode "required=120" --data-urlencode "ordered=" --data-urlencode "date=$ARRIVAL_DAY" \
  --data-urlencode "key=$KEY1"
check "発注を記録する" says "/purchases/P000010/recorded"
check "発注が 1 件（入荷待ち）" same "$(sql "SELECT count(*) FROM purchase_order WHERE status = 'pending'")" 1
check "同じ番号の入荷予定がある" same "$(sql "SELECT count(*) FROM planned_arrival WHERE purchase_number = 'P000010'")" 1
check "操作の記録が 1 件" same "$(sql "SELECT count(*) FROM operation_entry WHERE operation_kind = 'purchase.recorded'")" 1
send "$RECORD" --data-urlencode "_csrf=$(hidden "$RECORD" _csrf)" --data-urlencode "item=BA001" \
  --data-urlencode "required=120" --data-urlencode "ordered=" --data-urlencode "date=$ARRIVAL_DAY" \
  --data-urlencode "key=$KEY1"
check "同じ送信ごとの番号をもう一度送っても、件数が増えない" same "$(sql 'SELECT count(*) FROM purchase_order')" 1

RECEIVE=/purchases/P000010/receive
send "$RECEIVE" --data-urlencode "_csrf=$(hidden "$RECEIVE" _csrf)" --data-urlencode "date=$(sql "SELECT (now() AT TIME ZONE 'Asia/Tokyo')::date")" \
  --data-urlencode "quantity=190" --data-urlencode "version=$(hidden "$RECEIVE" version)" \
  --data-urlencode "key=$(hidden "$RECEIVE" key)" --data-urlencode "confirmed=yes"
check "入荷する" says "/purchases/P000010/received"
check "状態、入荷した日、本数、入荷分の番号が入る" same \
  "$(sql "SELECT status || ' ' || received_quantity || ' ' || (lot_id IS NOT NULL) FROM purchase_order WHERE purchase_number = 'P000010'")" "received 190 true"
check "入荷予定の行が消える" same "$(sql "SELECT count(*) FROM planned_arrival WHERE purchase_number = 'P000010'")" 0
check "入荷分と増減が 1 つずつ増える" same \
  "$(sql "SELECT (SELECT count(*) FROM stock_lot WHERE purchase_number = 'P000010') || ' ' || (SELECT count(*) FROM stock_change WHERE lot_id = (SELECT lot_id FROM purchase_order WHERE purchase_number = 'P000010'))")" "1 1"
check "残りは増減の合計と合う" same \
  "$(sql "SELECT count(*) FROM stock_lot l WHERE remaining_quantity <> (SELECT sum(quantity) FROM stock_change c WHERE c.lot_id = l.lot_id)")" 0

KEY2="$(hidden "$RECORD" key)"
send "$RECORD" --data-urlencode "_csrf=$(hidden "$RECORD" _csrf)" --data-urlencode "item=BA001" \
  --data-urlencode "required=50" --data-urlencode "ordered=" --data-urlencode "date=$ARRIVAL_DAY" \
  --data-urlencode "key=$KEY2"
check "もう 1 件、発注を記録する" says "/purchases/P000011/recorded"
mkdir -p "$COPY/backups"
(umask 077; docker exec "$DB" pg_dump --username=bouquet_owner --format=custom bouquet >"$COPY/backups/manual-trial.dump")
check "今の状態の写しを手で取る" test -s "$COPY/backups/manual-trial.dump"
OPERATIONS="$(sql 'SELECT count(*) FROM operation_entry')"

bouquet rollback unit3base
check "Unit ③ の版に戻す" succeeded
check "戻した版が、番号 4 の表のままで起動する" is_ready
run visit "http://127.0.0.1:$PORT/items/BA001/forecast"
check "戻した版で、在庫予定が出る" says "バラ 赤"
check "発注の表のデータは残る" same "$(sql 'SELECT count(*) FROM purchase_order')" 2

# 完全に戻す 6 手順（先に写し、止める、入荷予定を外す、表を落とす、履歴の行を消す、前の版を起動する）。
docker stop "$APP" >/dev/null
sql "DELETE FROM planned_arrival WHERE purchase_number IN (SELECT purchase_number FROM purchase_order);
     DROP TABLE purchase_order;
     DROP TABLE purchase_number_counter;
     DELETE FROM flyway_schema_history WHERE version = '4'" >/dev/null
bouquet rollback unit3base
check "Unit ③ の版を起動し直す" succeeded
check "U4 が置いた入荷予定が残らない" same "$(sql "SELECT count(*) FROM planned_arrival WHERE purchase_number = 'P000011'")" 0
check "U4 のものではない入荷予定は残る" same "$(sql "SELECT count(*) FROM planned_arrival WHERE purchase_number = 'P000009'")" 1
check "2 つの表が無い" same "$(sql "SELECT to_regclass('purchase_order') IS NULL AND to_regclass('purchase_number_counter') IS NULL")" t
check "履歴の番号 4 の行が無い" same "$(sql "SELECT count(*) FROM flyway_schema_history WHERE version = '4'")" 0
run visit "http://127.0.0.1:$PORT/items/BA001/forecast"
check "完全に戻した版で、在庫予定が出る" says "バラ 赤"
check "入荷分と増減は残る" same "$(sql "SELECT count(*) FROM stock_lot WHERE purchase_number = 'P000010'")" 1

BOUQUET_VERSION=unit4again bouquet upgrade
check "上げ直す" succeeded
check "表の変更があるため、写しが増える" same "$(backups)" 3
check "数え場所の最初の値が 10（入荷予定 P000009 と入荷分 P000010 の大きいほう）" same \
  "$(sql 'SELECT last_number FROM purchase_number_counter')" 10
KEY3="$(hidden "$RECORD" key)"
send "$RECORD" --data-urlencode "_csrf=$(hidden "$RECORD" _csrf)" --data-urlencode "item=BA001" \
  --data-urlencode "required=50" --data-urlencode "ordered=" --data-urlencode "date=$ARRIVAL_DAY" \
  --data-urlencode "key=$KEY3"
check "上げ直した後の発注は P000011 から始まる" says "/purchases/P000011/recorded"
check "入荷予定と入荷分の番号と重ならない" same \
  "$(sql "SELECT count(*) FROM purchase_order o WHERE EXISTS (SELECT 1 FROM stock_lot l WHERE l.purchase_number = o.purchase_number) OR o.purchase_number = 'P000009'")" 0
check "古い入荷予定を上書きしない" same "$(sql "SELECT quantity FROM planned_arrival WHERE purchase_number = 'P000009'")" 100

docker stop "$APP" >/dev/null
run docker exec -i "$DB" pg_restore --username=bouquet_owner --dbname=postgres \
  --clean --create --exit-on-error <"$COPY/backups/manual-trial.dump"
check "手で取った写しを入れる" succeeded
bouquet rollback unit4again
check "写しを取ったときの版で起動する" succeeded
check "発注の件数と状態別の本数が、写しのときと同じ" same \
  "$(sql "SELECT string_agg(status || ':' || ordered_quantity, ',' ORDER BY purchase_number) FROM purchase_order")" "received:200,pending:100"
check "入荷待ちの発注のそれぞれに、同じ番号の入荷予定が 1 つある" same \
  "$(sql "SELECT count(*) FROM purchase_order o WHERE status = 'pending' AND (SELECT count(*) FROM planned_arrival p WHERE p.purchase_number = o.purchase_number) <> 1")" 0
check "発注の表にある番号の入荷予定は、入荷待ちの発注のものだけ" same \
  "$(sql "SELECT count(*) FROM planned_arrival p JOIN purchase_order o USING (purchase_number) WHERE o.status <> 'pending'")" 0
check "入荷済みの発注のそれぞれに、入荷分の番号の入荷分が 1 つある" same \
  "$(sql "SELECT count(*) FROM purchase_order o WHERE status = 'received' AND (SELECT count(*) FROM stock_lot l WHERE l.lot_id = o.lot_id AND l.purchase_number = o.purchase_number) <> 1")" 0
check "操作の記録の件数が同じ" same "$(sql 'SELECT count(*) FROM operation_entry')" "$OPERATIONS"
check "数え場所が、発注と入荷予定と入荷分の最大の番号以上" same \
  "$(sql "SELECT (SELECT last_number FROM purchase_number_counter) >= greatest((SELECT max(substr(purchase_number, 2)::int) FROM purchase_order), 9)")" t
check "写しの後も、残りは増減の合計と合う" same \
  "$(sql "SELECT count(*) FROM stock_lot l WHERE remaining_quantity <> (SELECT sum(quantity) FROM stock_change c WHERE c.lot_id = l.lot_id)")" 0

# ---- Unit ④ の版から Unit ⑤ に上げる（NFR14.8、NFR9.11） ----

echo "Unit ④ の版"
clean_up
mkdir -p "$COPY"
git -C "$ROOT" archive "$UNIT4" bouquet compose.yaml Dockerfile .dockerignore .env.example docker gradle gradlew \
  build.gradle.kts settings.gradle.kts gradle.lockfile buildscript-gradle.lockfile src/main src/healthCheck |
  tar -xf - -C "$COPY"
BOUQUET_VERSION=unit4base bouquet setup
check "Unit ④ の版を用意する" succeeded
use_port "$PORT"
bouquet create-admin sato 佐藤
TEMPORARY="$(printf '%s\n' "$OUTPUT" | sed -n 's/^仮のパスワード: //p')"
bouquet start
check "Unit ④ の版で起動する" succeeded
send /login --data-urlencode "_csrf=$(hidden /login _csrf)" \
  --data-urlencode "staffId=sato" --data-urlencode "password=$TEMPORARY"
send /password --data-urlencode "_csrf=$(hidden /password _csrf)" \
  --data-urlencode "newPassword=$PASSPHRASE" --data-urlencode "newPasswordAgain=$PASSPHRASE"
check "パスワードを決めて入る" says "303 "
TODAY="(now() AT TIME ZONE 'Asia/Tokyo')::date"
# 使用予定の 3 行。O000007 は受注のない今日以降（ずれになる）、CHECK-1 は確認用（除く）、LOAD-J-1-1 は形に合わない過去（除く）。
sql "INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at) VALUES ('S1', '花の市場', '03', 'sato', now());
     INSERT INTO item (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit, updated_by, updated_at)
     VALUES ('BA001', 'バラ 赤', 'S1', 3, 2, 100, 'sato', now());
     INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity, remaining_quantity, origin, purchase_number)
     VALUES ('LOT1', 'BA001', $TODAY - 1, $TODAY + 30, 1000, 1000, 'purchase', 'P000001');
     INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after, business_date, staff_id, recorded_at)
     VALUES ('CH1', 'LOT1', 'received', 1000, 0, 1000, $TODAY - 1, 'sato', now());
     INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)
     VALUES ('T1', 'O000007', 'BA001', $TODAY + 5, 1), ('T2', 'CHECK-1', 'BA001', $TODAY + 5, 1),
            ('T3', 'LOAD-J-1-1', 'BA001', $TODAY - 3, 1)" >/dev/null
send /basic-info/products/new --data-urlencode "_csrf=$(hidden /basic-info/products/new _csrf)" \
  --data-urlencode "productCode=HT001" --data-urlencode "name=春のブーケ" --data-urlencode "description=" \
  --data-urlencode "priceIncludingTax=3300" --data-urlencode "recipeItem=BA001" --data-urlencode "recipeQuantity=4"
check "Unit ④ の版で商品を登録する" says "saved=registered"
run visit "http://127.0.0.1:$PORT/items/BA001/forecast"
check "Unit ④ の版で、在庫予定が出る" says "バラ 赤"

echo "Unit ⑤ に上げる"
# Unit ⑤ の源で上げる。今の源では、番号 6 の表の変更も当たり、番号 5 だけを完全に戻す確かめが成り立たない。
copy_sources_of "$UNIT5"
BOUQUET_VERSION=unit5 bouquet upgrade
check "Unit ④ の版から上げる" succeeded
check "表が変わるため、先に写しを取る" same "$(backups)" 1
for table in customer customer_session customer_login_attempt shop_order shop_order_material order_draft order_number_seq; do
  check "$table ができる" same "$(sql "SELECT to_regclass('$table') IS NOT NULL")" t
done
check "連番の値は、使用予定に残る O000007 の 7（CHECK-1 と LOAD-J-1-1 は数えない）" same \
  "$(sql 'SELECT last_value FROM order_number_seq')" 7
check "索引ができる" same \
  "$(sql "SELECT count(*) FROM pg_indexes WHERE indexname IN ('shop_order_product_idx', 'shop_order_material_item_idx', 'shop_order_submission_key_idx', 'customer_email_idx')")" 4
check "アプリには、得意先と受注の表を消す権限がない" same \
  "$(sql "SELECT has_table_privilege('bouquet_app', 'customer', 'DELETE') OR has_table_privilege('bouquet_app', 'shop_order', 'DELETE') OR has_table_privilege('bouquet_app', 'shop_order_material', 'DELETE')")" f
check "アプリは、ログインの状態と下書きを消せる" same \
  "$(sql "SELECT has_table_privilege('bouquet_app', 'customer_session', 'DELETE') AND has_table_privilege('bouquet_app', 'order_draft', 'DELETE')")" t
check "アプリは、連番を使える" same \
  "$(sql "SELECT has_sequence_privilege('bouquet_app', 'order_number_seq', 'USAGE, SELECT, UPDATE')")" t
check "/health/ready が通る（得意先、受注、連番の読み取りを含む）" is_ready
run visit "http://127.0.0.1:$PORT/items/BA001/forecast"
check "在庫予定が出る" says "バラ 赤"

echo "ずれの確認"
bouquet check-orders
check "受注のない使用予定を、ずれとして示す" refused_saying "O000007"
check "終了番号は 1" same "$STATUS" 1
check "確認用の番号と形に合わない過去の番号は、ずれにしない" test "${OUTPUT#*CHECK-1}${OUTPUT#*LOAD-J}" = "$OUTPUT$OUTPUT"
sql "DELETE FROM planned_use WHERE order_number = 'O000007'" >/dev/null
bouquet check-orders
check "ずれがなければ、終了番号 0" succeeded_saying "ずれはありません"

echo "得意先の入口"
shop_register
check "得意先として登録できる" says "303 "
check "得意先が 1 件" same "$(sql 'SELECT count(*) FROM customer')" 1
check "ログインの状態が 1 件" same "$(sql 'SELECT count(*) FROM customer_session')" 1
COOKIE_LINE="$(grep -i '^set-cookie: bouquet_pure_customer=' "$COPY/headers")"
check "得意先の Cookie は Path=/shop、HttpOnly、SameSite=Lax" test \
  "$([[ "$COOKIE_LINE" == *"Path=/shop"* && "$COOKIE_LINE" == *"HttpOnly"* && "$COOKIE_LINE" == *"SameSite=Lax"* ]] && echo yes)" = yes
shop_send /shop/orders
check "得意先の Cookie 入れで、得意先の画面が開く" says "200 "
run visit --output /dev/null --write-out '%{http_code} %{redirect_url}' "http://127.0.0.1:$PORT/shop/orders"
check "担当者の Cookie 入れでは、得意先の画面が /shop/login へ進む" says "/shop/login"
run shop_visit --output /dev/null --write-out '%{http_code} %{redirect_url}' "http://127.0.0.1:$PORT/items"
check "得意先の Cookie 入れでは、社内の画面が /login へ進む" says "/login"
run curl -sS -D - -o /dev/null --max-time 10 "http://127.0.0.1:$PORT/shop/login"
check "ログインの画面は保存させない" says "no-store"
check "社内と同じ守りのヘッダーが付く" says "X-Content-Type-Options"

echo "注文の確定"
DELIVERY="$(sql "SELECT $TODAY + 6")"
shop_place_order "$DELIVERY"
check "注文が確定し、注文の画面へ進む" says "/shop/orders/O000008"
check "注文番号は O000008（連番が 7 だったので次の番号）" same "$(sql 'SELECT order_number FROM shop_order')" O000008
check "状態は受付済み" same "$(sql 'SELECT status FROM shop_order')" accepted
check "材料の写しは BA001 の 4 本" same "$(sql "SELECT string_agg(item_code || ':' || quantity, ',') FROM shop_order_material")" "BA001:4"
check "使用予定に同じ番号の行がある" same "$(sql "SELECT count(*) FROM planned_use WHERE order_number = 'O000008'")" 1
check "下書きは残らない" same "$(sql 'SELECT count(*) FROM order_draft')" 0
shop_send /shop/order --data-urlencode "_csrf=$(shop_hidden /shop/order _csrf)" \
  --data-urlencode "submissionKey=$SUBMISSION" --data-urlencode "productCode=HT001" \
  --data-urlencode "deliveryDate=$DELIVERY" --data-urlencode "recipientName=届け先 花子" \
  --data-urlencode "recipientAddress=東京都千代田区 1-1" --data-urlencode "recipientPhone=0312345678" \
  --data-urlencode "senderName=贈り主 太郎" --data-urlencode "message=おめでとう"
check "同じ送信の番号をもう一度送ると、同じ注文番号の結果が返る" says "/shop/orders/O000008"
check "もう一度送っても、件数は増えない" same "$(sql 'SELECT count(*) FROM shop_order')" 1
bouquet check-orders
check "ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"
check "得意先の注文は、社内の操作の記録に残さない" same "$(sql "SELECT count(*) FROM operation_entry WHERE operation_kind LIKE 'order%' OR operation_kind LIKE 'customer%'")" 0

echo "もう 1 件と、手で取る写し"
shop_place_order "$(sql "SELECT $TODAY + 7")"
check "もう 1 件確定する" says "/shop/orders/O000009"
mkdir -p "$COPY/backups"
(umask 077; docker exec "$DB" pg_dump --username=bouquet_owner --format=custom bouquet >"$COPY/backups/manual-trial.dump")
check "今の状態の写しを手で取る" test -s "$COPY/backups/manual-trial.dump"
check "連番の値は 9" same "$(sql 'SELECT last_value FROM order_number_seq')" 9
STATES="$(sql "SELECT string_agg(status || ':' || count, ',' ORDER BY status) FROM (SELECT status, count(*) FROM shop_order GROUP BY status) s")"
MATERIALS="$(sql "SELECT string_agg(order_number || ':' || item_code || ':' || quantity, ',' ORDER BY order_number) FROM shop_order_material")"
OPERATIONS="$(sql 'SELECT count(*) FROM operation_entry')"
check "受注は 2 件、得意先は 1 人" same "$(sql 'SELECT count(*) FROM shop_order') $(sql 'SELECT count(*) FROM customer')" "2 1"

echo "通常の戻し"
bouquet rollback unit4base
check "Unit ④ の版に戻す" succeeded
check "戻した版が、番号 5 の表のままで起動する" is_ready
run visit "http://127.0.0.1:$PORT/items/BA001/forecast"
check "戻した版で、在庫予定が出る" says "バラ 赤"
check "得意先と受注の表のデータは残る" same "$(sql 'SELECT count(*) FROM customer') $(sql 'SELECT count(*) FROM shop_order')" "1 2"
run curl -sS --output /dev/null --write-out '%{http_code}' --max-time 10 "http://127.0.0.1:$PORT/shop/login"
check "得意先のログインの画面は開かない" differ "$OUTPUT" 200
run visit "http://127.0.0.1:$PORT/basic-info/products"
check "担当者の画面は動く" says "春のブーケ"

echo "完全に戻す"
docker stop "$APP" >/dev/null
sql "DELETE FROM planned_use WHERE order_number IN (SELECT order_number FROM shop_order);
     DROP TABLE order_draft;
     DROP TABLE customer_session;
     DROP TABLE customer_login_attempt;
     DROP TABLE shop_order_material;
     DROP TABLE shop_order;
     DROP TABLE customer;
     DROP SEQUENCE order_number_seq;
     DELETE FROM flyway_schema_history WHERE version = '5'" >/dev/null
bouquet rollback unit4base
check "Unit ④ の版を起動し直す" succeeded
check "U5 が置いた使用予定が残らない" same "$(sql "SELECT count(*) FROM planned_use WHERE order_number IN ('O000008', 'O000009')")" 0
check "CHECK-1 は残る" same "$(sql "SELECT count(*) FROM planned_use WHERE order_number = 'CHECK-1'")" 1
check "6 つの表と連番が無い" same \
  "$(sql "SELECT count(*) FROM pg_class WHERE relname IN ('customer', 'customer_session', 'customer_login_attempt', 'shop_order', 'shop_order_material', 'order_draft', 'order_number_seq')")" 0
check "履歴の番号 5 の行が無い" same "$(sql "SELECT count(*) FROM flyway_schema_history WHERE version = '5'")" 0
run visit "http://127.0.0.1:$PORT/items/BA001/forecast"
check "完全に戻した版で、在庫予定が出る" says "バラ 赤"
check "入荷分と増減は残る" same "$(sql "SELECT count(*) FROM stock_lot WHERE lot_id = 'LOT1'") $(sql "SELECT count(*) FROM stock_change WHERE lot_id = 'LOT1'")" "1 1"

echo "上げ直す"
BOUQUET_VERSION=unit5again bouquet upgrade
check "上げ直す" succeeded
# 数えるのは、自動の写し 2 つと、手で取った写し 1 つ（manual-trial.dump）の合計。
check "表の変更があるため、写しが増える" same "$(backups)" 3
check "連番は 1 から始まる（使用予定に O の番号が残っていない）" same "$(sql 'SELECT is_called FROM order_number_seq')" f
shop_register
check "得意先が登録し直す" says "303 "
shop_place_order "$DELIVERY"
check "確定した注文は O000001" says "/shop/orders/O000001"
check "使用予定の O の番号は、新しい受注のものだけ" same \
  "$(sql "SELECT string_agg(DISTINCT order_number, ',') FROM planned_use WHERE order_number ~ '^O[0-9]{6}\$'")" O000001
check "古い使用予定を上書きしない" same "$(sql "SELECT quantity FROM planned_use WHERE order_number = 'CHECK-1'")" 1

echo "pg_dump と pg_restore"
docker stop "$APP" >/dev/null
run docker exec -i "$DB" pg_restore --username=bouquet_owner --dbname=postgres \
  --clean --create --exit-on-error <"$COPY/backups/manual-trial.dump"
check "手で取った写しを入れる" succeeded
bouquet rollback unit5again
check "写しを取ったときの版で起動する" succeeded
check "得意先は 1 人、受注は 2 件" same "$(sql 'SELECT count(*) FROM customer') $(sql 'SELECT count(*) FROM shop_order')" "1 2"
check "状態別の本数が、写しのときと同じ" same \
  "$(sql "SELECT string_agg(status || ':' || count, ',' ORDER BY status) FROM (SELECT status, count(*) FROM shop_order GROUP BY status) s")" "$STATES"
check "材料の写しが、写しのときと同じ" same \
  "$(sql "SELECT string_agg(order_number || ':' || item_code || ':' || quantity, ',' ORDER BY order_number) FROM shop_order_material")" "$MATERIALS"
bouquet check-orders
check "ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"
check "連番の値が、写しを取った時点の 9 に戻る" same "$(sql 'SELECT last_value FROM order_number_seq')" 9
check "連番は、受注の最大以上" same \
  "$(sql "SELECT (SELECT last_value FROM order_number_seq) >= (SELECT max(substr(order_number, 2)::int) FROM shop_order)")" t
check "操作の記録の件数が同じ" same "$(sql 'SELECT count(*) FROM operation_entry')" "$OPERATIONS"
rm -f "$COPY/customer-cookies"
shop_send /shop/login --data-urlencode "_csrf=$(shop_hidden /shop/login _csrf)" \
  --data-urlencode "email=$SHOP_EMAIL" --data-urlencode "password=$SHOP_PASSPHRASE"
check "戻した後に、得意先がログインできる" says "303 "
shop_place_order "$(sql "SELECT $TODAY + 8")"
check "戻した後に確定した注文は O000010" says "/shop/orders/O000010"
check "使用予定の O の番号は、受注の番号と重ならない" same \
  "$(sql "SELECT count(*) FROM planned_use WHERE order_number ~ '^O[0-9]{6}\$' AND order_number NOT IN (SELECT order_number FROM shop_order)")" 0

echo "待ち受けの口"
check "画面は 127.0.0.1 だけで待つ" same "$(docker port "$APP")" "8080/tcp -> 127.0.0.1:$PORT"
check "保存場所は公開しない" same "$(docker port "$DB")" ""
run curl -sS --output /dev/null --write-out '%{http_code}' --max-time 10 "http://127.0.0.1:$PORT/shop/login"
check "/shop/login が 127.0.0.1 から開く" same "$OUTPUT" 200
check "版は 3 つに収まる" same "$(images | tr '\n' ' ')" "unit4base unit5 unit5again "

# ---- Unit ⑤ の版から Unit ⑥ に上げる（NFR14.9、NFR6.6、NFR7.20、NFR5.11） ----

echo "Unit ⑤ の版（届け日の変更と取り消しの前）"
clean_up
mkdir -p "$COPY"
git -C "$ROOT" archive "$UNIT5" bouquet compose.yaml Dockerfile .dockerignore .env.example docker gradle gradlew \
  build.gradle.kts settings.gradle.kts gradle.lockfile buildscript-gradle.lockfile src/main src/healthCheck |
  tar -xf - -C "$COPY"
BOUQUET_VERSION=unit5base bouquet setup
check "Unit ⑤ の版を用意する" succeeded
use_port "$PORT"
bouquet create-admin sato 佐藤
TEMPORARY="$(printf '%s\n' "$OUTPUT" | sed -n 's/^仮のパスワード: //p')"
bouquet start
check "Unit ⑤ の版で起動する" succeeded
send /login --data-urlencode "_csrf=$(hidden /login _csrf)" \
  --data-urlencode "staffId=sato" --data-urlencode "password=$TEMPORARY"
send /password --data-urlencode "_csrf=$(hidden /password _csrf)" \
  --data-urlencode "newPassword=$PASSPHRASE" --data-urlencode "newPasswordAgain=$PASSPHRASE"
check "パスワードを決めて入る" says "303 "
TODAY="(now() AT TIME ZONE 'Asia/Tokyo')::date"
sql "INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at) VALUES ('S1', '花の市場', '03', 'sato', now());
     INSERT INTO item (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit, updated_by, updated_at)
     VALUES ('BA001', 'バラ 赤', 'S1', 3, 2, 100, 'sato', now());
     INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity, remaining_quantity, origin, purchase_number)
     VALUES ('LOT1', 'BA001', $TODAY - 1, $TODAY + 30, 1000, 1000, 'purchase', 'P000001');
     INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after, business_date, staff_id, recorded_at)
     VALUES ('CH1', 'LOT1', 'received', 1000, 0, 1000, $TODAY - 1, 'sato', now())" >/dev/null
send /basic-info/products/new --data-urlencode "_csrf=$(hidden /basic-info/products/new _csrf)" \
  --data-urlencode "productCode=HT001" --data-urlencode "name=春のブーケ" --data-urlencode "description=" \
  --data-urlencode "priceIncludingTax=3300" --data-urlencode "recipeItem=BA001" --data-urlencode "recipeQuantity=4"
check "Unit ⑤ の版で商品を登録する" says "saved=registered"
shop_register
check "得意先として登録できる" says "303 "
shop_place_order "$(sql "SELECT $TODAY + 6")"
check "O000001 を確定する" says "/shop/orders/O000001"
shop_place_order "$(sql "SELECT $TODAY + 7")"
check "O000002 を確定する" says "/shop/orders/O000002"
shop_place_order "$(sql "SELECT $TODAY + 8")"
check "O000003 を確定する" says "/shop/orders/O000003"
sql "UPDATE shop_order SET status = 'cancelled', version = version + 1 WHERE order_number = 'O000003';
     DELETE FROM planned_use WHERE order_number = 'O000003'" >/dev/null
bouquet check-orders
check "Unit ⑤ の版で、ずれの確認が 0 で終わる" succeeded_saying "受注 2件 と使用予定 2件 に、ずれはありません"

echo "Unit ⑥ に上げる"
# Unit ⑥ の源で上げる。今の源では、番号 7 の表の変更も当たり、番号 6 だけを完全に戻す確かめが成り立たない。
copy_sources_of "$UNIT6"
BOUQUET_VERSION=unit6 bouquet upgrade
check "Unit ⑤ の版から上げる" succeeded
check "表が変わるため、先に写しを取る" same "$(backups)" 1
check "履歴の表ができる" same "$(sql "SELECT to_regclass('order_delivery_change') IS NOT NULL")" t
check "主キーは、受注番号と通し番号" same \
  "$(sql "SELECT string_agg(a.attname, ',' ORDER BY k.ord) FROM pg_index i JOIN LATERAL unnest(i.indkey) WITH ORDINALITY AS k(attnum, ord) ON true JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = k.attnum WHERE i.indrelid = 'order_delivery_change'::regclass AND i.indisprimary")" \
  "order_number,change_no"
check "アプリは、履歴を読むことと足すことだけができる" same \
  "$(sql "SELECT has_table_privilege('bouquet_app', 'order_delivery_change', 'SELECT') AND has_table_privilege('bouquet_app', 'order_delivery_change', 'INSERT') AND NOT has_table_privilege('bouquet_app', 'order_delivery_change', 'UPDATE') AND NOT has_table_privilege('bouquet_app', 'order_delivery_change', 'DELETE')")" t
check "/health/ready が通る（履歴の読み取りを含む）" is_ready
check "上げる前の受注は変わらない" same "$(sql "SELECT string_agg(order_number || ':' || status || ':' || version, ',' ORDER BY order_number) FROM shop_order")" \
  "O000001:accepted:1,O000002:accepted:1,O000003:cancelled:2"

echo "届け日の変更と取り消し"
NEW_DATE="$(sql "SELECT $TODAY + 9")"
OLD_DATE="$(sql "SELECT delivery_date FROM shop_order WHERE order_number = 'O000001'")"
run visit "http://127.0.0.1:$PORT/orders/O000001?newDate=$NEW_DATE"
check "確かめは、変えられると示す" says "に変更できます。"
check "確かめでは、何も変わらない" same "$(sql "SELECT delivery_date FROM shop_order WHERE order_number = 'O000001'") $(sql 'SELECT count(*) FROM order_delivery_change')" "$OLD_DATE 0"
send /orders/O000001/delivery --data-urlencode "_csrf=$(hidden "/orders/O000001?newDate=$NEW_DATE" _csrf)" \
  --data-urlencode "newDate=$NEW_DATE" --data-urlencode "version=1"
check "変更して、受注の画面へ進む" says "/orders/O000001?changed=true"
check "届け日、出荷日、版が変わる" same \
  "$(sql "SELECT delivery_date || ' ' || ship_date || ' ' || version FROM shop_order WHERE order_number = 'O000001'")" \
  "$NEW_DATE $(sql "SELECT '$NEW_DATE'::date - 1") 2"
check "使用予定の出荷日が動く" same "$(sql "SELECT ship_date FROM planned_use WHERE order_number = 'O000001'")" "$(sql "SELECT '$NEW_DATE'::date - 1")"
check "履歴が 1 行" same "$(sql "SELECT count(*) || ':' || max(change_no) || ':' || max(staff_id) FROM order_delivery_change")" "1:1:sato"
check "操作の記録が 1 件" same "$(sql "SELECT count(*) FROM operation_entry WHERE operation_kind = 'order.delivery-date-changed' AND order_number = 'O000001'")" 1
send /orders/O000001/delivery --data-urlencode "_csrf=$(hidden "/orders/O000001?newDate=$NEW_DATE" _csrf)" \
  --data-urlencode "newDate=$NEW_DATE" --data-urlencode "version=1"
check "同じ版の繰り返しは、先に変わっていると断る" says "409 "
check "履歴は 1 行のまま" same "$(sql 'SELECT count(*) FROM order_delivery_change')" 1
send /orders/O000002/cancel --data-urlencode "_csrf=$(hidden /orders/O000002/cancel _csrf)" --data-urlencode "version=1"
check "O000002 を取り消す" says "/orders/O000002?cancelled=true"
check "使用予定が外れ、状態が取り消しになる" same \
  "$(sql "SELECT status FROM shop_order WHERE order_number = 'O000002'") $(sql "SELECT count(*) FROM planned_use WHERE order_number = 'O000002'")" "cancelled 0"
send /orders/O000003/cancel --data-urlencode "_csrf=$(hidden /orders/O000001/cancel _csrf)" --data-urlencode "version=2"
check "受付済みでない受注の取り消しは断る" says "422 "
shop_send /shop/orders/O000001
check "得意先の画面に、変更の履歴の文字がない" same "$(grep -c '届け日の変更の履歴' "$COPY/answer")" 0
mkdir -p "$COPY/backups"
(umask 077; docker exec "$DB" pg_dump --username=bouquet_owner --format=custom bouquet >"$COPY/backups/manual-trial.dump")
check "今の状態の写しを手で取る" test -s "$COPY/backups/manual-trial.dump"
OPERATIONS="$(sql 'SELECT count(*) FROM operation_entry')"

echo "ずれの確認（履歴）"
bouquet check-orders
check "ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"
sql "UPDATE order_delivery_change SET new_delivery_date = new_delivery_date + 1" >/dev/null
bouquet check-orders
check "履歴と届け日が合わないと、終了番号 1" refused_saying "届け日の履歴と受注の届け日が合いません"
sql "UPDATE order_delivery_change SET new_delivery_date = new_delivery_date - 1" >/dev/null
sql "UPDATE order_delivery_change SET change_no = 3" >/dev/null
bouquet check-orders
check "通し番号が欠けると、終了番号 1" refused_saying "通し番号か前の日が続いていません"
sql "UPDATE order_delivery_change SET change_no = 1" >/dev/null
sql "INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)
     VALUES ('BACK1', 'O000002', 'BA001', $TODAY + 6, 4)" >/dev/null
bouquet check-orders
check "取り消した受注の使用予定が戻ると、Unit ⑤ の確認が 1 で終わる" refused_saying "O000002"
sql "DELETE FROM planned_use WHERE planned_use_id = 'BACK1'" >/dev/null
bouquet check-orders
check "元に戻すと、0 で終わる" succeeded_saying "ずれはありません"

echo "Unit ⑤ の版へ通常の戻し"
bouquet rollback unit5base
check "Unit ⑤ の版に戻す" succeeded
check "戻した版が、番号 6 の表のままで起動する" is_ready
run visit "http://127.0.0.1:$PORT/orders/O000001"
check "戻した版で、変更した後の受注を読める" says "O000001"
check "履歴の表のデータは残る" same "$(sql 'SELECT count(*) FROM order_delivery_change')" 1

echo "履歴の表まで完全に戻す"
docker stop "$APP" >/dev/null
BEFORE_ORDERS="$(sql "SELECT string_agg(order_number || ':' || status || ':' || delivery_date, ',' ORDER BY order_number) FROM shop_order")"
BEFORE_USES="$(sql "SELECT count(*) FROM planned_use")"
sql "DROP TABLE order_delivery_change;
     DELETE FROM flyway_schema_history WHERE version = '6'" >/dev/null
bouquet rollback unit5base
check "Unit ⑤ の版を起動し直す" succeeded
check "履歴の表が無い" same "$(sql "SELECT to_regclass('order_delivery_change') IS NULL")" t
check "履歴の番号 6 の行が無い" same "$(sql "SELECT count(*) FROM flyway_schema_history WHERE version = '6'")" 0
check "受注と使用予定は変わらない" same \
  "$(sql "SELECT string_agg(order_number || ':' || status || ':' || delivery_date, ',' ORDER BY order_number) FROM shop_order") $(sql 'SELECT count(*) FROM planned_use')" \
  "$BEFORE_ORDERS $BEFORE_USES"

echo "上げ直す"
BOUQUET_VERSION=unit6again bouquet upgrade
check "上げ直す" succeeded
check "表の変更があるため、写しが増える" same "$(backups)" 3
check "履歴の表は空" same "$(sql 'SELECT count(*) FROM order_delivery_change')" 0
bouquet check-orders
check "ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"
AGAIN_DATE="$(sql "SELECT $TODAY + 10")"
send /orders/O000001/delivery --data-urlencode "_csrf=$(hidden "/orders/O000001?newDate=$AGAIN_DATE" _csrf)" \
  --data-urlencode "newDate=$AGAIN_DATE" --data-urlencode "version=$(sql "SELECT version FROM shop_order WHERE order_number = 'O000001'")"
check "新しい変更ができる" says "/orders/O000001?changed=true"
check "通し番号は 1 から始まる" same "$(sql 'SELECT max(change_no) FROM order_delivery_change')" 1

echo "pg_dump と pg_restore（Unit ⑥）"
docker stop "$APP" >/dev/null
run docker exec -i "$DB" pg_restore --username=bouquet_owner --dbname=postgres \
  --clean --create --exit-on-error <"$COPY/backups/manual-trial.dump"
check "手で取った写しを入れる" succeeded
bouquet rollback unit6again
check "写しを取ったときの版で起動する" succeeded
check "履歴は 1 件で、最初の変更のものだけ（上げ直した後の変更は失われる）" same \
  "$(sql "SELECT count(*) || ':' || max(new_delivery_date) FROM order_delivery_change")" "1:$NEW_DATE"
check "O000001 の届け日が、履歴の最新と合う" same "$(sql "SELECT delivery_date FROM shop_order WHERE order_number = 'O000001'")" "$NEW_DATE"
check "O000002 の使用予定がない" same "$(sql "SELECT count(*) FROM planned_use WHERE order_number = 'O000002'")" 0
bouquet check-orders
check "ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"
check "操作の記録の件数が、写しのときと同じ" same "$(sql 'SELECT count(*) FROM operation_entry')" "$OPERATIONS"

echo "待ち受けの口（Unit ⑥）"
check "画面は 127.0.0.1 だけで待つ" same "$(docker port "$APP")" "8080/tcp -> 127.0.0.1:$PORT"
check "保存場所は公開しない" same "$(docker port "$DB")" ""
check "版は 3 つに収まる" same "$(images | tr '\n' ' ')" "unit5base unit6 unit6again "

# ---- Unit ⑥ の版から Unit ⑦ に上げる（NFR14、結束と出荷の索引） ----

contains() { [[ "$1" == *"$2"* ]]; }

echo "Unit ⑥ の版（結束と出荷の前）"
clean_up
mkdir -p "$COPY"
git -C "$ROOT" archive "$UNIT6" bouquet compose.yaml Dockerfile .dockerignore .env.example docker gradle gradlew \
  build.gradle.kts settings.gradle.kts gradle.lockfile buildscript-gradle.lockfile src/main src/healthCheck |
  tar -xf - -C "$COPY"
BOUQUET_VERSION=unit6base bouquet setup
check "Unit ⑥ の版を用意する" succeeded
use_port "$PORT"
bouquet create-admin sato 佐藤
TEMPORARY="$(printf '%s\n' "$OUTPUT" | sed -n 's/^仮のパスワード: //p')"
bouquet start
check "Unit ⑥ の版で起動する" succeeded
send /login --data-urlencode "_csrf=$(hidden /login _csrf)" \
  --data-urlencode "staffId=sato" --data-urlencode "password=$TEMPORARY"
send /password --data-urlencode "_csrf=$(hidden /password _csrf)" \
  --data-urlencode "newPassword=$PASSPHRASE" --data-urlencode "newPasswordAgain=$PASSPHRASE"
check "パスワードを決めて入る" says "303 "
TODAY="(now() AT TIME ZONE 'Asia/Tokyo')::date"
sql "INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at) VALUES ('S1', '花の市場', '03', 'sato', now());
     INSERT INTO item (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit, updated_by, updated_at)
     VALUES ('BA001', 'バラ 赤', 'S1', 3, 2, 100, 'sato', now());
     INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity, remaining_quantity, origin, purchase_number)
     VALUES ('LOT1', 'BA001', $TODAY - 1, $TODAY + 30, 1000, 1000, 'purchase', 'P000001');
     INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after, business_date, staff_id, recorded_at)
     VALUES ('CH1', 'LOT1', 'received', 1000, 0, 1000, $TODAY - 1, 'sato', now())" >/dev/null
send /basic-info/products/new --data-urlencode "_csrf=$(hidden /basic-info/products/new _csrf)" \
  --data-urlencode "productCode=HT001" --data-urlencode "name=春のブーケ" --data-urlencode "description=" \
  --data-urlencode "priceIncludingTax=3300" --data-urlencode "recipeItem=BA001" --data-urlencode "recipeQuantity=4"
check "Unit ⑥ の版で商品を登録する" says "saved=registered"
shop_register
check "得意先として登録できる" says "303 "
for OFFSET in 6 7 8 9; do
  shop_place_order "$(sql "SELECT $TODAY + $OFFSET")"
done
check "O000004 まで確定する" says "/shop/orders/O000004"
# O000001 から O000003 は出荷日を今日に、O000004 は 8 日後のまま。
sql "UPDATE shop_order SET delivery_date = $TODAY + 1, ship_date = $TODAY WHERE order_number IN ('O000001', 'O000002', 'O000003');
     UPDATE planned_use SET ship_date = $TODAY WHERE order_number IN ('O000001', 'O000002', 'O000003')" >/dev/null
DAY="$(sql "SELECT $TODAY")"
bouquet check-orders
check "Unit ⑥ の版で、ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"

echo "Unit ⑦ に上げる"
TABLES_BEFORE="$(sql "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'")"
GRANTS_BEFORE="$(sql "SELECT count(*) FROM information_schema.role_table_grants WHERE grantee = 'bouquet_app'")"
# Unit ⑦ の源で上げる。今の源では、番号 8 の表の変更も当たり、番号 7 だけを完全に戻す確かめが成り立たない。
copy_sources_of "$UNIT7"
BOUQUET_VERSION=unit7 bouquet upgrade
check "Unit ⑥ の版から上げる" succeeded
check "表が変わるため、先に写しを取る" same "$(backups)" 1
check "表の数が変わらない" same "$(sql "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'")" "$TABLES_BEFORE"
check "アプリの権限が変わらない" same "$(sql "SELECT count(*) FROM information_schema.role_table_grants WHERE grantee = 'bouquet_app'")" "$GRANTS_BEFORE"
check "版 7 が成功している" same "$(sql "SELECT success FROM flyway_schema_history WHERE version = '7'")" t
check "2 つの索引が有効" same \
  "$(sql "SELECT count(*) FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid WHERE c.relname IN ('shop_order_could_not_ship_idx', 'stock_change_order_idx') AND i.indisvalid")" 2
check "出荷できずの索引は、出荷できずの受注だけ" contains \
  "$(sql "SELECT pg_get_expr(i.indpred, i.indrelid) FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid WHERE c.relname = 'shop_order_could_not_ship_idx'")" "could-not-ship"
check "結束の記録の索引は、受注番号のある行だけ" contains \
  "$(sql "SELECT pg_get_expr(i.indpred, i.indrelid) FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid WHERE c.relname = 'stock_change_order_idx'")" "order_number IS NOT NULL"
check "/health/ready が通る" is_ready
bouquet check-orders
check "ずれの確認が 0 で終わる（結束の整合を含む）" succeeded_saying "ずれはありません"
run visit "http://127.0.0.1:$PORT/bundling"
check "結束と出荷の画面が開く" says "結束と出荷"

echo "結束、出荷、出荷できず"
FINGERPRINT="$(sql "SELECT (SELECT count(*) FROM stock_change) || ':' || (SELECT sum(remaining_quantity) FROM stock_lot) || ':' || (SELECT count(*) FROM planned_use) || ':' || (SELECT count(*) FROM shop_order WHERE status <> 'accepted')")"
run visit "http://127.0.0.1:$PORT/bundling?shipDate=$DAY"
check "結束指示に、商品が出る" says "春のブーケ"
run visit "http://127.0.0.1:$PORT/bundling/shipping?shipDate=$DAY"
run visit "http://127.0.0.1:$PORT/bundling/could-not-ship-counts"
check "読み取りでは、表が何も変わらない" same \
  "$(sql "SELECT (SELECT count(*) FROM stock_change) || ':' || (SELECT sum(remaining_quantity) FROM stock_lot) || ':' || (SELECT count(*) FROM planned_use) || ':' || (SELECT count(*) FROM shop_order WHERE status <> 'accepted')")" "$FINGERPRINT"
BUNDLE_CSRF="$(hidden "/bundling?shipDate=$DAY" _csrf)"
send /bundling/bundle --data-urlencode "_csrf=$BUNDLE_CSRF" --data-urlencode "shipDate=$DAY" \
  --data-urlencode "confirmed=true" --data-urlencode "target=O000001:1" --data-urlencode "target=O000002:1"
check "O000001 と O000002 を結束する" says "bundledCount=2"
check "状態が結束済みになる" same \
  "$(sql "SELECT string_agg(order_number || ':' || status || ':' || version, ',' ORDER BY order_number) FROM shop_order WHERE order_number IN ('O000001', 'O000002')")" \
  "O000001:bundled:2,O000002:bundled:2"
check "入荷分の残りが 8 本減る" same "$(sql "SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'LOT1'")" 992
check "種類 bundled の増減が、受注番号つきで 2 行" same \
  "$(sql "SELECT count(*) || ':' || sum(quantity) FROM stock_change WHERE kind = 'bundled' AND order_number IN ('O000001', 'O000002')")" "2:-8"
check "使用予定が外れる" same "$(sql "SELECT count(*) FROM planned_use WHERE order_number IN ('O000001', 'O000002')")" 0
check "操作の記録が 1 件ずつ" same "$(sql "SELECT count(*) FROM operation_entry WHERE operation_kind = 'order.bundled'")" 2
send /bundling/bundle --data-urlencode "_csrf=$BUNDLE_CSRF" --data-urlencode "shipDate=$DAY" \
  --data-urlencode "confirmed=true" --data-urlencode "target=O000001:1" --data-urlencode "target=O000002:1"
check "同じ送信の 2 回目は、先に変わっていると断られる" says "409 "
check "2 回目で在庫は変わらない" same "$(sql "SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'LOT1'")" 992
SHIP_CSRF="$(hidden "/bundling/shipping?shipDate=$DAY" _csrf)"
send /bundling/bundle --data-urlencode "_csrf=$SHIP_CSRF" --data-urlencode "shipDate=$DAY" \
  --data-urlencode "confirmed=true" --data-urlencode "target=O000004:1"
check "出荷日が明日以降の受注の結束は断られる" says "422 "
send /bundling/ship --data-urlencode "_csrf=$SHIP_CSRF" --data-urlencode "shipDate=$DAY" \
  --data-urlencode "target=O000001:2"
check "O000001 を出荷する" says "shippedCount=1"
check "出荷済みになり、在庫は変わらない" same \
  "$(sql "SELECT status FROM shop_order WHERE order_number = 'O000001'") $(sql "SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'LOT1'")" "shipped 992"
send "/bundling/could-not-ship/O000003" --data-urlencode "_csrf=$SHIP_CSRF" --data-urlencode "version=1"
check "O000003 を出荷できずにする" says "couldNotShipped=true"
check "出荷できずになり、使用予定が外れ、在庫の本数は変わらない" same \
  "$(sql "SELECT status FROM shop_order WHERE order_number = 'O000003'") $(sql "SELECT count(*) FROM planned_use WHERE order_number = 'O000003'") $(sql "SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'LOT1'")" "could-not-ship 0 992"
run visit "http://127.0.0.1:$PORT/bundling/could-not-ship-counts"
check "月ごとの件数に、今月が出る" says "$(sql "SELECT to_char($TODAY, 'YYYY-MM')")"
shop_send /shop/orders/O000001
check "得意先の画面に、在庫の情報が出ない" same "$(grep -c 'LOT1\|入荷分\|在庫' "$COPY/answer")" 0
mkdir -p "$COPY/backups"
(umask 077; docker exec "$DB" pg_dump --username=bouquet_owner --format=custom bouquet >"$COPY/backups/manual-trial.dump")
check "今の状態の写しを手で取る" test -s "$COPY/backups/manual-trial.dump"
OPERATIONS="$(sql 'SELECT count(*) FROM operation_entry')"

echo "ずれの確認（結束）"
sql "CREATE TABLE gap_save AS SELECT * FROM stock_change WHERE order_number = 'O000002';
     DELETE FROM stock_change WHERE order_number = 'O000002'" >/dev/null
bouquet check-orders
check "結束の行が無いと、終了番号 1" refused_saying "O000002 結束済みなのに、入荷分の記録がありません"
sql "INSERT INTO stock_change SELECT * FROM gap_save; DROP TABLE gap_save;
     UPDATE stock_change SET quantity = -3, quantity_after = quantity_before - 3 WHERE order_number = 'O000002'" >/dev/null
bouquet check-orders
check "本数が合わないと、終了番号 1" refused_saying "O000002 結束の記録の本数が、受注の材料の本数と合いません"
sql "UPDATE stock_change SET quantity = -4, quantity_after = quantity_before - 4 WHERE order_number = 'O000002'" >/dev/null
sql "INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)
     VALUES ('GAP1', 'O000001', 'BA001', $TODAY, 4)" >/dev/null
bouquet check-orders
check "出荷済みの受注に使用予定が残ると、終了番号 1" refused_saying "O000001 結束済みか出荷できずなのに、使用予定が残っています"
sql "DELETE FROM planned_use WHERE planned_use_id = 'GAP1';
     UPDATE stock_change SET order_number = 'O000004' WHERE order_number = 'O000002'" >/dev/null
bouquet check-orders
check "受付済みの受注に結束の行があると、終了番号 1" refused_saying "O000004 結束済みでないのに、結束の記録があります"
sql "UPDATE stock_change SET order_number = 'O000002' WHERE order_number = 'O000004'" >/dev/null
bouquet check-orders
check "元に戻すと、0 で終わる" succeeded_saying "ずれはありません"

echo "索引を落とした後の確認"
sql "DROP INDEX shop_order_could_not_ship_idx; DROP INDEX stock_change_order_idx" >/dev/null
bouquet check-orders
check "索引が無くても、ずれの確認が 0 で終わる（遅くなるだけ）" succeeded_saying "ずれはありません"
run docker exec -i "$DB" psql -U bouquet_owner -d bouquet -v ON_ERROR_STOP=1 \
  <"$COPY/src/main/resources/db/migration/V7__bundling_shipping_indexes.sql"
check "番号 7 の SQL を流し直して、索引を作り直す" succeeded
check "2 つの索引が有効に戻る" same \
  "$(sql "SELECT count(*) FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid WHERE c.relname IN ('shop_order_could_not_ship_idx', 'stock_change_order_idx') AND i.indisvalid")" 2

echo "Unit ⑥ の版へ通常の戻し"
bouquet rollback unit6base
check "Unit ⑥ の版に戻す" succeeded
check "戻した版が、番号 7 の表のままで起動する" is_ready
send /bundling
check "戻した版には、結束の画面がない" says "404 "
run visit "http://127.0.0.1:$PORT/orders/O000002"
check "戻した版で、結束済みの受注を読める" says "O000002"
bouquet check-orders
check "戻した版の、ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"

echo "索引まで完全に戻す"
docker stop "$APP" >/dev/null
BEFORE_ORDERS="$(sql "SELECT string_agg(order_number || ':' || status || ':' || version, ',' ORDER BY order_number) FROM shop_order")"
BEFORE_BUNDLED="$(sql "SELECT count(*) FROM stock_change WHERE kind = 'bundled'")"
BEFORE_REMAINING="$(sql "SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'LOT1'")"
sql "DROP INDEX shop_order_could_not_ship_idx; DROP INDEX stock_change_order_idx;
     DELETE FROM flyway_schema_history WHERE version = '7'" >/dev/null
bouquet rollback unit6base
check "Unit ⑥ の版を起動し直す" succeeded
check "2 つの索引が無い" same \
  "$(sql "SELECT count(*) FROM pg_class WHERE relname IN ('shop_order_could_not_ship_idx', 'stock_change_order_idx')")" 0
check "履歴の番号 7 の行が無い" same "$(sql "SELECT count(*) FROM flyway_schema_history WHERE version = '7'")" 0
check "受注、結束の行、入荷分の残りは、残っている" same \
  "$(sql "SELECT string_agg(order_number || ':' || status || ':' || version, ',' ORDER BY order_number) FROM shop_order") $(sql "SELECT count(*) FROM stock_change WHERE kind = 'bundled'") $(sql "SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'LOT1'")" \
  "$BEFORE_ORDERS $BEFORE_BUNDLED $BEFORE_REMAINING"
bouquet check-orders
check "ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"

echo "上げ直す"
BOUQUET_VERSION=unit7again bouquet upgrade
check "上げ直す" succeeded
check "表の変更があるため、写しが増える" same "$(backups)" 3
check "2 つの索引が作り直される" same \
  "$(sql "SELECT count(*) FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid WHERE c.relname IN ('shop_order_could_not_ship_idx', 'stock_change_order_idx') AND i.indisvalid")" 2
bouquet check-orders
check "ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"
AGAIN_CSRF="$(hidden "/bundling/shipping?shipDate=$DAY" _csrf)"
send /bundling/ship --data-urlencode "_csrf=$AGAIN_CSRF" --data-urlencode "shipDate=$DAY" \
  --data-urlencode "target=O000002:2"
check "O000002 を出荷できる" says "shippedCount=1"

echo "pg_dump と pg_restore（Unit ⑦）"
docker stop "$APP" >/dev/null
run docker exec -i "$DB" pg_restore --username=bouquet_owner --dbname=postgres \
  --clean --create --exit-on-error <"$COPY/backups/manual-trial.dump"
check "手で取った写しを入れる" succeeded
bouquet rollback unit7again
check "写しを取ったときの版で起動する" succeeded
check "入荷分の不変条件（received と initial を除く）が成り立つ" same \
  "$(sql "SELECT count(*) FROM stock_lot l WHERE l.remaining_quantity <> l.received_quantity + coalesce((SELECT sum(c.quantity) FROM stock_change c WHERE c.lot_id = l.lot_id AND c.kind NOT IN ('received', 'initial')), 0)")" 0
check "種類 bundled の行は、すべて受注番号を持つ" same "$(sql "SELECT count(*) FROM stock_change WHERE kind = 'bundled' AND order_number IS NULL")" 0
check "材料と結束の行の本数が、受注ごとに合う" same \
  "$(sql "SELECT count(*) FROM shop_order o WHERE o.status IN ('bundled', 'shipped') AND (SELECT coalesce(sum(-c.quantity), 0) FROM stock_change c WHERE c.order_number = o.order_number AND c.kind = 'bundled') <> (SELECT coalesce(sum(m.quantity), 0) FROM shop_order_material m WHERE m.order_number = o.order_number)")" 0
check "結束済み、出荷済み、出荷できずの受注に、使用予定がない" same \
  "$(sql "SELECT count(*) FROM planned_use p JOIN shop_order o ON o.order_number = p.order_number WHERE o.status IN ('bundled', 'shipped', 'could-not-ship')")" 0
check "写しを取ったときの状態に戻る（O000002 は結束済み）" same "$(sql "SELECT status FROM shop_order WHERE order_number = 'O000002'")" bundled
bouquet check-orders
check "ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"
check "操作の記録の件数が、写しのときと同じ" same "$(sql 'SELECT count(*) FROM operation_entry')" "$OPERATIONS"

fi

# ---- Unit ⑦ の版から Unit ⑧ に上げる（NFR14、個人情報の保護と控え） ----

contains() { [[ "$1" == *"$2"* ]]; }
PORT="${PORT:-$(free_port)}"

# 得意先を別のメールアドレスで登録する。Cookie 入れは作り直す。
shop_register_other() {
  rm -f "$COPY/customer-cookies"
  shop_send /shop/register --data-urlencode "_csrf=$(shop_hidden /shop/register _csrf)" \
    --data-urlencode "name=もう一人の お客" --data-urlencode "email=other-customer@example.com" \
    --data-urlencode "password=$SHOP_PASSPHRASE"
}

# 控えの置き場所の、いちばん新しい控え（.dump）の道。
newest_dump() { find "$COPY/backups" -name '*.dump' | sort | tail -n 1; }

# 保存場所に、つなぎの名前ごとの本数を問い合わせる。
connections() { sql "SELECT count(*) FROM pg_stat_activity WHERE application_name = '$1'"; }

echo "Unit ⑦ の版（個人情報の保護と控えの前）"
clean_up
mkdir -p "$COPY"
git -C "$ROOT" archive "$UNIT7" bouquet compose.yaml Dockerfile .dockerignore .env.example docker gradle gradlew \
  build.gradle.kts settings.gradle.kts gradle.lockfile buildscript-gradle.lockfile src/main src/healthCheck |
  tar -xf - -C "$COPY"
BOUQUET_VERSION=unit7base bouquet setup
check "Unit ⑦ の版を用意する" succeeded
check "Unit ⑦ の .env には、控えを読む使い手のパスワードがない" same "$(env_value DB_BACKUP_PASSWORD)" ""
use_port "$PORT"
bouquet create-admin sato 佐藤
TEMPORARY="$(printf '%s\n' "$OUTPUT" | sed -n 's/^仮のパスワード: //p')"
bouquet start
check "Unit ⑦ の版で起動する" succeeded
send /login --data-urlencode "_csrf=$(hidden /login _csrf)" \
  --data-urlencode "staffId=sato" --data-urlencode "password=$TEMPORARY"
send /password --data-urlencode "_csrf=$(hidden /password _csrf)" \
  --data-urlencode "newPassword=$PASSPHRASE" --data-urlencode "newPasswordAgain=$PASSPHRASE"
check "パスワードを決めて入る" says "303 "
TODAY="(now() AT TIME ZONE 'Asia/Tokyo')::date"
sql "INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at) VALUES ('S1', '花の市場', '03', 'sato', now());
     INSERT INTO item (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit, updated_by, updated_at)
     VALUES ('BA001', 'バラ 赤', 'S1', 3, 2, 100, 'sato', now());
     INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity, remaining_quantity, origin, purchase_number)
     VALUES ('LOT1', 'BA001', $TODAY - 1, $TODAY + 30, 1000, 1000, 'purchase', 'P000001');
     INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after, business_date, staff_id, recorded_at)
     VALUES ('CH1', 'LOT1', 'received', 1000, 0, 1000, $TODAY - 1, 'sato', now())" >/dev/null
send /basic-info/products/new --data-urlencode "_csrf=$(hidden /basic-info/products/new _csrf)" \
  --data-urlencode "productCode=HT001" --data-urlencode "name=春のブーケ" --data-urlencode "description=" \
  --data-urlencode "priceIncludingTax=3300" --data-urlencode "recipeItem=BA001" --data-urlencode "recipeQuantity=4"
check "Unit ⑦ の版で商品を登録する" says "saved=registered"
# 得意先 C1 の受注 3 件（O000001 から O000003）と、C2 の受注 1 件（O000004）。
shop_register
check "得意先 C1 を登録する" says "303 "
for OFFSET in 6 7 8; do
  shop_place_order "$(sql "SELECT $TODAY + $OFFSET")"
done
check "C1 の O000003 まで確定する" says "/shop/orders/O000003"
shop_register_other
check "得意先 C2 を登録する" says "303 "
shop_place_order "$(sql "SELECT $TODAY + 9")"
check "C2 の O000004 を確定する" says "/shop/orders/O000004"
sql "UPDATE shop_order SET delivery_date = $TODAY + 1, ship_date = $TODAY WHERE order_number IN ('O000001', 'O000002', 'O000003');
     UPDATE planned_use SET ship_date = $TODAY WHERE order_number IN ('O000001', 'O000002', 'O000003')" >/dev/null
DAY="$(sql "SELECT $TODAY")"
C1="$(sql "SELECT customer_id FROM customer WHERE email = '$(printf '%s' "$SHOP_EMAIL")'")"
C2="$(sql "SELECT customer_id FROM customer WHERE email = 'other-customer@example.com'")"
bouquet check-orders
check "Unit ⑦ の版で、ずれの確認が 0 で終わる（入れ物の受け渡し 1）" succeeded_saying "ずれはありません"
check "受注は 4 件" same "$(sql 'SELECT count(*) FROM shop_order')" 4

echo "Unit ⑧ に上げる"
TABLES_BEFORE="$(sql "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'")"
ORDERS_BEFORE="$(sql "SELECT string_agg(order_number || ':' || status || ':' || version, ',' ORDER BY order_number) FROM shop_order")"
rm -r "$COPY/src" "$COPY/docker"
copy_sources
BOUQUET_VERSION=unit8 bouquet upgrade
check "Unit ⑦ の版から上げる" succeeded
check ".env に DB_BACKUP_PASSWORD が足される" test "$(env_value DB_BACKUP_PASSWORD | wc -c)" -ge 32
check ".env は持ち主だけが読める" same "$(mode_of "$COPY/.env")" 600
check "表の変更があるため、写しが 1 つ" same "$(backups)" 1
check "写しは持ち主だけが読める" same "$(mode_of "$(newest_dump)")" 600
check "写しの一覧は、表の変更の番号 7 を持つ" contains "$(cat "$(newest_dump).json")" '"schemaVersion":7'
check "写しの種類は upgrade" contains "$(cat "$(newest_dump).json")" '"kind":"upgrade"'
check "控えの置き場所は持ち主だけが入れる" same "$(mode_of "$COPY/backups")" 700
check "求めの記録の置き場所は持ち主だけが入れる" same "$(mode_of "$COPY/ledger")" 700
check "表が 1 つ増える" same "$(sql "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'")" "$((TABLES_BEFORE + 1))"
check "版 8 が成功している" same "$(sql "SELECT success FROM flyway_schema_history WHERE version = '8'")" t
check "部分索引 4 つが有効" same \
  "$(sql "SELECT count(*) FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid WHERE c.relname IN ('shop_order_unerased_shipped_idx', 'shop_order_unerased_other_idx', 'operation_entry_personal_order_idx', 'operation_entry_personal_customer_idx') AND i.indisvalid")" 4
check "受注は変わらない" same "$(sql "SELECT string_agg(order_number || ':' || status || ':' || version, ',' ORDER BY order_number) FROM shop_order")" "$ORDERS_BEFORE"
check "bouquet_backup はログインでき、読める" same \
  "$(docker exec -e PGPASSWORD="$(env_value DB_BACKUP_PASSWORD)" "$DB" psql -h 127.0.0.1 -U bouquet_backup -d bouquet -tAc 'SELECT count(*) FROM shop_order')" 4
run docker exec -e PGPASSWORD="$(env_value DB_BACKUP_PASSWORD)" "$DB" psql -h 127.0.0.1 -U bouquet_backup -d bouquet -tAc "UPDATE shop_order SET message = 'x'"
check "bouquet_backup は書けない" refused
check "操作の記録は、個人情報の列だけ更新できる" same \
  "$(sql "SELECT has_column_privilege('bouquet_app', 'operation_entry', 'personal_content', 'UPDATE') AND NOT has_column_privilege('bouquet_app', 'operation_entry', 'operation_kind', 'UPDATE') AND NOT has_table_privilege('bouquet_app', 'operation_entry', 'DELETE')")" t
check "/health/ready が通る" is_ready
bouquet check-orders
check "ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"
check "動いている版は unit8" same "$(docker inspect --format '{{.Config.Image}}' "$APP")" "$IMAGE:unit8"
check "入れ物に U8 の命令の印がある" same "$(docker image inspect --format '{{ index .Config.Labels "bouquet.commands" }}' "$IMAGE:unit8")" u8

echo "控え"
bouquet backup
check "控えを取る" succeeded_saying "控えを作りました"
check "控えは 2 つ" same "$(backups)" 2
check "取りかけのファイルが残らない" same "$(find "$COPY/backups" -name '*.partial' | wc -l | tr -d ' ')" 0
check "控えは持ち主だけが読める" same "$(mode_of "$(newest_dump)")" 600
check "控えの一覧は、取った時点の受注の件数を持つ" contains "$(cat "$(newest_dump).json")" '"orderCount":4'
check "控えの表の一覧と、保存場所の表が合う" same \
  "$(docker exec -i "$DB" pg_restore --list <"$(newest_dump)" | grep -c 'TABLE DATA public')" \
  "$(sql "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE'")"
bouquet backup
check "手で取る控えは、同じ日でも取る（同じ日の控えを飛ばすのは、毎日の控えだけ）" succeeded_saying "控えを作りました"
check "手で取った控えは 3 つ" same "$(backups)" 3
# 別の処理が、同じ鍵のロックを持っている間に動かす（時間で狙わず、ロックを持たせて確かめる）。
KEY="$((0x626F757175657401))"
hold_lock() {
  docker exec "$DB" psql -U bouquet_owner -d bouquet -tAc "SELECT pg_advisory_lock($KEY), pg_sleep($1)" >/dev/null 2>&1 &
  HOLDER=$!
  local i
  for i in $(seq 1 50); do
    if [ "$(sql "SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND granted")" -ge 1 ]; then return 0; fi
    sleep 0.2
  done
  return 1
}
release_lock() {
  wait "$HOLDER" 2>/dev/null
  HOLDER=""
}
hold_lock 25
check "別の処理がロックを持つ" succeeded
bouquet backup --force
check "ロックを持つ間に取ろうとすると、断られる（終了番号 1）" refused_saying "ほかの処理が動いています"
check "断られたときは、控えが増えない" same "$(backups)" 3
release_lock

# 戻す確かめに使う控え。C1 を消す前（受注 4 件、出荷前）の状態。
RESTORE_SOURCE="$(basename "$(newest_dump)")"

echo "消す（出荷前の受注があるとき）"
ERASE="/customers/$C1/erasure"
not_redirected() { [ "${OUTPUT#303 }" = "$OUTPUT" ]; }
run visit "http://127.0.0.1:$PORT$ERASE"
check "出荷前の受注があると、消す画面は断り、受注を示す" says "O000001"
send "$ERASE" --data-urlencode "_csrf=$(hidden /basic-info/products/new _csrf)" \
  --data-urlencode "version=$(sql "SELECT version FROM customer WHERE customer_id = '$C1'")"
check "出荷前の受注があると、消さない" not_redirected
check "C1 の個人情報は残っている" same "$(sql "SELECT name IS NOT NULL AND anonymized_at IS NULL FROM customer WHERE customer_id = '$C1'")" t
run visit --get --data-urlencode "q=お客" "http://127.0.0.1:$PORT/customers"
check "C1 の「消す」が使える" says "$ERASE"

echo "消す（出荷した後）"
BUNDLE_CSRF="$(hidden "/bundling?shipDate=$DAY" _csrf)"
send /bundling/bundle --data-urlencode "_csrf=$BUNDLE_CSRF" --data-urlencode "shipDate=$DAY" \
  --data-urlencode "confirmed=true" --data-urlencode "target=O000001:1" --data-urlencode "target=O000002:1" \
  --data-urlencode "target=O000003:1"
check "C1 の 3 件を結束する" says "bundledCount=3"
send /bundling/ship --data-urlencode "_csrf=$BUNDLE_CSRF" --data-urlencode "shipDate=$DAY" \
  --data-urlencode "target=O000001:2" --data-urlencode "target=O000002:2" --data-urlencode "target=O000003:2"
check "C1 の 3 件を出荷する" says "shippedCount=3"
STOCK_CHANGES="$(sql 'SELECT count(*) FROM stock_change')"
SHIPPED_BEFORE="$(sql "SELECT string_agg(order_number || ':' || status || ':' || version, ',' ORDER BY order_number) FROM shop_order WHERE customer_id = '$C1'")"
run visit "http://127.0.0.1:$PORT$ERASE"
check "出荷した後の画面は、消す確かめを示す" says "name=\"version\""
send "$ERASE" --data-urlencode "_csrf=$(hidden "$ERASE" _csrf)" --data-urlencode "version=$(hidden "$ERASE" version)"
check "C1 の個人情報を消す" says "erasure=completed"
check "C1 の氏名、メールアドレス、パスワードの値が空になる" same \
  "$(sql "SELECT name IS NULL AND email IS NULL AND password_proof IS NULL AND anonymized_at IS NOT NULL AND NOT is_active FROM customer WHERE customer_id = '$C1'")" t
check "C1 の受注の個人情報が空になる" same \
  "$(sql "SELECT count(*) FROM shop_order WHERE customer_id = '$C1' AND (recipient_name IS NOT NULL OR recipient_address IS NOT NULL OR recipient_phone IS NOT NULL OR sender_name IS NOT NULL OR message IS NOT NULL)")" 0
check "C1 の操作の記録の個人情報が空になる" same \
  "$(sql "SELECT count(*) FROM operation_entry WHERE customer_id = '$C1' AND personal_content IS NOT NULL")" 0
check "受注の状態、版、数は変わらない" same \
  "$(sql "SELECT string_agg(order_number || ':' || status || ':' || version, ',' ORDER BY order_number) FROM shop_order WHERE customer_id = '$C1'")" "$SHIPPED_BEFORE"
check "入荷分の増減は変わらない" same "$(sql 'SELECT count(*) FROM stock_change')" "$STOCK_CHANGES"
check "C1 のログインの状態は使えない" same "$(sql "SELECT count(*) FROM customer_session WHERE customer_id = '$C1'")" 0
check "C2 の個人情報は残る" same "$(sql "SELECT name IS NOT NULL AND anonymized_at IS NULL FROM customer WHERE customer_id = '$C2'")" t
check "C2 の受注は残る" same "$(sql "SELECT recipient_name IS NOT NULL FROM shop_order WHERE order_number = 'O000004'")" t
send "$ERASE" --data-urlencode "_csrf=$(hidden /basic-info/products/new _csrf)" --data-urlencode "version=1"
check "同じ送信をもう一度すると、消した後だと断られる" not_redirected
check "求めのファイルは、断った分と消した分の 2 つ" same "$(find "$COPY/ledger/erasure" -name '*.jsonl' | wc -l | tr -d ' ')" 2
check "求めのファイルは、持ち主だけが読める" same "$(mode_of "$(find "$COPY/ledger/erasure" -name '*.jsonl' | head -n 1)")" 600
check "断った求めは 2 行、消した求めは 3 行" same \
  "$(for file in "$COPY"/ledger/erasure/*.jsonl; do wc -l <"$file" | tr -d ' '; done | sort | tr '\n' ' ')" "2 3 "
check "操作の記録は、断った分と消した分が 1 件ずつ" same \
  "$(sql "SELECT string_agg(operation_kind || ':' || count, ',' ORDER BY operation_kind) FROM (SELECT operation_kind, count(*) FROM operation_entry WHERE operation_kind LIKE 'customer.erasure%' GROUP BY 1) t")" \
  "customer.erasure-completed:1,customer.erasure-declined:1"
bouquet check-orders
check "消した後も、ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"

echo "道具の版"
run docker run --rm --entrypoint pg_dump "$IMAGE:unit8" --version
check "控えを取る道具は、保存場所と同じ 18 系" succeeded_saying "pg_dump (PostgreSQL) 18."
run docker run --rm --entrypoint pg_restore "$IMAGE:unit8" --version
check "戻す道具は、保存場所と同じ 18 系" succeeded_saying "pg_restore (PostgreSQL) 18."

echo "毎日の処理"
bouquet daily
check "1 日 1 回の処理が終わる" succeeded
hold_lock 25
bouquet daily
check "ロックを持つ間は、毎日の処理も断られる" refused_saying "ほかの処理が動いています"
release_lock
MAX_COMMAND=0
"$COPY/bouquet" daily >"$COPY/daily.out" 2>&1 &
DAILY_PID=$!
while kill -0 "$DAILY_PID" 2>/dev/null; do
  NOW_COMMAND="$(connections bouquet-command)"
  if [ "$NOW_COMMAND" -gt "$MAX_COMMAND" ]; then MAX_COMMAND="$NOW_COMMAND"; fi
  sleep 0.2
done
wait "$DAILY_PID"
check "命令の使う口は 3 本以内" test "$MAX_COMMAND" -le 3

echo "status と警告"
bouquet status
check "警告がなければ、status は 0 で終わる" succeeded
check "status に氏名もパスワードも出ない" test "${OUTPUT#*試しの お客}" = "$OUTPUT"
# 1 時間より前から止まっている求めを、1 つ作る（C1 の求めの 1 行目を、C2 のものに替える）。
COMPLETED_FILE="$(grep -l 'completed' "$COPY"/ledger/erasure/*.jsonl | head -n 1)"
STALLED_ID=0123456789abcdef0123456789abcdef
STALLED_FILE="$COPY/ledger/erasure/$STALLED_ID.jsonl"
head -n 1 "$COMPLETED_FILE" | sed -e "s/$C1/$C2/g" -e "s/$(basename "$COMPLETED_FILE" .jsonl)/$STALLED_ID/g" >"$STALLED_FILE"
chmod 600 "$STALLED_FILE"
python3 -c 'import os, sys, time; t = time.time() - 7200; os.utime(sys.argv[1], (t, t))' "$STALLED_FILE"
bouquet status
check "止まった求めがあると、警告して終了番号 1" refused_saying "止まっている求めがあります"
bouquet rollback unit7base
check "止まった求めがあると、前の版に戻さない" refused_saying "前の版には戻しませんでした"
check "戻さなかった版は、そのまま" same "$(current)" unit8
bouquet rollback --force-rollback unit7base
check "強制の指定なら、確かめを通さずに戻す" succeeded
check "強制で戻した記録が残る" test -s "$COPY/.bouquet/rollback-forced.log"
check "前の版（Unit ⑦）で動く" same "$(docker inspect --format '{{.Config.Image}}' "$APP")" "$IMAGE:unit7base"
check "前の版が、番号 8 の表のままで動く" is_ready
rm "$STALLED_FILE"
bouquet rollback unit8
check "どちらもなければ、通常の戻しで Unit ⑧ の版に戻れる" succeeded
check "Unit ⑧ の版で動く" same "$(docker inspect --format '{{.Config.Image}}' "$APP")" "$IMAGE:unit8"
check "動いている" is_ready
bouquet rollback unit7base
check "確かめに通れば、通常の戻しで前の版に戻れる" succeeded
bouquet rollback unit8
check "もう一度、Unit ⑧ の版に戻す" succeeded
bouquet check-orders
check "戻しの後も、ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"
STATUS_START="$SECONDS"
docker stop "$DB" >/dev/null
bouquet status
STATUS_SECONDS="$((SECONDS - STATUS_START))"
check "保存場所を止めても、status は終わる（読めた分の警告と理由を示す）" test -n "$OUTPUT"
check "保存場所を止めても、status は 15 秒以内に終わる（確かめの待ちは 2 秒）" test "$STATUS_SECONDS" -le 15
docker start "$DB" >/dev/null
until [ "$(docker inspect --format '{{.State.Health.Status}}' "$DB")" = healthy ]; do sleep 1; done
check "保存場所を起こすと、また使える" is_ready

echo "控えから戻す"
shop_place_order "$(sql "SELECT $TODAY + 10")"
check "C2 の O000005 を確定する（控えより後）" says "/shop/orders/O000005"
OPERATIONS_BEFORE_RESTORE="$(sql 'SELECT count(*) FROM operation_entry')"
restore_stage() { sed -n 's/.*"stage" *: *"\([a-z]*\)".*/\1/p' "$COPY/ledger/restore-marker.json" 2>/dev/null | head -n 1; }
wait_stage() {
  local i
  for i in $(seq 1 1200); do
    if [ "$(restore_stage)" = "$1" ]; then return 0; fi
    sleep 0.05
  done
  return 1
}
# 入れ物ができるまで待ってから、強制終了する。
kill_service() {
  local id i
  for i in $(seq 1 600); do
    id="$(docker ps -q --filter "label=com.docker.compose.project=$BOUQUET_PROJECT" --filter "label=com.docker.compose.service=$1")"
    if [ -n "$id" ]; then
      docker kill $id >/dev/null
      return
    fi
    sleep 0.05
  done
  return 1
}
staff_login() {
  rm -f "$COPY/cookies"
  send /login --data-urlencode "_csrf=$(hidden /login _csrf)" --data-urlencode "staffId=sato" --data-urlencode "password=$PASSPHRASE"
}

bouquet restore nothing.dump
check "控えの名前の形が違うと、断る" refused_saying "控えの名前の形"
bouquet restore bouquet-20000101-000000.dump
check "ない控えは、断る（何も変えない）" refused
check "断ったときは、印を作らない" test ! -e "$COPY/ledger/restore-marker.json"
bouquet start
check "断った後は、止めた画面を起動し直せる" succeeded
check "断ったときは、受注が残っている" same "$(sql 'SELECT count(*) FROM shop_order')" 5

echo "止める場所で強制終了（取り込みの途中）"
"$COPY/bouquet" restore "$RESTORE_SOURCE" >"$COPY/restore-killed.out" 2>&1 &
RESTORE_PID=$!
wait_stage restoring
check "印の段が restoring になる" succeeded
kill_service restore
wait "$RESTORE_PID"
KILLED_STATUS=$?
check "強制終了で、restore は失敗で終わる" test "$KILLED_STATUS" -ne 0
check "印の段は restoring のまま" same "$(restore_stage)" restoring
check "印は持ち主だけが読める" same "$(mode_of "$COPY/ledger/restore-marker.json")" 600
bouquet restore --continue
check "取り込みの途中なら、--continue は断り、同じ命令を案内する" refused_saying "同じ名前でもう一度"
bouquet restore "$RESTORE_SOURCE"
check "同じ命令をもう一度行うと、取り込みから戻し切る" succeeded_saying "戻しました"
check "戻す前の写しの一覧がある" test "$(grep -l '"kind":"before-restore"' "$COPY"/backups/*.json | wc -l | tr -d ' ')" -ge 1
check "戻す前の写しは、取り直さない（1 つだけ）" same "$(grep -l '"kind":"before-restore"' "$COPY"/backups/*.json | wc -l | tr -d ' ')" 1
check "印が消えている" test ! -e "$COPY/ledger/restore-marker.json"
check "控えのとき、受注は 4 件（O000005 は無い）" same "$(sql 'SELECT count(*) FROM shop_order')" 4
check "消した得意先は、消し直されている" same "$(sql "SELECT name IS NULL AND anonymized_at IS NOT NULL FROM customer WHERE customer_id = '$C1'")" t
check "消し直された C1 の受注に、個人情報がない" same \
  "$(sql "SELECT count(*) FROM shop_order WHERE customer_id = '$C1' AND recipient_name IS NOT NULL")" 0
check "C2 は残る" same "$(sql "SELECT name IS NOT NULL FROM customer WHERE customer_id = '$C2'")" t
check "休止は終わっている" same "$(sql 'SELECT is_suspended FROM service_state')" f
check "戻した後に動く" is_ready
check "入荷分の不変条件（received と initial を除く）が成り立つ" same \
  "$(sql "SELECT count(*) FROM stock_lot l WHERE l.remaining_quantity <> l.received_quantity + coalesce((SELECT sum(c.quantity) FROM stock_change c WHERE c.lot_id = l.lot_id AND c.kind NOT IN ('received', 'initial')), 0)")" 0
check "種類 bundled の行は、すべて受注番号を持つ" same "$(sql "SELECT count(*) FROM stock_change WHERE kind = 'bundled' AND order_number IS NULL")" 0
check "材料と結束の行の本数が、受注ごとに合う" same \
  "$(sql "SELECT count(*) FROM shop_order o WHERE o.status IN ('bundled', 'shipped') AND (SELECT coalesce(sum(-c.quantity), 0) FROM stock_change c WHERE c.order_number = o.order_number AND c.kind = 'bundled') <> (SELECT coalesce(sum(m.quantity), 0) FROM shop_order_material m WHERE m.order_number = o.order_number)")" 0
check "結束済み、出荷済み、出荷できずの受注に、使用予定がない" same \
  "$(sql "SELECT count(*) FROM planned_use p JOIN shop_order o ON o.order_number = p.order_number WHERE o.status IN ('bundled', 'shipped', 'could-not-ship')")" 0
check "写しを取ったときの状態に戻る（受注 4 件はすべて受付済み）" same "$(sql "SELECT count(*) FROM shop_order WHERE status = 'accepted'")" 4
bouquet check-orders
check "戻した後、ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"
run visit --output /dev/null --write-out '%{http_code} %{redirect_url}' "http://127.0.0.1:$PORT/customers"
check "戻した後、担当者のログインの状態は使えない（ログインの画面へ戻される）" says "/login"
shop_send /shop/orders/O000004
check "戻した後、得意先のログインの状態は使えない" test "${OUTPUT#200 }" = "$OUTPUT"
staff_login
check "担当者として入り直せる" says "303 "
shop_send /shop/login --data-urlencode "_csrf=$(shop_hidden /shop/login _csrf)" \
  --data-urlencode "email=other-customer@example.com" --data-urlencode "password=$SHOP_PASSPHRASE"
check "得意先 C2 として入り直せる" says "303 "
shop_place_order "$(sql "SELECT $TODAY + 10")"
check "控えより後に確定していた番号 O000005 は、使い回さない（次は O000006）" says "/shop/orders/O000006"

echo "止める場所で強制終了（消し直しと確かめの途中）"
"$COPY/bouquet" restore "$RESTORE_SOURCE" >"$COPY/restore-killed.out" 2>&1 &
RESTORE_PID=$!
wait_stage redoing
check "印の段が redoing になる" succeeded
kill_service redo
wait "$RESTORE_PID"
KILLED_STATUS=$?
check "強制終了で、restore は失敗で終わる" test "$KILLED_STATUS" -ne 0
check "印の段は redoing のまま" same "$(restore_stage)" redoing
bouquet restore --continue
check "--continue で、消し直しと確かめを終える" succeeded_saying "戻しました"
check "戻す前の写しは、この 2 回目の分と合わせて 2 つ" same "$(grep -l '"kind":"before-restore"' "$COPY"/backups/*.json | wc -l | tr -d ' ')" 2
check "印が消えている" test ! -e "$COPY/ledger/restore-marker.json"
check "休止は終わっている" same "$(sql 'SELECT is_suspended FROM service_state')" f
check "戻した後に動く" is_ready

echo "休止の間の全入口"
sql "UPDATE service_state SET is_suspended = true, reason = 'restore-redo'" >/dev/null
docker restart "$APP" >/dev/null
for i in $(seq 1 60); do
  if is_ready; then break; fi
  sleep 1
done
for path in /login /shop /orders /customers /bundling /basic-info/products /product-photos/1 /nothing-here; do
  run visit --output /dev/null --write-out '%{http_code}' "http://127.0.0.1:$PORT$path"
  check "休止の間、$path は 503" same "$OUTPUT" 503
done
run visit --output /dev/null --write-out '%{http_code}' "http://127.0.0.1:$PORT/health/live"
check "休止の間も、動いているかの確かめは通る" same "$OUTPUT" 200
sql "UPDATE service_state SET is_suspended = false, reason = NULL" >/dev/null
docker restart "$APP" >/dev/null
for i in $(seq 1 60); do
  if is_ready; then break; fi
  sleep 1
done
run get /login
check "休止を終えると、ログインの画面が開く" says "業務用ログイン"
staff_login
check "担当者として入り直せる" says "303 "

echo "外向きの通信を止める"
run docker run --rm --dns 192.0.2.1 --entrypoint getent "$IMAGE:unit8" hosts apt.postgresql.org
check "外の名前（apt.postgresql.org）が引けない状態になる" refused
export COMPOSE_FILE="compose.yaml:docker/test/compose.isolated.yaml"
bouquet backup --force
check "外へつながらなくても、控えを取れる" succeeded_saying "控えを作りました"
bouquet daily
check "外へつながらなくても、毎日の処理が終わる" succeeded
ISOLATED_SOURCE="$(basename "$(newest_dump)")"
bouquet restore "$ISOLATED_SOURCE"
check "外へつながらなくても、戻せる" succeeded_saying "戻しました"
unset COMPOSE_FILE
check "戻した後に動く" is_ready
staff_login
check "担当者として入り直せる" says "303 "

echo "U8 より前の控えから戻して、番号 8 を再び動かす"
UPGRADE_DUMP="$(grep -l '"kind":"upgrade"' "$COPY"/backups/*.json | head -n 1)"
check "この控えは、番号 7 までの表の変更しか持たない" contains "$(cat "$UPGRADE_DUMP")" '"schemaVersion":7'
UPGRADE_DUMP="$(basename "${UPGRADE_DUMP%.json}")"
bouquet restore "$UPGRADE_DUMP"
check "番号 7 までの控えを戻すと、番号 8 の表の変更をもう一度行って終わる" succeeded_saying "戻しました"
check "番号 8 の表の変更が、また当たっている" same "$(sql "SELECT success FROM flyway_schema_history WHERE version = '8'")" t
check "休止の表がある" same "$(sql 'SELECT count(*) FROM service_state')" 1
check "部分索引 4 つが有効" same \
  "$(sql "SELECT count(*) FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid WHERE c.relname IN ('shop_order_unerased_shipped_idx', 'shop_order_unerased_other_idx', 'operation_entry_personal_order_idx', 'operation_entry_personal_customer_idx') AND i.indisvalid")" 4
check "戻した後に動く" is_ready
bouquet check-orders
check "戻した後、ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"

echo "表まで完全に戻す（docs/operations.md の手順）"
docker stop "$APP" >/dev/null
run docker exec -i "$DB" pg_restore --username=bouquet_owner --dbname=postgres \
  --clean --create --exit-on-error <"$COPY/backups/$UPGRADE_DUMP"
check "番号 7 までの控えを、保存場所に入れる" succeeded
bouquet rollback --force-rollback unit7base
check "表が前の版のとき、確かめを通さず、前の版で起動し直す" succeeded
check "番号 8 の表（休止の表）が無い" same "$(sql "SELECT count(*) FROM pg_class WHERE relname = 'service_state'")" 0
check "履歴の番号 8 の行が無い" same "$(sql "SELECT count(*) FROM flyway_schema_history WHERE version = '8'")" 0
check "前の版が動く" is_ready
check "受注は、控えのときのまま（4 件）" same "$(sql 'SELECT count(*) FROM shop_order')" 4
bouquet check-orders
check "前の版で、ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"

echo "上げ直す"
BACKUPS_BEFORE="$(backups)"
BOUQUET_VERSION=unit8again bouquet upgrade
check "もう一度 Unit ⑧ に上げる" succeeded
check "表の変更があるため、先に写しを取る" same "$(backups)" "$((BACKUPS_BEFORE + 1))"
check "版 8 が成功している" same "$(sql "SELECT success FROM flyway_schema_history WHERE version = '8'")" t
check "休止の表がある" same "$(sql 'SELECT count(*) FROM service_state')" 1
check "動いている" is_ready
bouquet check-orders
check "ずれの確認が 0 で終わる" succeeded_saying "ずれはありません"

echo "待ち受けの口（Unit ⑧）"
check "画面は 127.0.0.1 だけで待つ" same "$(docker port "$APP")" "8080/tcp -> 127.0.0.1:$PORT"
check "保存場所は公開しない" same "$(docker port "$DB")" ""
check "版は 3 つに収まる" same "$(images | tr '\n' ' ')" "unit7base unit8 unit8again "

# ---- 終わり ----

bouquet stop
echo "./bouquet のテスト: 成功 ${PASSED}、失敗 ${FAILED}"
[ "$FAILED" -eq 0 ]
