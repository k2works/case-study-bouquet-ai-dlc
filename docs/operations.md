# 動かす手順

業務の仕組みを、手元の PC で動かす人のための手順である。命令はすべて、このフォルダで動かす。命令に失敗すると、理由と直し方を画面に示し、0 でない番号で終わる。

## 初めに知っておくこと

- **毎日の控えは自動では取らない。** PC が壊れると、データは戻せない。控えが要る日は、下の「写しを手で取る」を行う。
- 画面は、動かしている PC の中からだけ開ける。ほかの機器からは開けない。
- `.env`（パスワード）、`backups/`（得意先などの情報を含む写し）、`logs/`、`photos/` は、Git に入れず、人に渡さない。
- 商品の写真は、保存場所の中ではなく、`photos/` にファイルとして置く。`./bouquet` が作り、この PC の持ち主だけが読み書きできるようにする。中のファイルの名前を変えたり、手で消したりしない。商品から外れた写真は、31 日たつと仕組みが消す。

## 準備

要るもの: Docker Desktop、Java 25（JDK）、Git。初めの準備だけ、部品を取り込むためにネットにつながっている必要がある。

```sh
./bouquet setup
./bouquet create-admin sato 佐藤
./bouquet start
```

1. `setup` は、`.env` と入れ物を作り、表を用意する。パスワードは無作為に作る。`.env` があれば変えない。
2. `create-admin` は、最初の管理者を作り、仮のパスワードを画面に 1 回だけ示す。使えるのは 24 時間で、入った後に自分で決め直す。
3. `start` は、開く場所を示す。ふだんは `http://localhost:8080` である。

## ふだんの操作

| したいこと | 命令 |
|---|---|
| 起動する | `./bouquet start` |
| 止める（データは残る） | `./bouquet stop` |
| 版と、動いているかを見る | `./bouquet status` |
| 管理者の仮のパスワードを出し直す | `./bouquet reset-admin-password <担当者ID>` |

`status` は、動いていて確かめに成功していれば 0、そうでなければ 0 でない番号で終わる。

### 番号が使われていると言われたとき

`start` は、同じ番号を使っているものの名前を示し、起動しない。別の番号を使うには、`.env` の `APP_PORT` を書き換える（例: `APP_PORT=18080`）。使っているものを止める必要はない。

### 起動できないとき

60 秒以内に使えるようにならなければ、失敗を示す。理由は、画面に出た行と `logs/` で見る。保存場所の記録は `docker logs bouquet-pure-db-1` で見る。

## 確認用のデータと日付

注文と入荷の画面ができるまで、在庫予定を見るために使う。本物のデータがある単品には入れられない。

```sh
./bouquet check-data add BA001                     # 今日を初めの日として入れる
./bouquet check-data add BA001 --from 2026-04-01   # 初めの日を決めて入れる
./bouquet check-data remove BA001                  # 確認用のデータだけを消す
```

今日の日付を決めて確かめるときは、止めてから `./bouquet start --date 2026-04-01` で起動する。画面の上に、確認用の日付を使っていることが出る。次に `--date` なしで起動すると、本当の日付に戻る。

## 版を上げる

1. `./gradlew verify` と、GitHub の自動の確認が通っていることを見る。
2. 使っている人に、数十秒止まることを伝える。
3. `./bouquet upgrade` を動かす。

`upgrade` は次の順に進む。途中で失敗したら、前の版で起動し直し、0 でない番号で終わる。

1. 今のコードから、新しい版の入れ物を作る。版の名前は Git の番号の初めの 12 文字である。確定していない変更があれば、後ろに日時が付く。
2. 止める。
3. 表の変更があるときだけ、`backups/` に写しを取り、読めることを確かめる。写しを取れなければ、上げない。
4. 表を変え、新しい版で起動し、60 秒以内に使えるようになることを確かめる。

版は新しいものから 3 個、`upgrade` が取った写しは 5 個を残し、その前を消す。

## 前の版に戻す

`./bouquet status` で残っている版を見て、戻す。

```sh
./bouquet rollback <版>
```

表とデータはそのまま残る。1 つ前の版は、新しい表のままで動くように作ってある。

### 停止と写真のない版（`507e37f`）に戻したとき

| もの | 戻している間 | もう一度上げたとき |
|---|---|---|
| 停止した仕入先、単品、商品 | 停止を見分けない。一覧と選択肢に、使用中のものと同じように出る | 停止したままである |
| 停止した担当者 | 入れないままである | 入れないままである |
| 商品の写真 | 画面に出ない。商品を直しても消えない | また出る |
| 店の連絡先、担当者の管理、操作の記録の画面 | 使えない。データは残る | 残っている |

戻している間に、停止した仕入先や単品を新しく選ばないよう、使う人に伝える。

### 表まで戻す

新しい版が表の中身を壊したときだけ行う。**写しを取った後に入れたデータは失われる。** 先に、今の状態の写しを手で取っておく。`photos/` はそのまま使う。写しを取ってから 31 日の内なら、そのとき付いていた写真は残っている。

