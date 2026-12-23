# U4 の動かす場所の仕様

もと: `nfr-design/` の 6 つの設計の文書、`functional-spec.md`、`components.md`、`contract-summary.md`（K1、K4、K5、K6、K10、K11）。U1 から U3 の仕様をそのまま使い、足すことだけを書く。コードの実物（`ConnectionPools.java`、`DatabaseMigration.java`、`HealthProbe.java`、`RequestFacts.java`、`docker/test/bouquet-test.sh`、`compose.yaml`）を読んで、設計の前提を確かめた結果を、「実物の確かめ」の節に残す。

## 見直しの記録（見直し 1 回目）

| 変えた点 | 前 | 後 | 理由 |
|---|---|---|---|
| 同時の門 | 設計になし（接続 20 本で待つ前提） | U1 の `runChangingStock`（8 件、待ち 5 秒）を通す。待ちの計算を 8 件と 5 秒でやり直した | 実物の `Transactions` が、在庫か予定を変える処理を、接続の前に門へ通す。U4 の書き込みはすべて該当する |
| 接続待ちとロック待ち、文の時間切れ | 接続待ち 6 秒、ロック待ち 6 秒（`SET LOCAL`）、文 8 秒（`SET LOCAL`） | 接続待ち 5 秒、ロック待ち 5 秒、文 10 秒。すべて U1 の既定のまま、U4 は設定しない | 門が書き込みを 8 件に絞るので、前に並ぶのは最大 7 件（3.5 秒）で、5 秒で足りる。U1 の定数と既存の試験を変えずに済む |
| 数え場所の最初の値 | `planned_arrival` の最大だけ | `planned_arrival` と `stock_lot` の最大の大きいほう。形で絞った後に数へ変換する | 入荷済みの発注の番号は入荷分にだけ残る |
| 行の割合の規則 | 1 つの規則に対象を足す | 規則を 2 つに分ける（`cicd-pipeline.md`） | 片方の高さが、もう片方の低さを隠さないため |
| 確かめ（`HealthProbe`） | 2 つの表の読み取りを足す | 1 つの文にまとめる（文の時間切れ 1 秒が全体の上限）。失敗の記録に `probe` を付ける。U4 の表だけの不具合でも全体が失敗する判断を明記 | 複数文の 1 秒の上限と、影響の範囲を決めるため |

上流の `nfr-design/reliability-design.md`、`nfr-requirements/reliability-requirements.md`（NFR7.10、NFR7.12、NFR7.14）、`tech-stack-decisions.md`、`observability-*` も、同じ内容に直し、それぞれの「見直しの記録」に残した。

## Deployment

| Facet | Choice | Rationale |
|---|---|---|
| compute model | U1 から U3 のまま。入れ物は `app` と `db` の 2 つ。新しい入れ物は足さない | 発注、入荷の計算も保存も `app` の中で行う。仕入先への自動の送信はなく（NFR6.4）、別の入れ物を要する仕事がない |
| networking topology | U1 のまま。`127.0.0.1` の 1 つの口だけ。外へのつなぎを作らない | 口を足さない（NFR6.4）。メールも仕入先への送信も作らない（FR5.5） |
| storage | 足さない。発注は U1 と同じ PostgreSQL の表 2 つ（番号 4 の変更）。入荷予定、入荷分、増減は U1 の表のまま | 新しい置き場所を作らない。控えと戻しは U1 の命令が取る写しに入る（NFR9.10） |
| environments | U1 のまま（この PC だけ。自動の配置はしない）。測定は、その都度作って捨てる規模のデータを使う | `team.md` の配置の方針。ふだんのデータに触らない |
| IaC | `compose.yaml`、`Dockerfile`、`./bouquet` は変えない | U4 は動かす場所の設定を変えない。変えるのは、表の変更（V4）と、確かめ用の読み取りの追加（`HealthProbe`）だけ。接続の組、同時の門の値は変えない |
| resource sizing | `app` のメモリ 1,536 MB、`db` のメモリ 1 GB のまま。`db` の `max_connections` は 50 のまま | 発注の取引は小さい。接続は、`app` の主の組が 20、表の変更の組が 5（起動の間だけ）、確かめの組が 1 で、最大 26 本。写しの命令と合わせても 50 に収まる。書き込みは同時の門で 8 件に絞られる |

## Infrastructure Services

