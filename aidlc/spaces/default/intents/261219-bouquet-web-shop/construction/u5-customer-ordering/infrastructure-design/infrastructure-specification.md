# U5 の動かす場所の仕様

もと: `nfr-design/` の 5 つの設計の文書と `logical-components.md`、`functional-spec.md`、`components.md`、`contract-summary.md`（K1、K4、K5、K7、K8、K9、K10、K11）。U1 から U4 の仕様をそのまま使い、足すことだけを書く。コードの実物（`ConnectionPools.java`、`Transactions.java`、`Passwords.java`、`HealthProbe.java`、`DatabaseMigration.java`、`V4__purchase_order.sql`、`afterMigrate.sql`、`compose.yaml`、`Dockerfile`、`bouquet`、`docker/test/bouquet-test.sh`、`build.gradle.kts`）を読んで、設計の前提を確かめた結果を「実物の確かめ」の節に残す。

## U4 の前例から確かめたこと

| U4 で出たこと | U5 での扱い |
|---|---|
| 同時の門（8 席、待ち 5 秒）の見落とし | 最初から書く。確定は、確定専用の門 `OrderGate`（6 席、待ち 5 秒）を通した後、U1 の `runChangingStock`（8 席、待ち 5 秒）を通す。待ちの計算は、接続 20 本ではなく、この 6 席と 8 席と 5 秒で行う。下の「同時の門と接続」 |
| `BusyException` の対応 | 実物の `Transactions` が出す `BusyException` は `SystemFailure`（503）なので、そのままでは社内の「つながらない」の画面になる。得意先の入口（`customerweb`）が受け、`lock-timeout`（原因 `gate`）に写して、得意先向けの枠で入力を残したまま返す。`OrderGate` の待ちきれも同じ。社内の S6、S9 は社内の入口が同じ写しを行う。下の「`BusyException` の対応」 |
| `calculationCoverage` は `element = "PACKAGE"` と `includes` が要る | U5 の計算の部分を、別の規則として足す（`cicd-pipeline.md`）。`classDirectories` の `include` にも足さないと規則が何も見ずに通る |
| 上げ下げ（U4 から U5）と、控えから戻した後の連番 | 下の「表の変更（番号 5）」と、`cicd-pipeline.md` の入れ物の確かめ（11 手順） |
| 公開前の見直し | 「やらないこと」の節に、やらないと明記する |
| 測っていない値 | 「未測定の値」の節に、すべて並べる |

## Deployment

| Facet | Choice | Rationale |
|---|---|---|
| compute model | U1 から U4 のまま。入れ物は `app` と `db` の 2 つ。新しい入れ物は足さない | 得意先の入口、確定、掃除の実行役は、すべて `app` の中の 1 つの JVM で動く。メール、外への送信、別の入れ物を要する仕事がない（NFR6.5） |
| networking topology | U1 のまま。`127.0.0.1:${APP_PORT}` の 1 つの口だけ。`/shop/**` も同じ口で受ける。外へのつなぎを作らない | ほかの機器へ開く口を足さない（NFR6.5）。得意先は、この PC の中のブラウザから使う |
| storage | 足さない。新しい表 6 つと連番 1 つは、U1 と同じ PostgreSQL の中（番号 5 の変更）。写真の置き場所は変えない | 新しい置き場所を作らない。控えと戻しは、U1 の命令が取る写しにすべて入る（NFR9.11） |
| environments | U1 のまま（この PC だけ。自動の配置はしない）。測定は、その都度作って捨てる規模のデータを使う | `team.md` の配置の方針。ふだんのデータに触らない |
| IaC | `compose.yaml`、`Dockerfile` は変えない。`./bouquet` に確認用の命令 `check-orders` を 1 つ足す（読み取りだけ）。変えるのは、表の変更（V5）、確かめ用の読み取りの追加（`HealthProbe`）、パスワードの確かめの同時の数（コードの定数） | 動かす場所の設定は変えず、命令を 1 つだけ足す。口、入れ物、環境変数、秘密の値を足さない |
| resource sizing | `app` のメモリ 1,536 MB、`db` のメモリ 1 GB のまま。`db` の `max_connections` は 50 のまま | 実物の `compose.yaml` は `app` が 1,536 MB（`mem_limit: 1536m`）。ヒープの上限は、`MaxRAMPercentage=40` で約 614 MiB。パスワードの確かめの同時の数は、このヒープに収まる値に決める（下の「パスワードの確かめの枠」）。メモリを増やすのは、測定で収まらず、本人に相談してからにする |

## Infrastructure Services