1. 仕組みだけを止める。保存場所は動かしたままにする。

   ```sh
   docker stop bouquet-pure-app-1
   ```

2. 写しを入れる。今の表をすべて消し、写しの内容で作り直す。

   ```sh
   docker exec -i bouquet-pure-db-1 pg_restore --username=bouquet_owner --dbname=postgres \
     --clean --create --exit-on-error < backups/bouquet-<日時>.dump
   ```

3. 写しを取ったときの版で起動する。新しい版で起動すると、表がもう一度変わる。

   ```sh
   ./bouquet rollback <版>
   ```

### 在庫予定と廃棄がない版（Unit ②、`5e7b334`）に戻したとき

3 番の表の変更（`V3`）は、増減の記録に「送信の印」の列と、読むための索引を足すだけである。前の版は、足した列を使わないため、新しい表のままで動く。

| もの | 戻している間 | もう一度上げたとき |
|---|---|---|
| 廃棄、修正、使い始めの登録の増減の行 | 表に残る。前の版の在庫予定は、残りの本数をそのまま使うため、同じ数で表示される | 変わらない |
| 今日の作業、在庫予定の一覧、廃棄の記録、廃棄率の画面 | 開けない（ページが見つからない） | また使える |
| 廃棄、修正の操作 | できない。データは残る | できる |

戻している間は、廃棄と修正を紙などに控え、上げた後に入れ直す。

### 発注と入荷がない版（Unit ③、`bf35954`）に戻したとき

4 番の表の変更（`V4`）は、発注の表（`purchase_order`）と、発注番号の数え場所の表（`purchase_number_counter`）を足すだけである。前の版は、この 2 つを使わないため、新しい表のままで起動する（知らない番号 4 が履歴にあっても止まらない）。

| もの | 戻している間 | もう一度上げたとき |
|---|---|---|
| 発注の表のデータ | 表に残る | 変わらない |
| U4 が置いた入荷予定 | 前の版の在庫予定に、そのまま出る | 変わらない |
| 発注、入荷の画面 | 開けない | また使える |
| 戻している間の発注、入荷 | できない。紙などに控え、上げた後に入れ直す | |

#### 発注の表まで完全に戻す

発注の表そのものを無くしたいときだけ行う。**発注の記録は失われる**（手順 1 の写しにだけ残る）。入荷分と増減は残る。

1. 先に、今の状態の写しを手で取る（「写しを手で取る」）。
2. 仕組みだけを止める（`docker stop bouquet-pure-app-1`）。
3. U4 が置いた入荷予定を外す。表を落とす前に行う。

   ```sh
   docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet \
     -c "DELETE FROM planned_arrival WHERE purchase_number IN (SELECT purchase_number FROM purchase_order)"
   ```

4. 2 つの表を落とす。

   ```sh
   docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet \
     -c "DROP TABLE purchase_order" -c "DROP TABLE purchase_number_counter"
   ```

5. 履歴の番号 4 の行を消す。

   ```sh
   docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet \
     -c "DELETE FROM flyway_schema_history WHERE version = '4'"
   ```

6. Unit ③ の版を起動して確かめる（`./bouquet rollback <Unit ③ の版>`。在庫予定が出ること）。

限り: 入荷待ちのまま入荷予定ごと外した発注の番号は、記録も入荷予定も残らないため、上げ直した後に再び使われることがある（古い入荷予定とは重ならない）。入荷済みの発注の番号は入荷分に残るため、再び使われない。

### 得意先と受注がない版（Unit ④、`f76d31b`）に戻したとき

5 番の表の変更（`V5`）は、得意先、ログインの状態、ログインの試行、受注、受注の材料、下書きの 6 つの表と、注文番号の連番（`order_number_seq`）を足す。前の版は、この 7 つを使わないため、新しい表のままで起動する。

| もの | 戻している間 | もう一度上げたとき |
|---|---|---|
| 得意先、受注、受注の材料のデータ | 表に残る | 変わらない |
| U5 が置いた使用予定（`O` で始まる注文番号） | 前の版の在庫予定に、そのまま出る（受注の分の花は、取り置かれたまま） | 変わらない |
| 得意先の画面（`/shop`） | 開けない（ページが見つからない） | また使える |
| 戻している間の注文 | 受けられない。得意先へは、人が別の方法で伝える | |
| 受注の状態の変更、受注の検索（S6）、仮のパスワード（S9） | 開けない | また使える |

#### 得意先と受注の表まで完全に戻す

表そのものを無くしたいときだけ行う。**得意先と受注の記録は失われる**（手順 1 の写しにだけ残る）。入荷分と増減は残る。

1. 先に、今の状態の写しを手で取る（「写しを手で取る」）。
2. 仕組みだけを止める（`docker stop bouquet-pure-app-1`）。
3. U5 が置いた使用予定を外す。表を落とす前に行う。`CHECK-` で始まる確認用の使用予定は、受注に対応しないため残る。

   ```sh
   docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet \
     -c "DELETE FROM planned_use WHERE order_number IN (SELECT order_number FROM shop_order)"
   ```