| Service | Role | Configuration | Notes |
|---|---|---|---|
| PostgreSQL 18 | database | 設定は U1 のまま。表の変更を 1 つ（番号 4、`V4__purchase_orders.sql` 想定）足す。下の「表の変更（番号 4）」 | 表を 2 つ足し、U1 の表（入荷予定、入荷分、増減）は変えない |
| 同時の門 | 発注、入荷、取り消し、日付変更の書き込み | U1 の `Transactions.runChangingStock`（同時 8 件、空きを待つのは 5 秒）を通す。4 つの書き込みは、必ずこれで始める。値は変えない | 接続を取る前に効く。8 件の中にいる間は、ロックを待っていても枠を持つ。待てなかった要求は `BusyException` になり、U4 の入口が `lock-timeout`（原因 `gate`）に写して画面に返す（U1 の 503 の失敗の画面に流さない）。U3 の廃棄、修正と門を共有する |
| 接続の組（主） | 書き込みと、読み取り | U1 のまま。20 本、接続待ち 5 秒（`ConnectionPools.java` の `MAIN_CONNECTIONS`、`CONNECTION_WAIT_MILLIS`）。変えない | 前の版にあった「接続待ちを 6 秒に変える」は取り下げた。書き込みは門で 8 件に絞られ、20 本を使い切らない。変えないので、`DatabaseSchemaTest.limitsConnectionsAndWaiting`（5,000 ミリ秒と表示名「空きを 5 秒」）も、U1 から U3 の画面の失敗の出方も、変わらない |
| ロックの待ち | 発注、入荷、取り消し、日付変更の取引 | 接続の初期設定の `lock_timeout = 5s` のまま。U4 は設定しない | 門の中の前の最大 7 件 × 0.5 秒 = 3.5 秒に収まる。待ちきれたら `lock-timeout`（原因 `lock`） |
| 取引の文の時間切れ | 発注、入荷、取り消し、日付変更の取引 | 接続の初期設定の `statement_timeout = 10s` のまま。U4 は設定しない | ロック待ち 5 秒の後の取引の中（上限 0.5 秒）が収まる上限として足りる。`socketTimeout`（15 秒）より短い |
| 読み取りの文の時間切れ | 見込み、前後の不足の読み取り、S2 の未入荷 | 1.5 秒。取引の外で、`Transactions.readWithin`（U1。取引の外でだけ使う決まり）に、U3 と同じ値で付ける | 取引の中では使わない（`readWithin` は取引の中で呼ぶと `IllegalStateException`）。門を通らず、接続 20 本のうちの 1 本を短く使う |
| 確かめ用の接続（健康確認） | 動いているかの確かめ | 1 本、待ち 1 秒、文 1 秒のまま。更新と 2 つの表の読み取り（各 `LIMIT 1`）を 1 つの文にまとめ、文の時間切れ 1 秒が全体の上限になる（NFR10.15）。下の「確かめの拡張」 | 主の組が詰まっても確かめられる、U1 の作りを変えない |
| キャッシュ、待ち行列、CDN、負荷の振り分け | なし | 作らない | U1 から U3 と同じ理由 |

### 確かめの拡張（`HealthProbe`）

- **作り**: 今の `isReady` は 1 文の `UPDATE health_probe ... RETURNING` である。ここに、U4 の 2 つの表の読み取りを足す。全体の 1 秒を守る手段は、**1 つの文にまとめる**ことに決める（文の時間切れは文ごとに効くので、3 文に分けると合計が 1 秒を超えうる。1 文なら、文の時間切れ 1 秒がそのまま全体の上限になる）。形は、更新を `WITH` で包み、同じ文の中で 2 つの表を `LIMIT 1` で読む（`WITH p AS (UPDATE health_probe … RETURNING true) SELECT p.*, EXISTS (SELECT 1 FROM purchase_order LIMIT 1), (SELECT 1 FROM purchase_number_counter LIMIT 1) …` の擬似コード）。通常は数ミリ秒。
- **失敗の記録**: 1 文にまとめると、どの読み取りで失敗したかがその文だけでは分からない。そこで、確かめが失敗したときだけ、同じ 1 本の接続で、3 つの読み取りを 1 つずつ試し（各 1 秒）、失敗した対象を `health.failed` の `probe`（`health_probe`、`purchase_order`、`purchase_number_counter`）に付ける。今の記録に欄を 1 つ足すだけで、記録の様式は変えない。成功のときは、この追加の確かめを行わない。
- **影響の範囲（意図した判断）**: U4 の表だけが読めないとき（権限の欠け、表の欠け）も、`/health/ready` は失敗し、U1 から U3 の画面も「つながらない」になる。これは意図した判断とする。この PC の 1 つの仕組みで、番号 4 の表は、上げた後は全体が前提とする（表の変更が途中で失敗した状態で、一部だけ動かさない）。U4 の表だけの不具合を、全体に出さず分けたい場合は、確かめを 2 段（U1 の確かめと U4 の確かめ）に分ける案があるが、確かめの入口が増えるため採らない。