| Service | Role | Configuration | Notes |
|---|---|---|---|
| PostgreSQL 18 | database | 設定は U1 のまま。表の変更を 1 つ（番号 5、`V5__customer_ordering.sql`）足す。下の「表の変更（番号 5）」 | 表 6 つ、連番 1 つ、索引を足す。U1 から U4 の表は変えない |
| 確定の門（`OrderGate`） | 注文の確定だけ | 6 席、空きを待つのは 5 秒、順番どおりの待ち（U1 の `ConcurrencyLimit` と同じ作り。新しい部品ではない） | 確定が、共通の門の 8 席のうち 6 席より多く取らないための前置き。残りの 2 席は、U3、U4 の書き込みが常に使える。待てなければ `lock-timeout`（原因 `gate`）。取引の外で、確定の前に取り、確定の後に返す |
| 同時の門（共通） | 在庫か予定を変える書き込み（U3、U4、U5 の確定、U6 以降） | U1 の `Transactions.runChangingStock`（同時 8 件、空きを待つのは 5 秒）。値は変えない | 接続を取る前に効く。8 件の中にいる間は、ロックを待っていても席を持つ。確定は、`OrderGate` の後でこの門を通る。確定の取引の中の `Catalog.lockItems`、`lockProduct`、`reserveUses` は、この門の中の取引に加わる（入れ子は 1 回） |
| 接続の組（主） | 書き込みと読み取り | U1 のまま。20 本、接続待ち 5 秒。変えない | 内訳は下の「同時の門と接続」 |
| ロックの待ち、文の時間切れ | すべての取引 | 接続の初期設定の `lock_timeout = 5s`、`statement_timeout = 10s`、`idle_in_transaction_session_timeout = 30s` のまま。U5 は設定しない | 確定の取引の中は、0.1 秒前後の見積もり（未測定）。各段の待ちの上限は、下の「同時の門と接続」の表 |
| 読み取りの文の時間切れ | 暦、履歴、S6、S9、花束の一覧 | 1.5 秒。取引の外で `Transactions.readWithin`（U1。取引の外でだけ使う決まり）に付ける（NFR1.28 の打ち切り 1.5 秒と同じ） | 取引の中では使わない。門を通らず、接続 20 本のうちの 1 本を短く使う |
| 暦の同時の数（`CalendarGate`） | 花束の詳細の暦（90 日分の判定） | 6 席、空きを待つのは 3 秒。短い結果の取り置き（`CalendarCache`）は 10 秒、同じ商品の計算は 1 つにまとめる | 計算が接続を使い切らないため。待ちきれなければ「混み合っています。もう一度お試しください。」（日付を選べる形にしない） |
| パスワードの確かめ（`Passwords`） | 登録、ログイン、新しいパスワード、担当者のログイン | 枠を 2 つに分ける（`ConcurrencyLimit`、待ちはどちらも 5 秒）。得意先は初めは 6（接続と門を持たずに確かめる）。担当者は 2（実物の `Accounts.logIn`、`changePassword` は、枠の中で取引を始め、確かめの間も接続を持つので、接続を最大 2 本に抑える）。反復 7（Argon2id、19,456 KiB、並列 1）は変えない | U2 の `Passwords` の枠（今は 4）を担当者の 2 に下げ、得意先の 6 を足す。得意先は測定に合格したら 8 に上げられる。下の「パスワードの確かめの枠」 |
| 掃除の実行役（`SweepThrottle`） | 期限切れの下書き、ログインの状態、ログインの試行の一括の削除 | 単一スレッドの実行役 1 つ（`java.util.concurrent`。新しい部品ではない）。30 秒に 1 回まで、1 回の機会に表ごとに 100 件の削除を最大 20 回。門を通らず、主の組の接続を 1 本ずつ短く使う | 要求の答えを待たせない。常時動く別の仕事は作らない（確定、ログイン、保存、起動の機会に起こす）。U8 の 1 日 1 回の入口 `purgeExpiredDrafts()` も同じ文を使う |
| 連番（`order_number_seq`） | 注文番号 | 最小 1、最大 999999、`NO CYCLE`。取引に縛られず、押さえを持たない | 上限を超えるとデータベースが断る。取引が戻っても戻らない（欠番を許す） |
| 確かめ用の接続（健康確認） | 動いているかの確かめ | 1 本、待ち 1 秒、文 1 秒のまま。更新と読み取りを 1 つの文にまとめる（U4 の形）。下の「確かめの拡張」 | 主の組が詰まっても確かめられる、U1 の作りを変えない |
| 得意先向けの入口 | `/shop/**` | 同じ待ち受け（8080 の入れ物の中、公開は `127.0.0.1`）。Cookie は `bouquet_pure_customer`（`HttpOnly`、`SameSite=Lax`、`Path=/shop`）と合言葉の Cookie（別の名前、`Path=/shop`）。社内の `bouquet_pure_staff`、`bouquet_pure_csrf`（`Path=/`）とは別 | `Secure` は付けない（`http://localhost` で使うため。公開前の見直し。下の「やらないこと」）。鎖は `customerSecurity`（`@Order(1)`、`/shop/**`）と `staffSecurity`（`@Order(2)`）の 2 つ |
| `web` パッケージ | 社内と得意先の共通の入口（`EntryFilter`、`RequestFacts`、`RequestLog`、`Routes`、`SafeLocation` など） | コードの中の取り出し。動かす場所の設定は変えない | 取り出しの前後で、既存の社内の画面と記録のテストが、そのまま通る（`cicd-pipeline.md`） |
| キャッシュ、待ち行列、CDN、負荷の振り分け | なし。`CalendarCache` の 10 秒の取り置きだけが、JVM の中にある | 作らない | 外の部品を足さない。取り置きは、単一の JVM の中で、再起動すると消える |