4. 6 つの表を、外部キーの向きの順に落とす。

   ```sh
   docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet \
     -c "DROP TABLE order_draft" -c "DROP TABLE customer_session" -c "DROP TABLE customer_login_attempt" \
     -c "DROP TABLE shop_order_material" -c "DROP TABLE shop_order" -c "DROP TABLE customer"
   ```

5. 連番を落とす。

   ```sh
   docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -c "DROP SEQUENCE order_number_seq"
   ```

6. 履歴の番号 5 の行を消す。

   ```sh
   docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet \
     -c "DELETE FROM flyway_schema_history WHERE version = '5'"
   ```

7. Unit ④ の版を起動して確かめる（`./bouquet rollback <Unit ④ の版>`。在庫予定が出ること、`planned_use` に U5 の `O` の番号が残っていないこと）。

限り: 完全に戻して上げ直すと、連番は 1 から始まる（`O000001`）。前の写しにある受注の番号と重なるため、写しの受注を見るときは、上げ直す前の写しを別に取っておく。

### 届け日の変更と取り消しがない版（Unit ⑤、`4630030`）に戻したとき

6 番の表の変更（`V6`）は、届け日の変更の履歴の表（`order_delivery_change`）を 1 つ足す。前の版は、この表を使わないため、新しい表のままで起動する。

| もの | 戻している間 | もう一度上げたとき |
|---|---|---|
| 変更した後の届け日、取り消した後の状態 | 受注の表に残る。前の版の画面にも、そのまま出る | 変わらない |
| 履歴のデータ | 表に残る（前の版は読まない） | 変わらない |
| 受注の画面の「届け日の変更」「取り消し」 | 出ない | また使える |
| 戻している間の変更と取り消し | できない。得意先へは、人が別の方法で伝える | |

#### 履歴の表まで完全に戻す

表そのものを無くしたいときだけ行う。**変更の履歴は失われる**（手順 1 の写しにだけ残る）。変更した後の届け日と、取り消した状態は、受注の表に残る。

1. 先に、今の状態の写しを手で取る（「写しを手で取る」）。
2. 仕組みだけを止める（`docker stop bouquet-pure-app-1`）。
3. 履歴の表を落とす。

   ```sh
   docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -c "DROP TABLE order_delivery_change"
   ```

4. 履歴の番号 6 の行を消す。

   ```sh
   docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet \
     -c "DELETE FROM flyway_schema_history WHERE version = '6'"
   ```

5. Unit ⑤ の版を起動して確かめる（`./bouquet rollback <Unit ⑤ の版>`。受注と使用予定の件数が戻す前と同じであること、`/health/ready` が 200 であること）。

限り: 完全に戻して上げ直すと、履歴は空から始まり、通し番号は 1 から始まる。取った写しから受注を戻したときだけ、前の履歴が戻る。

## 得意先の画面と受注の使い方

得意先は、`http://127.0.0.1:<番号>/shop/login` から入る（担当者の画面とは、Cookie も入口も別である）。流れは、登録、花束の一覧、花束を選んで届け日を暦から選ぶ、届け先を入れる、確かめの画面、確定、注文の履歴である。確定の前に、材料が足りない日は選べず、近い日が案内される。**この PC の中だけで動き、カード情報、メール、送信はない。** 得意先へは、人が連絡する。

| したいこと | 画面 | 見ること |
|---|---|---|
| 受注を探す | 「受注」（S6） | 注文番号、得意先の氏名、届け先の氏名、届け日、出荷日、状態で絞る。検索の語は記録に残らない |
| 受注の状態を変える | S6 の受注の詳細 | 移れる状態だけが選べる。ほかの人が先に変えたときは、読み直しの案内が出る |
| 得意先が入れなくなった | 「得意先」（S9）で氏名を探し、「仮のパスワードを出す」 | 仮のパスワードは、その 1 回の画面にだけ出る。本人へは、人が別の方法で渡す。期限が過ぎると使えない。本人の次のログインで、新しいパスワードを決めてもらう |

### 受注と使用予定のずれを確かめる

```sh
./bouquet check-orders
```

読み取りだけで、何も変えない。受注の材料と、在庫予定の使用予定の本数が合うかを、今日以降の分で比べる。合うと「受注 N件 と使用予定 N件 に、ずれはありません。」と出て、終了番号は 0 である。ずれると、ずれた注文番号を 1 行ずつ出し、終了番号は 1 で、記録に `order.reconciliation-gap`（エラー）が残る。`CHECK-` で始まる確認用の使用予定と、過去の日の分は比べない。

週に 1 回と、写しから戻した後に動かす。**表の変更（`./bouquet upgrade`、`migrate`）と同時に動かさない**（表がまだ変わりきっていないと、まちがったずれが出る）。ずれが出たら、その受注の材料と使用予定を見て、本人に相談する。