## 表の変更（番号 4）

`./bouquet upgrade` が、未適用の変更の件数を数え、あれば先に写しを取る（失敗したら上げない）。U1 から U3 と同じ。

| 内容 | 上げるとき | 戻すとき |
|---|---|---|
| `purchase_order`（発注。控え、状態、入荷した日と本数、入荷分の番号、版、送信ごとの番号 2 つ） | 表と、主キー（発注番号。`COLLATE "C"`）を作る。形だけの制約（`^P[0-9]{6}$`、状態、received の両方向の制約。NFR3.18）。数の上限は入れない（Java にだけ置く） | 通常の戻し（`./bouquet rollback <版>`）では、表を残す。U3 の版は、この表を使わない。完全に戻すときだけ、下の手順で表を落とす |
| `purchase_order` の索引 | 状態と発注番号（降順）、状態と入荷予定日と発注番号（S2 の未入荷）、単品、送信ごとの番号 2 つ（空でないものだけの一意） | 表とともに消える |
| `purchase_number_counter`（1 行だけ） | 表を作り、最初の 1 行を入れる。値は、U1 の `planned_arrival` と `stock_lot`（入荷分。`purchase_number` に番号が残る。一意の制約はない）に残っている、`^P[0-9]{6}$` の形の発注番号の数の最大の大きいほう（なければ 0）。数への変換は、形で絞った後に行う（`CASE WHEN purchase_number ~ '^P[0-9]{6}$' THEN CAST(substr(purchase_number, 2) AS integer) END` の最大） | 完全に戻すときに落とす |
| 権限 | アプリのための権限（`bouquet_app`）。`purchase_order` は SELECT、INSERT、UPDATE。`purchase_number_counter` は SELECT、UPDATE。DELETE は付けない | 表とともに消える |

### 戻し方は 2 つ

| 戻し方 | いつ使う | 手順 | 残るもの |
|---|---|---|---|
| 通常の戻し | U4 の版が使えず、U3 の版で動かしたい | `./bouquet rollback <U3 の版>`（U1 から U3 のまま。表は戻さない） | 発注の表、数え場所の表、U4 が置いた入荷予定。U3 の版は `DatabaseMigration` が `ignoreMigrationPatterns("*:future")` を持つので、知らない番号 4 が履歴にあっても起動する（実物の確かめの結果。入れ物の段で起動して確かめる）。U3 の版の在庫予定には、U4 が置いた入荷予定がそのまま出る（発注の画面は無い） |
| 完全に戻す | 発注の表そのものを無くしたい（手順書に書く） | 1 先に写しを取る。2 仕組みを止める。3 `DELETE FROM planned_arrival WHERE purchase_number IN (SELECT purchase_number FROM purchase_order)`（表を落とす前に行う）。4 2 つの表を落とす（権限は表とともに消える）。5 `flyway_schema_history` の番号 4 の行を消す。6 U3 の版を起動して確かめる | 発注の記録は失われる（1 の写しにだけ残る）。U1 の入荷分、増減は残る |

上げ直したとき、数え場所の最初の値は、残っている入荷予定と入荷分の最大の発注番号の数以上になる（上の「内容」）。完全に戻した後に残った入荷予定、入荷済みの発注の入荷分の番号と、新しい番号が重ならない。

**限り（手順書に明記する）**: 完全に戻すと、発注の記録が失われる。入荷待ちのまま入荷予定ごと外した発注の番号は、記録も入荷予定も残らないので、上げ直した後に再び使われうる（古い入荷予定とは重ならない）。入荷済みの発注の番号は、入荷分に残るので、再び使われない。

## 人が使う命令

新しい命令は足さない。`upgrade`、`rollback` は変えない。手順書（`docs/operations.md`）に次を足す。

- 発注と入荷の画面の使い方。二重の送信で「すでに記録しました」と出ること、「ほかの操作が続いています。もう一度試してください。」が出たらもう一度送ること
- 「U3 の版（`bf35954`）に戻したとき」の表（廃棄、修正の表と同じ書き方）
- 発注の表まで完全に戻す手順（6 つ）。先に写しを取ること、発注の記録が失われること
- ログの数え方の例（下の `monitoring-design.md`）

## 今動いている仕組みへの影響

この PC で本人が動かしている仕組みは、作業の間は変えない。④が使えるようになるのは、本人が `./bouquet upgrade` を動かしたときである。上げるとき、未適用の変更が 1 件（番号 4）あるので、写しを 1 つ取る。

## 実物の確かめ（設計の前提）

設計の前提としていた、コードの実物の確かめ。