### 同時の門と接続

U4 は、同時の門の見落としが最初の指摘だった。U5 は、次の順で待ちを決める。

| 段 | 場所 | 上限 | 待てないとき |
|---|---|---|---|
| 1 | `OrderGate`（確定だけ） | 6 席、待ち 5 秒 | `lock-timeout`（原因 `gate`）。何も始めていない |
| 2 | 共通の同時の門（`runChangingStock`） | 8 席、待ち 5 秒 | `BusyException` を `lock-timeout`（原因 `gate`）に写す |
| 3 | 接続 | 20 本、待ち 5 秒 | `lock-timeout`（原因 `connection`） |
| 4 | ロック | `lock_timeout` 5 秒 | `lock-timeout`（原因 `lock`） |

- **待ちの上限**: 各段は別々に 5 秒を上限とする。足し合わせると、理論上の最悪は 5 + 5 + 5 + 5 = 20 秒になるが、全体の上限は設けない（要求全体の時間切れは U1 のまま）。実際には、段 1 を通った確定は 6 件までで、確定どうしが段 2 で待つことは構造上ない（6 席は 8 席に収まる）。段 2 の待ちは、U3、U4（と U6 以降）の書き込みが 2 席より多く重なったときだけ起きる。段 4 は、押さえる順（得意先、単品のコード順、商品、受注）が U2 から U4 と同じで、行き詰まりにならない。現実的な最悪は、段 1 の 5 秒 + 段 4 の 5 秒の約 10 秒。未測定の見積もり。確定の応答の目標（NFR1.25 の 95% が 2 秒以内）は、待たない通常の場合の値で、待ちきれた場合は `lock-timeout` として別に数える（`monitoring-design.md`）。
- **接続の内訳（最悪の同時。主の組 20 本）**: (1) 書き込みが持つ接続は、共通の門の 8 席の分で最大 8 本（確定は、そのうち最大 6 本。残りの 2 本は U3、U4）。(2) 暦の計算が最大 6 本（`CalendarGate`）。(3) 掃除の実行役が 1 本。(4) **担当者のログインと新しいパスワードが、確かめの間に持つ接続が最大 2 本**（実物の `Accounts.logIn`、`changePassword` は、確かめの枠の中で取引を始め、確かめの間も接続を持つ。枠を 4 から 2 に下げた。得意先の確かめは、取引の外なので接続を持たない）。合わせて 8 + 6 + 1 + 2 = 17 本で、20 本のうち **3 本が残る**。この 3 本で、履歴、得意先のログイン（試行の数えと、状態の追加は短い取引。確かめは接続なし）、下書き、S6、S9、U3、U4 の読み取りを受ける。接続待ち 5 秒に対し、読み取りの 1 本の占有は 1.5 秒以内（打ち切り）。いずれも未測定の見積もり。選んだ解決: 担当者の枠を分けて 2 に抑える（前の案の枠 6 の共有では、8 + 6 + 1 + 6 = 21 本で 20 本を超えた）。**3 本で足りないと測れたときの順**: 暦の席を 6 から 4 に下げる（`CalendarGate` の定数。残りが 5 本になる。暦の見積もりは 45 ÷ 4 × 0.3 ≒ 3.4 秒で、取り置きが効かない最悪の場合は 3 秒を超えうる）、それでも足りなければ本人に相談する。つないだテストに、「担当者のログイン 2 件、確定 6 件、暦 6 件を同時に動かしても、履歴などの読み取りが、接続待ち 5 秒以内に通る」確かめを足す（`cicd-pipeline.md`）。
- **`db` の接続の上限 50 に対して**: `max_connections = 50` から、`superuser_reserved_connections`（既定 3）を引いた 47 本が、アプリの使える上限である。理論上の最悪の和は、主の組が 20、表の変更の組が 5（起動と上げるときだけ）、確かめ用が 1（`app` の本体）、`./bouquet check-orders` を含む命令の別の JVM（`compose run app`）の主の組が 20 と、その JVM の確かめ用が 1 で、20 + 5 + 1 + 20 + 1 = 47 本。上限の 47 に届き、余裕は 0 である。ただし、表の変更の組の 5 本は、起動と上げるときだけで、`check-orders` と同時には動かさない（手順書に書く）。実際の `check-orders` は、2 つの読み取りを順に行うだけで、接続は 2 本以内の見込み（未確認）。つないだテストで、`check-orders` の実行中の `pg_stat_activity` のその JVM の接続が 3 本以内であることを確かめる。U5 は、新しい接続の組を作らない。
- **U3、U4 の影響**: 確定が 6 席を満たしても、共通の門の 2 席は、U3、U4 の書き込みに残る。確定の門を 6 件の長い操作で埋めたときも、U3、U4 の書き込みが 5 秒以内に返ることを、つないだテストで確かめる（`cicd-pipeline.md`）。逆に、共通の門が U3、U4 で 8 席すべて埋まると、確定は段 2 で待つ。この場合、確定は 5 秒で `lock-timeout`（原因 `gate`）になり、入力は残る。