### 足した出来事の数え方（得意先と受注）

```sh
week | grep '"event":"order.rejected"' | cut -c10-19 | uniq -c                 # 日ごとの、断った注文（reason を見る）
week | grep '"event":"order.rejected"' | grep -c '"reason":"lock-timeout"'     # 待ちきれて断った数（cause、waited を見る）
week | grep '"event":"order.duplicate-submission"' | cut -c10-19 | uniq -c     # 日ごとの、二重の送信
week | grep '"event":"order.confirmed"' | cut -c10-19 | uniq -c                # 日ごとの、確定
week | grep '"event":"customer.login-failed"' | cut -c10-19 | uniq -c          # 日ごとの、ログインの失敗（kind を見る）
week | grep '"event":"customer.account-locked"' | cut -c10-19 | uniq -c        # 日ごとの、締め出し
week | grep '"event":"customer.registered"' | cut -c10-19 | uniq -c            # 日ごとの、登録
week | grep '"event":"passwords.verified"' | grep -cE '"waitMillis":[0-9]{4,}'  # 枠を 1 秒以上待ったパスワードの計算
```

`order.confirmed` の `millis` が確定の全体、`waitMillis` が門と接続の待ち、`txMillis` が取引の中の時間である（取引の中の平均は 0.1 秒以内が目安）。`order.rejected` の `reason` は、`invalid-input`、`changed-by-other`、`materials-not-available`、`lock-timeout`、`not-found` などで、氏名、住所、メールアドレス、パスワード、検索の語は、どの行にも入らない。目安は、締め出しが 1 日 3 件以上、`lock-timeout` が通常の場合に 1 件以上、確定が 2 秒を超えた警告が続くとき、である。

### 注文番号の使用量と表の大きさ

```sh
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT last_value, 999999 - last_value AS remaining FROM order_number_seq"
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT relname, reltuples::bigint FROM pg_class WHERE relname IN ('customer', 'shop_order', 'shop_order_material', 'customer_session', 'customer_login_attempt', 'order_draft')"
```

連番が 899999 を超えると、記録に `order.number-nearly-exhausted`（警告）が出る。`O999999` を使い切ると、`order.number-exhausted`（エラー）が出て、確定を断る。出たら、桁数の見直しを本人に相談する。ログインの試行とログインの状態が 100,000 行、下書きが 10,000 行を超えると、`sweep.backlog`（警告）が出る。

### 写しから戻した後の確かめ

写しから戻した後は、受注の番号が再び使われることがある（戻した連番は、写しを取った時点の値で、その後に確定した受注の番号が、再び使われうる。限り）。次の 5 つを確かめる。

1. 得意先の件数が、写しのときと同じである。
2. 受注の件数と状態が、写しのときと同じである。
3. `./bouquet check-orders` が、ずれなしで終わる。
4. `SELECT last_value FROM order_number_seq` が、受注の最大の番号以上である。
5. `/health/ready` が 200 で、`/shop/login` が開く。

写しの後に確定して失われた注文は、得意先から連絡を受けて、人が確かめる。

## 届け日の変更と取り消しの使い方

得意先から電話で頼まれたとき、社内の担当者が、S6 の受注の詳細（「受注」の一覧から開く）で行う。担当者なら、役割にかかわらず、だれでも使える。得意先へは、画面の知らせもメールも出ない。人が電話で伝える。

| したいこと | 手順 | 見ること |
|---|---|---|
| 届け日を変える | 詳細の「新しい届け日」を入れ、「変えられるか調べる」を押す。「変更できます。」と出たら「届け日を変更する」を押す | 調べる段では何も変わらない。範囲は今日の 2 日後から 90 日後。今の届け日と同じ日は変更にならない |
| 材料が間に合わない日に変えたい | 調べると、理由と、変更できる近い日（最大 3 つ）が出る。近い日を押すと、その日を調べ直す | 近い日を選んでも、確定するまでは何も変わらない |
| 注文を取り消す | 詳細の「この注文を取り消す」を押し、注文番号と得意先の氏名を確かめて「この注文を取り消す」を押す | 取り消すと、使用予定が外れ、材料は余りに戻る。理由は残らない。受付済み以外（結束済み、出荷済み、取り消し、出荷できず）は取り消せない |
| 変更の履歴を見る | 詳細の下の「届け日の変更の履歴」 | 前の届け日、新しい届け日、担当者の ID、時刻が新しい順に出る。読めないときは「履歴を読めませんでした。」と、その欄だけに出る |

ほかの人が先に変えていたとき（二重の送信、取り消しとの競合）は、「先に変わっています」と出て、何も変わらない。最新の状態を開き直して、もう一度行う。出荷日を過ぎて受付済みのままの受注も、同じ範囲で変更でき、取り消せる。

### 履歴と受注のずれを確かめる