| 確かめた点 | 結果 | 設計への反映 |
|---|---|---|
| **同時の門**（見直し 1 回目で追加） | `Transactions.runChangingStock` は、在庫か予定を変えるまとまりを、接続を取る前に `ConcurrencyLimit`（`STOCK_CHANGES = 8`、`STOCK_CHANGE_WAIT = 5s`。順番どおりの待ち）に通す。「在庫か予定を変えるまとまりを始める部品は、必ずこれを使う」と書かれている。始まっている取引の中では、門を通らずに加わる。待てなければ `BusyException`（`SystemFailure` は 503） | U4 の 4 つの書き込みは、入荷分、入荷予定、増減を変えるので、必ず `runChangingStock` で始める。同時に取引へ入れるのは 8 件。待ちの計算は、接続 20 本ではなく、この 8 件と 5 秒で行う（`nfr-design/reliability-design.md` の「同時の門」）。`BusyException` は、U4 の入口が受け、`lock-timeout`（原因 `gate`）に写す。監視と画面は `monitoring-design.md` |
| 主の組の本数と接続待ち | `MAIN_CONNECTIONS = 20`、`CONNECTION_WAIT_MILLIS = 5_000`（表の変更の組と共通） | 変えない（前の版の「6 秒に改める」は取り下げた）。書き込みは門で 8 件に絞られ、接続待ちが U4 の書き込みで起きにくい |
| 接続の初期設定 | `lock_timeout = '5s'`、`statement_timeout = '10s'`、`idle_in_transaction_session_timeout = '30s'` | U4 は設定を足さない。ロック待ち 5 秒、文 10 秒をそのまま使う |
| 既存の試験 | `DatabaseSchemaTest.limitsConnectionsAndWaiting`（`src/integrationTest`）が、主の組の接続待ち 5,000 ミリ秒、表示名「空きを 5 秒」を固定する | 接続待ちを変えないので、この試験は変わらない。主の組の定数を分ける作業も不要になった |
| U1 の単品の押さえが、自分で `lock_timeout` を設定するか（`reliability-design.md` の未決） | コードの全体を検索して、`lock_timeout` を設定する箇所は `ConnectionPools.java` だけだった。単品の押さえは設定しない | 接続の初期設定の 5 秒が、そのまま効く。Code Generation では、ロックを 6 秒保つ操作を割り込ませて、5 秒で `lock-timeout`（原因 lock）になることを試験で確かめる |
| U1 の要求の記録が、問い合わせの文字列を残すか（`performance-design.md` の未決） | 残す（`RequestFacts.begin` が場所に `?` 以降を含める） | 前の不足のクエリ（単品コード、日付、本数だけ）が記録に残る。個人の情報ではないので許す（NFR4.9）。4 KB 以内（NFR1.23）なので、記録 1 行の大きさも限られる |
| 前の版の起動の可否 | `DatabaseMigration` が `ignoreMigrationPatterns("*:future")` | U3 の版は、番号 4 の履歴があっても起動する。通常の戻しが成り立つ |
| 遅い問い合わせの記録 | `ObservedDataSource` が 1 秒を超える問い合わせを警告で出す（`SLOW_QUERY`） | U4 の表の問い合わせも、同じ仕組みで記録される。新しい仕組みは足さない |
| 確かめの 1 本 | `HealthProbe` は、確かめ専用の 1 本で `health_probe` の 1 行を更新する | 発注の表と数え場所の表の読み取り（1 行ずつ、SELECT）を足す。権限は番号 4 で付く |

## Shared Infrastructure

| Shared Resource | Owner Unit | Consumer Units | Access Boundary |
|---|---|---|---|
| 発注の表（`purchase_order`）、数え場所の表 | U4 | U5（入荷待ちの本数を K6 で読む）、U7、U8（控えと戻しの確かめ） | 書くのは U4 の purchasing の入口だけ。U5 以降は表を直接読まず、K5、K6 を通す。U8 は自分の命令で件数と 1 対 1 の対応を確かめる |
| 入荷予定、入荷分、増減の表 | U1 | U3、U4、U5、U7 | U4 は K5（`putPlannedArrival`、`removePlannedArrival`、`receiveLot`）だけで書く。表を直接書かない |
| 接続の組（主）20 本、接続待ち 5 秒、同時の門（8 件、待ち 5 秒） | U1 | U2 から U8 | 値は U1 のまま。U4 は変えない。門は、在庫と予定を変える U3、U4（と今後の U5 以降の書き込み）が共有する。変えるときは全体への影響を確かめる |
| PostgreSQL と、表の変更の番号 | U1 | U2 から U8 | U1 の決まりのまま。U4 は番号 4 を使う |
| 入れ物のメモリ | U2 | U3 から U8 | U4 は増やさない |