### `BusyException` の対応

実物の `Transactions.runChangingStock` は、門の席を取れなければ `BusyException`（`SystemFailure`。503）を投げ、既存の失敗の画面（社内の「つながらない」）に流れる。U5 の入口では、次のように分ける。

| 入口 | 受ける場所 | 返し方 |
|---|---|---|
| 得意先の確定（`/shop/order/confirm`） | `OrderConfirmation` の外側（`Ordering`）が `BusyException` と `OrderGate` の待ちきれを受け、同じ種類（`lock-timeout`、原因 `gate`）にそろえる | 得意先向けの枠で、「混み合っています。もう一度お試しください。」。下書きの入力と同じ送信の番号は残る。社内の失敗の画面（`FailureController`）には流さない |
| 得意先のその他の書き込み（登録、ログイン、下書きの保存、新しいパスワード） | ログインと登録は、確かめの枠の待ちきれ（原因 `password-limit`）と、接続の待ちきれ（原因 `connection`）を、同じ文言で返す。これらは共通の門を通らない | 得意先向けの枠。入力（メールアドレス以外）を再表示しない |
| 暦（`CalendarGate` の待ちきれ） | `CalendarService` が受ける | 暦を出さず、もう一度の案内。確かめていない日を選べる形にしない |
| 社内の S6、S9 の書き込み（状態の変更、仮のパスワード） | 社内の入口が、U4 と同じ写しを行う | 社内の枠で、再試行できる失敗の文言 |
| 得意先の失敗の画面 | `customerweb` に、別の失敗の画面（`CustomerFailureController`）を持つ。`FailureController.inputsOf`（入力を送り直すフォーム）は、得意先に使わない（パスワード、届け先を再表示しないため） | `web.Area` の実装が選ぶ（`logical-components.md` の 2.2） |

`BusyException` を 503 の失敗の画面に流す U1 の挙動は、社内の画面と U3、U4 では変えない。確かめ（つないだテスト）: `OrderGate` を埋める、共通の門を埋める、の 2 つの場合に、得意先の応答が `lock-timeout`（原因 `gate`）で、社内の失敗の画面の文言（「ただいま休止しています」など）にならないこと。

### パスワードの確かめの枠

| 項目 | 内容 |
|---|---|
| 実物 | `Passwords` は、Argon2id（19,456 KiB、反復 7、並列 1）、`ConcurrencyLimit(4, 5 秒)`、`matchNobody`、`runWithinLimit` を持つ。担当者のログイン（`Accounts.logIn`）と `changePassword` は、枠の中で `runKeepingChanges` の取引を始め、確かめの間も接続を 1 本持つ（レビューで指摘。実物を読んで確認） |
| U5 の変更 | **枠を 2 つに分ける**（接続の数え直しの結果、下の「同時の門と接続」）。担当者の枠は 4 から 2 に下げる（社内 10 人。担当者の作りは変えない）。得意先の枠は 6 で、確かめを接続と門の外で行う。選ばなかった案: 担当者の確かめを取引の外へ出す（U2 の作りの変更が大きい）、枠を 6 で共有する（最悪 21 本で接続 20 本を超える） |
| 1 回のメモリ | 約 19 MiB。得意先 6 件と担当者 2 件の合計 8 件で約 152 MiB（ヒープ約 614 MiB の約 25%）。得意先を 8 に上げると合計 10 件で約 190 MiB（約 31%）。ヒープの上限は、`Dockerfile` の `-XX:MaxRAMPercentage=40` と `mem_limit: 1536m` から約 614 MiB（見積もり。実際の値は、測定で `Runtime.maxMemory()` を読む） |
| 同時 50 件のログイン | 枠 6 で、1 回 0.2 秒なら約 1.7 秒、0.25 秒なら約 2.1 秒（2 秒を超える）。枠 8 なら、0.2 秒で約 1.3 秒、0.25 秒で約 1.6 秒。すべて未測定の見積もり |
| 8 に上げる条件 | Code Generation の最初の測定（`perfTest`）で、ヒープを `-Xmx614m` に固定し、同時 50 件のログインと 5MB の写真の保存を同時に動かして、(1) ヒープの使用量の最大が上限の 60% 以下、(2) `OutOfMemoryError` がない、(3) ログインの 95 パーセンタイルが 2 秒以内。満たさなければ 6 のままにし、反復を 7 から 5、3 の順に下げる（`security-design.md` の調整の順）。`-XX:+ExitOnOutOfMemoryError` なので、あふれると仕組み全体が止まる（その場合は `docker` が再起動する。`restart` の設定は U1 のまま） |
| メモリの限度の見直し | 測定で収まらないときだけ、`mem_limit` の引き上げを本人に相談する。暗黙に上げない |

### 確かめの拡張（`HealthProbe`）