`./bouquet check-orders` は、受注と使用予定の確かめに続けて、履歴も確かめる。最新の履歴の新しい届け日が受注の届け日と違うと「届け日の履歴と受注の届け日が合いません」、通し番号が 1 から続かないか、前の日が前回の新しい日と違うと「届け日の履歴の通し番号か前の日が続いていません」と、その注文番号を出す。終了番号は 1 で、記録に `order.reconciliation-gap` が残る。ずれがなければ、これまでと同じ「ずれはありません。」が出る。

履歴の件数と最大の通し番号は、次で見る。

```sh
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT count(*), max(change_no) FROM order_delivery_change"
```

### 足した出来事の数え方（届け日の変更と取り消し）

```sh
week | grep -c '"event":"order.delivery-changed"'            # 変更の数（orderNumber、staffId、millis）
week | grep -c '"event":"order.cancel-completed"'            # 取り消しの数（orderNumber、staffId、millis）
week | grep '"event":"order.change-rejected"' | cut -c10-19 | uniq -c   # 断った変更と取り消し（reason、millis）
week | grep '"event":"order.change-rejected"' | grep -c '"reason":"lock-timeout"'   # 待ちきれた数（cause、waited を見る）
week | grep '"event":"order.delivery-change-checked"' | grep -cE '"millis":[0-9]{4,}'  # 1 秒を超えた確かめ（outcome、nearCount、waitMillis）
```

`order.delivery-change-checked` の `outcome` は変更できるか（`changeable`、`not_changeable`、`out_of_range`、`same_date`、`not_accepted`）を示し、`waitMillis` が暦の門の待ちである。確かめが 3 秒を超えると警告になる。`order.delivery-changed` と `order.cancel-completed` の `millis` が全体、`waitMillis` が共通の門と接続の待ち、`txMillis` が取引の中の時間である（取引の中の平均は 0.1 秒以内が目安）。`order.change-rejected` には、`operation`（`change` か `cancel`）が入り、待ちきれなかったときは `cause` と `waitedMillis` も入る。`reason` は、`changed-by-other`、`transition-not-allowed`、`out-of-range`、`invalid-input`、`materials-not-available`、`lock-timeout` などである。どの行にも、氏名、住所、検索の語、単品の名前は入らない。目安は、`lock-timeout` が通常の場合に 1 件以上、確かめの警告が続くとき、である。

### 写しから戻した後の確かめ（届け日の変更）

上の「写しから戻した後の確かめ」に加えて、`./bouquet check-orders` が履歴も含めてずれなしで終わること、変更した受注の届け日が履歴の最新と合うことを確かめる。写しの後に行った変更と取り消しは失われるため、得意先から連絡を受けて、人が確かめる。

## 結束と出荷の使い方

結束の 1 回の上限 50 件 (出荷は 100 件) は暫定値で、事業責任者の確認待ちである。PC の負荷が高いと 50 件の結束は 1.5 秒の目標を超えることがあり、超えたら 2 回に分けて結束し、上限の見直しは事業責任者に相談する。

| したいこと | 画面 | 見ること |
|---|---|---|
| 今日結束する受注を決める | 結束と出荷（`/bundling`） | 商品ごとの作る数、単品ごとの合計、使う入荷分、材料が足りない受注 |
| 結束済みにする | 結束指示で受注を選び、確かめを通す | 「N 件を結束済みにしました。」。材料が足りないと全部断り、足りない単品と本数を示す |
| 出荷済みにする | 出荷（`/bundling/shipping`） | 結束済みの受注だけが出る。届け先と電話番号は、この画面にだけ出る |
| 出荷できずにする | 結束指示の「出荷できずにする」 | 出荷日の当日か過ぎた受付済みだけ。記録した後、得意先へ人が連絡する |
| 月ごとの件数を見る | `/bundling/could-not-ship-counts` | 出荷できずにした日の月ごと。月を選ぶと受注の一覧 |

出荷日の当日の 0 時（日本時間）を過ぎると、結束済みにはできず、出荷できずにするか、届け日を変えるか、取り消すかを選ぶ。出荷日を過ぎても出荷も出荷できずも記録がない受注は、今日の作業の「対応が必要」に出る。

### 結束の整合の確かめ

`./bouquet check-orders` が、結束の記録のずれも数える。結束済みなのに入荷分の記録がない、記録の本数が材料の本数と合わない、結束済みでないのに記録がある、結束済みか出荷できずなのに使用予定が残っている、の 4 種類で、ずれがあると終了番号 1 で受注番号を示す。ずれを見つけたら、直す前に写しを取り、人が確かめる。

### 写しから戻した後の確かめ（結束と出荷）

上の確かめに加えて、`./bouquet check-orders` が結束の整合も含めてずれなしで終わること、結束済みの受注の入荷分の残りが、入荷の本数から結束の本数を引いた数と合うことを確かめる。写しの後に行った結束と出荷は失われるため、現場の実際の状態と突き合わせて、人が確かめる。

### 結束と出荷の運用の確かめ

入荷分の不変条件（残り = 入荷した本数 + 在庫の増減の合計。`received` と `initial` の行を除く）は、次の SQL が 0 行を返すことで確かめる。

```sh
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -c \
  "SELECT l.lot_id FROM stock_lot l WHERE l.remaining_quantity <> l.received_quantity + coalesce((SELECT sum(c.quantity) FROM stock_change c WHERE c.lot_id = l.lot_id AND c.kind NOT IN ('received', 'initial')), 0)"
```

索引が有効かどうかは、次の SQL で 2 行が返ることで確かめる（`indisvalid` が `t`）。

```sh
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -c \
  "SELECT c.relname, i.indisvalid FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid WHERE c.relname IN ('shop_order_could_not_ship_idx', 'stock_change_order_idx')"
```

結束と出荷の待ちは、記録の出来事 `order.bundle-completed`（`laneWaitMillis` が結束の列の待ち、`waitMillis` が共通の門と単品の押さえの待ち、`txMillis` が取引の中の時間、`allocatedOrderCount` と `lockedItemCount`）と、`order.bundle-rejected`（`reason` が `lock-timeout` のときの `cause` が `gate`、`lock`、`connection`、`deadlock`）で見る。件数は、記録の行を出来事の名前で数える。ふだんの `lock-timeout` は 0 件のはずで、続けて出るときは、ほかの人の長い操作が結束の列や共通の門をふさいでいる。

上げている間（`BOUQUET_VERSION=<Unit ⑦ の版> ./bouquet upgrade`）は、アプリを止めるので画面は使えない。V7 を上げる時間は、規模のデータ（在庫の増減 34 万行、うち受注番号つき 24.7 万行、受注 4.3 万件）で 3 回の通しの測定の 9 回すべてが 0.5 から 1.1 秒（目安は 10 秒以内）だった。

#### 索引まで完全に戻す（Unit ⑥ の版へ）

通常の戻し（`./bouquet rollback <Unit ⑥ の版>`）で足りる。索引まで無くしたいときだけ行う。データ（結束済み、出荷済み、出荷できずの受注、種類 `bundled` の在庫の増減、入荷分の残り、操作の記録）は失われない。

1. 先に、今の状態の写しを手で取る（「写しを手で取る」）。
2. 仕組みだけを止める（`docker stop bouquet-pure-app-1`）。
3. 索引を 2 つ落とす。

   ```sh
   docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet \
     -c "DROP INDEX shop_order_could_not_ship_idx" -c "DROP INDEX stock_change_order_idx"
   ```

4. 履歴の番号 7 の行を消す。

   ```sh
   docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet \
     -c "DELETE FROM flyway_schema_history WHERE version = '7'"
   ```

5. Unit ⑥ の版を起動して確かめる（`./bouquet rollback <Unit ⑥ の版>`。2 つの索引が無いこと、履歴の番号 7 の行が無いこと、結束済みなどの受注と `bundled` の行と入荷分の残りが残っていること、`./bouquet check-orders` が 0 で終わること、`/health/ready` が 200 であること）。

限り: 索引を落とした後の `check-orders` は、結束の 4 つの確認が遅くなる（結果は同じ）。上げ直すと、索引は作り直される。

## 発注と入荷の使い方

| したいこと | 画面 | 見ること |
|---|---|---|
| 発注を記録する | 「発注」。または、今日の作業と在庫予定の不足の行の「この不足から発注する」 | 単品、必要な本数、入荷予定日。入力が止まると、余りと廃棄の見込みが出る。**仕入先へは何も送らない。** 結果の画面の仕入先と連絡先を見て、人が連絡する |
| 発注を取り消す | 発注の一覧の「取り消す」 | 確かめの小窓で、新しく生じる不足を見る。仕入先へは人が連絡する |
| 入荷を記録する | 「入荷」 | 入荷した日と本数。発注と違ってもよい。結果の画面で、予定との差と、新しく生じた不足を見る。**記録した入荷は直せない。** 間違えたときは、在庫数の修正で直す |
| 入荷予定日を変える | 「入荷」の「入荷予定日を変える」 | 確かめの小窓で、新しく生じる不足と廃棄の見込みの増減を見る |

仮の値が 3 つある。必要な本数の上限（100000 本）、発注番号の形（`P` と 6 桁。`P999999` が最大）、入荷予定日の上限（今日から 90 日先）。持ち主の確認はまだ取っていない。値は `PurchaseLimits` の 1 か所だけにある。

### 二重の送信と、待ちきれなかったとき

同じ送信の番号の 2 回目は、何も変えず、「すでに記録しました」と 1 回目の内容を示す。ほかの操作が続いていて待ちきれなかったときは、「ほかの操作が続いています。もう一度試してください。」と出て、入力は残る。何も変わっていない。

### 足した出来事の数え方（発注）