- **作り**: U4 で、`isReady` は、更新を `WITH` で包み、同じ 1 つの文の中で `purchase_order` と `purchase_number_counter` を `LIMIT 1` で読む（文の時間切れ 1 秒がそのまま全体の上限）。U5 は、同じ文に、次の 3 つの読み取りを足す。`customer`（`LIMIT 1`）、`shop_order`（`LIMIT 1`）、`order_number_seq`（`SELECT last_value FROM order_number_seq`。連番は進めない）。形は U4 のとおり、`WHERE (SELECT count(*) FROM …) >= 0` の形で、すべてを同じ文に収める。通常は数ミリ秒。
- **失敗の記録**: U4 の `READS`（失敗したときだけ 1 つずつ試す一覧）に、`customer`、`shop_order`、`order_number_seq` を足す。失敗した対象を `health.failed` の `probe` に付ける（欄はすでにある）。成功のときは、この追加の確かめを行わない。
- **権限**: 連番の読み取りに `SELECT` が要る。V5 で `GRANT USAGE, SELECT, UPDATE ON SEQUENCE order_number_seq` を付ける（確かめ用の接続は、アプリのための権限で動く）。
- **影響の範囲（意図した判断）**: U5 の表か連番だけが読めないとき（権限の欠け、表の欠け）も、`/health/ready` は失敗し、U1 から U4 の画面も「つながらない」になる。U4 と同じ判断。表の変更が途中で失敗した状態で、一部だけ動かさない。
- **試験**: 表を壊したテスト（`customer`、`shop_order`、連番のそれぞれ）で、`/health/ready` が失敗し、`probe` に対象が出ること。U4 の `healthCheckUsesOwnConnection`（2,000 ミリ秒以下）が通ること。

## 表の変更（番号 5）

`./bouquet upgrade` が、未適用の変更の件数を数え、あれば先に写しを取る（失敗したら上げない）。U1 から U4 と同じ。内容は `nfr-design/reliability-design.md` の 9.1（DDL）のとおり。ここでは、動かす場所の側で決めることを書く。

| 内容 | 上げるとき | 戻すとき |
|---|---|---|
| `customer`、`customer_session`、`customer_login_attempt`、`shop_order`、`shop_order_material`、`order_draft`（表 6 つ） | 表、主キー、形だけの制約を作る。数の上限は入れない（Java にだけ置く） | 通常の戻し（`./bouquet rollback <版>`）では、表を残す。U4 の版は、これらの表を使わない。完全に戻すときだけ、下の手順で落とす |
| 索引 | 得意先のメールアドレス（使える得意先どうしで一意）、ログインの状態（得意先、最後に使った日時）、ログインの試行（更新日時）、受注（送信ごとの番号で一意、得意先と注文番号、状態と届け日、状態と出荷日、商品）、材料の写し（単品）、下書き（更新日時） | 表とともに消える |
| 連番 `order_number_seq` | `CREATE SEQUENCE … MINVALUE 1 MAXVALUE 999999 START 1 NO CYCLE`。その後に、V5 の最後の文として、**使用予定に残っている `^O[0-9]{6}$` の形の注文番号の最大**を数に変えて、あれば `setval('order_number_seq', その最大, true)` を行う（なければ何もしない。形で絞った後に変える。U4 の数え場所の最初の値と同じ考え方） | 完全に戻すときに落とす |
| 権限 | アプリのための権限（`bouquet_app`）。`customer`、`shop_order` は SELECT、INSERT、UPDATE。`shop_order_material` は SELECT、INSERT。`customer_session`、`customer_login_attempt`、`order_draft` は SELECT、INSERT、UPDATE、DELETE。連番は USAGE、SELECT、UPDATE。DELETE は、受注、材料の写し、得意先に付けない | 表とともに消える |

**最後の文を足す理由**: `reliability-design.md` の 9.2 は、「完全に戻すと、連番は 1 から始まる（V5 より前に受注はないので重ならない）」としていた。しかし、使用予定には、過去の確認用のデータ（`CHECK-` 始まり。形に合わないので数えない）、規模のデータ、ほかの形の番号が残りうる。`O` と 6 桁の番号が使用予定に残っていれば、新しい受注の使用予定と、`UNIQUE (order_number, item_code)` が衝突しうる。V5 の最後の文が、その場合に連番を進めて、重ならないようにする。この文は、受注の表の最大の番号ではなく、使用予定の最大を見る（V5 の時点では受注の表が空のため）。`nfr-design/reliability-design.md` の 9.2 に反映する。

### 戻し方は 2 つ

| 戻し方 | いつ使う | 手順 | 残るもの |
|---|---|---|---|
| 通常の戻し | U5 の版が使えず、U4 の版で動かしたい | `./bouquet rollback <U4 の版>`（U1 から U4 のまま。表は戻さない） | 得意先、受注、材料の写し、ログインの状態、下書き、連番、U5 が置いた使用予定。U4 の版は `DatabaseMigration` が `ignoreMigrationPatterns("*:future")` を持つので、知らない番号 5 が履歴にあっても起動する（実物の確かめの結果。入れ物の段で起動して確かめる）。U4 の版の在庫予定には、U5 が置いた使用予定がそのまま効く（受けた注文の材料は、確保されたまま）。得意先の画面は開かない。新しい注文は受けられない |
| 完全に戻す | 得意先と受注の表そのものを無くしたい（手順書に書く） | 1 先に写しを取る。2 仕組みを止める。3 `DELETE FROM planned_use WHERE order_number IN (SELECT order_number FROM shop_order)`（表を落とす前に行う）。4 表を、外部キーの順に落とす（`order_draft`、`shop_order_material`、`shop_order`、`customer_login_attempt`、`customer_session`、`customer`）。5 連番を落とす（`DROP SEQUENCE order_number_seq`）。6 `flyway_schema_history` の番号 5 の行を消す。7 U4 の版を起動して確かめる | 得意先、受注の記録は失われる（1 の写しにだけ残る）。U1 から U4 の表と、`CHECK-` など受注に対応しない使用予定は残る |

**限り（手順書に明記する）**: 完全に戻すと、得意先の登録と受注の記録が失われる。上げ直すと注文番号は、使用予定に残っている最大の次から始まるので（なければ 1 から）、失われた受注の番号が、別の得意先の新しい注文に再び使われうる。すでに人に伝えた注文番号と食い違うことがある。事業責任者に、これを許すかを確かめる（NFR7.20 の、残った確認事項）。

### 控えから戻した後の連番（NFR9.11、NFR7.20）

`pg_dump` は連番の値も控えに入れ、`pg_restore` が控えの時点の値に戻す。

- 控えを取った後に確定した注文は、戻すと失われる。その番号は、戻した後の連番が控えの時点の値なので、再び使われうる（残っている受注とは重ならない）。これが NFR7.20 の限りで、事業責任者に確かめる点。
- 控えの時点の連番の値は、控えの時点の受注の最大の番号以上である（連番は取引より先に進むため）。戻した後に、残っている受注の最大の番号より連番が小さくなることは、通常の `pg_restore --clean --create` では起きない。表だけを部分的に戻した場合に備えて、`advanceOrderNumberTo()`（U8 の入口）が、受注の表の最大と連番の今の値の大きいほうまで進める。U5 では、その入口のテストをつないだテストで行い、入れ物の確かめでは、戻した後の最大と連番の関係を直接調べる。
- 戻した後に確定した注文の番号が、残っている受注と使用予定の番号と重ならないことを、入れ物の確かめ（手順 10。`pg_restore` の後）で確かめる。

## 人が使う命令

足す命令は 1 つ。`upgrade`、`rollback`、`create-admin`、`reset-admin-password`、`check-data` は変えない。

| 命令 | 内容 |
|---|---|
| `./bouquet check-orders` | 受付済みで出荷日が今日以降の受注と、使用予定のずれを数える（読み取りだけ）。`CheckOrders`（`cli`）が、`Ordering.acceptedTotals(今日)` と `StockPlanning.plannedUseTotals(今日)` を比べ、`CHECK-` で始まる使用予定は除く（`nfr-design/reliability-design.md` の 8）。ずれた受注番号と件数を出し、ずれがなければ終了番号 0、あれば 1。ずれがあれば、`order.reconciliation-gap` をエラーとして記録する |

- `bouquet` スクリプトへの変更: 使い方の表示に 1 行、`main` の `case` に `check-orders:0`（`run_command`）を足す。`run_command` の既定は `as_app`（アプリのための権限）で、`planned_use` と受注の表を読めるので、表の持ち主の命令（`as_owner`）にしない。`check-data` は今のまま `as_owner`。
- 手順書（`docs/operations.md`）に次を足す。
  - 得意先の画面（`/shop`）の場所と、使う人の流れ。この PC の中のブラウザから使うこと。
  - 「U4 の版（`f76d31b`）に戻したとき」の表（廃棄、修正、発注の表と同じ書き方）。
  - 得意先と受注の表まで完全に戻す手順（7 つ）。先に写しを取ること、記録が失われること、番号の再利用の限り。
  - `check-orders` の使い方と、ずれが出たときの見方。
  - 足した出来事の数え方（`monitoring-design.md`）。
  - 注文番号の使用量を見る SQL の例 1 行（連番）。
  - 控えから戻した後の確かめ（NFR9.11）の手順と、番号の再利用の限り。
  - 得意先が仮のパスワードを忘れたときの、S9 の使い方（仮のパスワードを 1 回だけ示す）。

## 今動いている仕組みへの影響

この PC で本人が動かしている仕組みは、作業の間は変えない。⑤が使えるようになるのは、本人が `./bouquet upgrade` を動かしたときである。上げるとき、未適用の変更が 1 件（番号 5）あるので、写しを 1 つ取る。上げた後、得意先の入口（`/shop`）が使えるようになる。ふだんの担当者のログインと画面は、表の変更の後も変わらない。

## 実物の確かめ（設計の前提）

設計の前提としていた、コードの実物の確かめ。