```sh
week | grep '"event":"purchase.rejected"' | cut -c10-19 | uniq -c            # 日ごとの、断った発注の操作（reason、cause を見る）
week | grep '"event":"purchase.duplicate-submission"' | cut -c10-19 | uniq -c # 日ごとの、二重の送信
week | grep '"event":"purchase.compare-skipped"' | cut -c10-19 | uniq -c      # 日ごとの、不足を比べられなかった入荷
week | grep '"event":"purchase.failed"' | cut -c10-19 | uniq -c               # 取引が途中で失敗した（stage と exception を見る）
```

`purchase.rejected` の `reason` が `lock-timeout` のときは、`cause`（`gate` は同時の操作が多い、`lock` は同じ単品の操作が長い、`deadlock`、`connection`）と `waited`（待った時間）を見る。個人の情報、仕入先の連絡先、送信の番号は残さない。`/health/ready` が通らないときは、記録の `health.failed` の `probe` に、読めなかった表（`purchase_order` など）の名前が出る。

### 発注番号の使用量

```sh
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT last_number, 999999 - last_number AS remaining FROM purchase_number_counter"
```

`P999999` を使い切ると、発注は記録できなくなる。残りが 1 万を切ったら、本人に相談する。

## 在庫の廃棄と修正の使い方

| したいこと | 画面 | 見ること |
|---|---|---|
| 期限が来た花を捨てた | 「在庫予定」から「廃棄の記録」 | 期限が過ぎたものが先に出る。本数を入れて「廃棄する」を押し、確かめの小窓で内容を見てから進む |
| 数え直したら本数が違った | 単品の「入荷分と在庫数の修正」 | 理由は「傷み」（減らすときだけ）か「数え違い」を選ぶ |
| 廃棄を間違えた | 廃棄した直後の「在庫数を直す」 | 取り消しはない。在庫数の修正で元の本数に戻す。どちらの記録も残る |
| 使い始めの在庫を入れる | 基本情報の「手元の在庫」 | 単品、入荷日、本数。1 回に 1 単品 |

廃棄率は「廃棄率の集計」で見る。期間の両端の日を含み、日本時間で数える。廃棄率は、期間に入荷した本数に対する、期間に廃棄と傷みで減らした本数の割合である。使い始めの在庫と数え違いは含めない。期間より前に入荷した分を捨てると、100% を超えることがある。入荷が 0 本の期間は「計算できません」と出る。

### 二重の送信

ボタンを 2 回押したり、画面を読み直して送り直したりしても、同じ送信の印の 2 回目は何も変えない。「すでに記録しました」と、1 回目の単品、本数、時刻が出る。本数が合わないと思ったときは、操作の記録で、廃棄と修正の行を見る。

### 足した出来事の数え方

```sh
week | grep '"event":"stock.rejected"' | cut -c10-19 | uniq -c            # 日ごとの、断った廃棄、修正、登録
week | grep '"event":"stock.duplicate-submission"' | cut -c10-19 | uniq -c # 日ごとの、二重の送信
week | grep '"event":"todo.source-failed"' | cut -c10-19 | uniq -c        # 日ごとの、今日の作業で読めなかった種類
```

`stock.rejected` の行には、操作（`operation`）と理由（`reason`）だけがある。個人の情報は残さない。`todo.source-failed` が続くときは、`kind` と `cause`（`timeout` は 1.5 秒で打ち切ったこと）を見る。今日の作業は、読めなかった種類だけに「読み込めませんでした」と出し、ほかは出す。

## 写しを手で取る

動かしたまま取れる。名前を `manual-` で始めると、`upgrade` は消さない。

```sh
mkdir -p backups
(umask 077; docker exec bouquet-pure-db-1 pg_dump --username=bouquet_owner --format=custom bouquet \
  > "backups/manual-$(date +%Y%m%d-%H%M%S).dump")
```

読めることを、次の命令で確かめる。表の名前が並べばよい。

```sh
docker exec -i bouquet-pure-db-1 pg_restore --list < backups/manual-<日時>.dump
```

PC の故障に備えるなら、できたファイルを別の場所にも置く。得意先の情報を含むため、置き場所に注意する。

### 写真の写し

上の写しにも、`upgrade` が取る写しにも、**写真は入らない**。毎日の控えの仕組みができるまでは、手で写す。データの写しと写真が食い違わないように、止めてから、同じ日のうちに両方を取る。

```sh
./bouquet stop
(umask 077; mkdir -p backups; cp -Rp photos "backups/photos-$(date +%Y%m%d-%H%M%S)")
./bouquet start
```

戻すときは、止めてから、写したフォルダの中身を `photos/` に写す。

```sh
./bouquet stop
cp -p backups/photos-<日時>/* photos/
./bouquet start
```

## 失敗を調べる

失敗の画面に出る問い合わせ番号（10 文字）で、`logs/` を探す。

```sh
grep -h '<問い合わせ番号>' logs/bouquet.*.json
```

`event` が `request.failed` の行に、失敗した画面（`route`）と、失敗の種類、起きた場所（`error`）がある。入力された値とパスワードは、記録に残さない。記録は 30 日、全体で 1 GB まで残る。

## 週に 1 回、見る数