| 確かめた点 | 結果 | 設計への反映 |
|---|---|---|
| **同時の門** | `Transactions.runChangingStock` は、在庫か予定を変えるまとまりを、接続を取る前に `ConcurrencyLimit`（`STOCK_CHANGES = 8`、`STOCK_CHANGE_WAIT = 5s`。順番どおりの待ち）に通す。始まっている取引の中では、門を通らずに加わる。待てなければ `BusyException`（`SystemFailure`。503） | 確定は `OrderGate`（6 席）を通した後、この門を通る。待ちの計算は 6 席と 8 席と 5 秒で行う。`BusyException` は得意先の入口が `lock-timeout`（原因 `gate`）に写す |
| 主の組の本数と接続待ち | `ConnectionPools`: `MAIN_CONNECTIONS = 20`、`CONNECTION_WAIT_MILLIS = 5_000`、`HEALTH_CONNECTION_WAIT_MILLIS = 1_000` | 変えない。`DatabaseSchemaTest.limitsConnectionsAndWaiting` も変わらない |
| 接続の初期設定 | `lock_timeout = '5s'`、`statement_timeout = '10s'`、`idle_in_transaction_session_timeout = '30s'` | U5 は設定を足さない |
| `Passwords` の枠 | `new ConcurrencyLimit(4, Duration.ofSeconds(5))` | 担当者の枠を 2 に下げ、得意先の枠 6 を別に足す。担当者の `Accounts.logIn` が取引の中で確かめる挙動は変えない |
| ヒープとメモリ | `compose.yaml` の `app` は `mem_limit: 1536m`。`Dockerfile` は `-XX:MaxRAMPercentage=40 -XX:+ExitOnOutOfMemoryError` | ヒープの上限は約 614 MiB。得意先の確かめの枠は 6 から始め、測定に合格したら 8 にする（担当者は 2） |
| `HealthProbe` | U4 の形（`WITH touched AS (UPDATE …)` と、`purchase_order`、`purchase_number_counter` の `LIMIT 1` を 1 つの文に。失敗のときだけ `READS` を 1 つずつ試し `probe` に付ける） | 同じ形に `customer`、`shop_order`、`order_number_seq` を足す |
| 表の変更の方式 | `DatabaseMigration` は `ignoreMigrationPatterns("*:future")` を持つ。`V4__purchase_order.sql` は `GRANT … TO bouquet_app` を表ごとに持つ。`afterMigrate.sql` は `flyway_schema_history` の SELECT だけを付ける | U4 の版は番号 5 の履歴があっても起動する（通常の戻しが成り立つ）。連番の権限は、V5 の中で付ける（`afterMigrate.sql` は付けない） |
| 使用予定の表 | `planned_use`（`planned_use_id` が主キー、`order_number` は文字列、`UNIQUE (order_number, item_code)`）。受注への外部キーはない | 完全に戻すとき、受注の表を落とす前に、`order_number` で使用予定を外す。V5 の最後の文が、使用予定に残る `O` 番号の最大まで連番を進める |
| `./bouquet` の命令 | `setup`、`create-admin`、`start`、`stop`、`status`、`upgrade`、`rollback`、`reset-admin-password`、`check-data`。`run_command` は、`check-data` だけ `as_owner`、ほかは `as_app`（`compose run --rm --no-deps --no-TTY app`。別の JVM） | `check-orders` を `as_app` で足す。別の JVM の接続（主の組 20 と確かめ用 1）を含めた最悪の和は 47 本で、アプリの使える上限 47（50 から `superuser_reserved_connections` の 3 を引く）に届く。実際は 2 本以内の見込み（未確認。つないだテストで確かめる） |
| 入れ物の確かめの道具 | `docker/test/bouquet-test.sh` の `visit` は、1 つの Cookie 入れ（`$COPY/cookies`）を使う。`KEPT_VERSIONS=3`（`bouquet`）。`UNIT1`、`UNIT2`、`UNIT3` の Git の版から前の版を作る | 得意先の流れに、別の Cookie 入れの道具を足す（担当者の Cookie と混ぜない）。`UNIT4=f76d31b` を足し、`unit4base`、`unit5`、`unit5again` の 3 版で、保管の 3 に収まる |
| `calculationCoverage` | `build.gradle.kts` に 2 つの `rule`（`bouquet.stockplanning.calculation*`、`bouquet.purchasing.calculation*`。各 `element = "PACKAGE"`、`LINE` 0.95）。`classDirectories` は、2 つの `include`（`stockplanning/calculation/**`、`purchasing/calculation/**`）。対象は `tasks.test`（単位テスト）の実行データ | U5 は、`ordering/calculation` と `accounts/calculation` を `include` と `rule` に足す。`ShipJudgement`（`stockplanning/calculation`）は、既存の規則に入る。`cicd-pipeline.md` |
| 受注に対応しない使用予定 | `CheckData` は `CHECK-` 始まりの使用予定を置く（`isCheckNumber`）。`ScaleData` は `LOAD-J-<日>-<番号>` を 109,500 行置く | `plannedUseTotals` は `CHECK-` を除く（`nfr-design`）。`ScaleData` の番号は `O` と 6 桁に直す（`nfr-design/reliability-design.md` の 8）。この直しは U5 の Code Generation の手順で、U3 のコードの変更 |
| 待ち受けの口 | `compose.yaml` は `127.0.0.1:${APP_PORT}:8080` | 変えない。`/shop` も同じ口 |
| 遅い問い合わせの記録 | `ObservedDataSource` が 1 秒を超える問い合わせを警告で出す | U5 の表の問い合わせも、同じ仕組みで記録される |