続く 7 日の記録から数える。「気づく数」を超えたら、目標を破る前に調べる。

| 見る数 | 気づく数 | 目標や上限 | 初めに見ること |
|---|---|---|---|
| 仕組みの失敗の割合 | 0.3% | 0.5% 未満 | `request.failed` の行の `error` |
| 2 秒を超えた操作の割合 | 5% | 5% 未満 | 遅い行の `route` |
| 締め出しの数 | 1 日 3 件 | なし | 本人に、覚え違いかを聞く |
| 1 秒を超えた問い合わせ | 1 日 10 件 | なし | `query.slow` の行 |
| 記録の大きさ | 800 MB | 1 GB | 同じ行が繰り返していないか |
| 写真を置けなかった数 | 1 日 3 件 | 写真を選んだ保存の 1% 未満 | PC の空きと、`photos/` の権限 |
| 片付けで消せなかった写真 | 2 日続けて 1 枚以上 | 0 枚 | `photo.cleanup-finished` の行の `error` と、`photos/` の権限 |
| 管理者でない人が、管理者の画面を開こうとした数 | 1 日 3 件 | なし | 同じ行の `staffId`。権限の付け忘れかを本人に聞く |

```sh
week() { find logs -name 'bouquet.*.json' -mtime -7 -exec cat {} +; }
count() { week | grep -c "$1"; }

count '"event":"request.failed"'                                   # 失敗した操作
count '"event":"request.completed"'                                # 終わった操作
week | grep '"event":"request\.' | grep -cE '"durationMillis":([2-9][0-9]{3}|[0-9]{5,})'   # 2 秒以上の操作
week | grep '"event":"login.locked"' | cut -c10-19 | uniq -c       # 日ごとの締め出し
week | grep '"event":"query.slow"' | cut -c10-19 | uniq -c         # 日ごとの遅い問い合わせ
du -sh logs                                                        # 記録の大きさ
week | grep '"event":"photo.store-failed"' | cut -c10-19 | uniq -c # 日ごとの、写真を置けなかった数
week | grep '"event":"photo.cleanup-finished"' | grep -v '"failedCount":0[,}]'   # 消せない写真があった片付け
week | grep '"refusal":"admin-only"' | cut -c10-19 | uniq -c       # 日ごとの、管理者でない人の試み
count '"event":"photo.storage-unavailable"'                        # 起動のときに photos/ へ書けなかった数
```

失敗の割合は、失敗した操作 ÷（失敗した操作 + 終わった操作）である。`photos/` へ書けないまま起動したときは、写真のほかの仕事はできる。権限と空きを直せば、起動し直さなくても写真を保存できる。

## 月に 1 回、見る数

```sh
du -sh photos
```

5 GB を超えたら、見直す。商品 50 種なら 1 GB に収まる見込みである。多いときは、写真の差し替えが多すぎないかと、上の「消せない写真があった片付け」を見る。

## 速さを測る

```sh
./gradlew perfTest
```

ふだんの保存場所は使わず、測るための入れ物を作って捨てる。結果は `build/reports/performance/` に書かれる。目標を超えると失敗になる。

2026年12月20日に測った値（Intel Core i7-1068NG7、ほかの仕事も動いている状態。単品 100 種、受注 1 年分、操作の記録 10 万件のデータ）は次のとおりである。種類が同じ操作は、いちばん遅かったものを示す。

| 操作 | 95% の値 | 目標 |
|---|---|---|
| ログイン（10 人が始まりをそろえて） | 0.89 秒 | 2 秒以内 |
| 一覧とフォームの表示（10 人が同時に） | 0.22 秒 | 2 秒以内 |
| 仕入先、単品、商品の保存（10 人が同時に） | 0.18 秒 | 2 秒以内 |
| 日別の表 90 日（10 人が同時に） | 0.18 秒 | 2 秒以内 |
| 在庫予定 100 種 90 日の計算 | 0.11 秒 | 1 秒以内 |
| 停止、停止の解除、削除、店の連絡先の保存（10 人が同時に） | 0.19 秒 | 2 秒以内 |
| 担当者の操作。仮のパスワードを作るものを含む（10 人が同時に） | 0.68 秒 | 2 秒以内 |
| 操作の記録を探す（10 人が同時に） | 0.46 秒 | 2 秒以内 |
| 1,200 万画素の写真の保存（3 人が同時に） | 1.70 秒 | 2 秒以内 |
| 5,000 万画素の写真の保存（1 枚ずつ） | 1.89 秒 | 10 秒以内 |

1,200 万画素の写真は目標に近い。PC がほかの仕事で混んでいると、超えることがある。

パスワードの確かめは、1 回が中央の値で 160 ミリ秒である（範囲は 100 から 300 ミリ秒）。

## すべて消してやり直す

**データはすべて失われ、戻せない。** 写しが要るなら、先に取る。

```sh
./bouquet stop
docker volume rm bouquet-pure-db-data
rm -r .env .bouquet photos
./bouquet setup
```