## Shared Infrastructure

| Shared Resource | Owner Unit | Consumer Units | Access Boundary |
|---|---|---|---|
| 得意先、受注、材料の写し、下書き、ログインの状態、ログインの試行の表と連番 | U5 | U6（受注の状態の変更、届け日の変更）、U7（出荷）、U8（個人情報の消去、控えと戻しの確かめ、掃除の入口） | 書くのは U5 の `ordering` と `accounts` の入口だけ。U6 以降は K8 の入口を通し、表を直接書かない。U6 は届け日と出荷日を同じ 1 回の更新で書く。U7 は状態と日付を同じ 1 回の更新で書く（V5 の制約のため） |
| 使用予定の表 | U1 | U3、U4、U5、U6、U7 | U5 は K5（`putPlannedUses`）と K7（`reserveUses`）だけで書く。表を直接書かない |
| 接続の組（主）20 本、接続待ち 5 秒、共通の同時の門（8 席、待ち 5 秒） | U1 | U2 から U8 | 値は U1 のまま。U5 は変えない。確定の門（6 席）は U5 が足す |
| パスワードの確かめの枠 | U2（`Passwords`）。U5 が得意先の枠を足し、担当者の枠を 2 に下げる | U1 のログイン、U2、U5 | 担当者 2、得意先は初めは 6。得意先を 8 に上げるときは、測定に合格してから。変えるときは、接続の内訳（担当者の枠は接続を持つ）とメモリの両方への影響を確かめる |
| PostgreSQL と、表の変更の番号 | U1 | U2 から U8 | U1 の決まりのまま。U5 は番号 5 を使う |
| 入れ物のメモリ | U2 | U3 から U8 | U5 は増やさない |

## やらないこと（公開前の見直し）

得意先の画面は、この PC の中のブラウザだけから使う（`http://localhost`）。インターネットに公開するときに必要になる次の対策は、**最初の版では行わない**。公開の条件として残し、公開を決めるときに、改めて設計する（`security-design.md` の 9）。

| やらないこと | 理由と、残るおそれ |
|---|---|
| 通信の暗号化（HTTPS）と、Cookie の `Secure` | `http://localhost` で使うため。公開前に必須。公開したときに行わないと、ログインの値と合言葉が通信で読める |
| 接続元ごとの回数の制限（登録、ログイン、確定） | この PC の中だけ。確かめの枠と、メールアドレスごとの締め出し（5 回、15 分）だけがある。確定を繰り返すと、断られても注文番号が減る（上限 999999 は、約 100 万回の要求で届く） |
| メールアドレスの探り当ての対策（登録の案内の文） | この PC の中だけ。登録のある、なしで、案内の文が違う |
| 自動の機械による登録の防止 | 同上 |
| ログイン前の合言葉への署名 | 署名しない 2 重の送信で受け入れる（`security-design.md` の 2 の 4 つの条件つき）。公開前に署名と、`Sec-Fetch-Site`、`Origin` の確認を足す |
| 個人情報の保存時の暗号化 | この PC の中だけ。ディスクとデータベースの権限で守る。公開前に見直す |
| メール、通知、外のサービスへの送信 | 範囲外（NFR6.5）。作らない |
| リバースプロキシ、WAF、CDN、負荷の振り分け、ダッシュボード | この PC の 1 つの仕組みに対し過大。作らない |

## 未測定の値

次の値は、設計者の見積もりで、測っていない。Code Generation の測定（`perfTest`）と、最初の U5 の push で測り、違えば、その段で直す（弱めない）。

- 確定の取引の中の時間（通常 0.1 秒、集中 0.08 秒）と、`OrderGate` の 6 席の十分さ。
- 暦の計算 1 回 0.3 秒、`CalendarGate` の 6 席と 3 秒、取り置き 10 秒。
- パスワードの確かめ 1 回 0.2 秒から 0.25 秒、8 コアでの伸び、ヒープの実際の上限（約 614 MiB）と使用量。
- 接続の内訳（確定 6 と U3、U4 の 2、暦 6、掃除 1、担当者の確かめ 2、残り 3）と、最悪の待ちの合計（約 10 秒）。`check-orders` の別の JVM の接続数（2 本以内の見込み）。
- 掃除の追いつき（1 時間に最大 240,000 件）。
- `container` の走りの時間（U1 の約 3.6 分の 1 件だけが記録にある）。
- 控えから戻した後の注文番号の再利用の範囲は、事業責任者に確かめる（技術の未測定ではなく、業務の確認事項）。
