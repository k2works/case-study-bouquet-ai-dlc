## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/infrastructure-design/infrastructure-specification.md > 同時の門と接続 > 接続の内訳（最悪の同時） | 最悪の内訳は 8（書き込み）+ 6（暦）+ 1（掃除）= 15 本で「5 本残る」としている。しかし実物の `Accounts.logIn` は `runWithinLimit` の中で `runKeepingChanges` の取引を始め、確かめ（Argon2id）の間も接続を 1 本持つ。`changePassword` も同じ。パスワードの確かめの予算は 4 から 6 に上がり、担当者と得意先で共有する。得意先の確かめは接続を持たないが、担当者の確かめは 6 本まで持てる。この 6 本が内訳に入っていないため、最悪は 21 本で、接続 20 本を超える。「残りの 5 本が履歴、ログイン、下書き、S6、S9 を受ける」「ログインの確かめは接続なし」という説明が、担当者のログインでは成り立たない | 内訳に、担当者のログインと新しいパスワードが確かめの間に持つ接続（最大 6 本）を足して数え直す。そのうえで次のどれかを決めて書く。(a) 担当者の確かめも、取引の外（接続を取る前）に出す。(b) 担当者側の確かめの枠を別に小さく持つ。(c) 暦の席を 6 から 4 に下げる条件を、数え直した結果に合わせる。つないだテストに「担当者のログイン 6 件と確定 6 件と暦 6 件が重なっても、読み取りが接続待ち 5 秒以内に通る」確かめを足す | New |
| R-02 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/nfr-design/logical-components.md > 図、2 部品の足しと受け持ち、依存の向き（120 行目）、追加の規則 1 | 規則 1 と cicd-pipeline.md は `bouquet.accounts.calculation` を新しいパッケージとして足すが、図（`OCalc`、`SCalc` だけ）、部品の表（`ordering/calculation` の行だけ）、向きの一覧（`accounts` は `operationlog` だけに向かう）に出てこない。実物の `bouquet/accounts/` には `calculation` パッケージがまだない。`CustomerRules` などをどこに移すかも表にない | 図、部品の表（受け持ちと使う守り）、向きの一覧（`accounts` から `accounts/calculation`）に `accounts/calculation` を足す。入れる部品の名前（`CustomerRules`、試行の数え方の決め）を表に書く | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/nfr-design/reliability-design.md > 9.1 V5 の内容（SQL）と 9.2 上げ直し | 9.2 は直したが、9.1 の SQL は GRANT で終わり、連番を進める最後の文（使用予定の `^O[0-9]{6}$` の最大へ `setval`）を持たない。この SQL から V5 を書くと、その文が抜ける。また、最大が `O000000` のときは `setval(…, 0, true)` が最小値 1 を下回り、上げる処理そのものが失敗する | 9.1 の SQL の最後に、その文を書く。最大が 1 以上のときだけ `setval` を行う条件を入れる。`FifthMigrationTest` に `O000000` が残る場合を足す | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/infrastructure-design/infrastructure-specification.md > U4 の前例から確かめたこと（12 行目）、控えから戻した後の連番（123 行目） | 入れ物の確かめは 11 手順だが、12 行目は「手順 1 から 10」と書く。123 行目は「戻した後に確定した注文の番号の重なりなし」を手順 9 で確かめるとするが、それは cicd-pipeline.md の手順 10（`pg_restore` の後）。手順 9 は上げ直し | 12 行目を 11 手順に、123 行目を手順 10 に直す | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/infrastructure-design/cicd-pipeline.md > 入れ物の確かめ 手順 1、手順 3 | 手順 1 で使用予定に `O000007` を入れるが、出荷日が書かれていない。ずれの確認は「出荷日が今日以降」だけを比べるため、出荷日が過去なら手順 3 の「終了番号 1」が成り立たない。入れる 3 行の単品コード、本数も決まっていない（`planned_use` は `item` への外部キーを持つ） | 3 行の単品コード、本数、出荷日（今日以降）を書く。`O000007` だけが今日以降であること、手順 10 の `check-orders` が 0 になることとの整合も書く | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/infrastructure-design/infrastructure-specification.md > 同時の門と接続（`db` の接続の上限 50）と 未測定の値 | 最悪の和 46 本は、`check-orders` の別の JVM が持つ確かめ用の 1 本を数えていない。`superuser_reserved_connections`（既定 3）を引くと、アプリが使える数は 47 で、余裕は 1 本しかない。また、未測定の値の節は残りを「5 から 7」と書くが、内訳の節は 5 本と書く | 和を 47 本（確かめ用の 1 本を足す）と、使える上限を 47 本として書く。残りの数を一方にそろえる | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/infrastructure-design/cicd-pipeline.md > 行の割合（NFR13.7）> 完了条件 | `calculationCoverage` の新しい規則 2 つ（`element = "PACKAGE"`、`includes`、`classDirectories` の `include`）は、実物の既存の 2 つの規則と同じ形で、足し方として正しい。ただし、規則が実効かの確かめは、Code Generation で人が 1 回だけ行う手作業である。その後で、パッケージ名の変更や `classDirectories` の書き直しがあれば、規則は黙って何も見ずに通る。U4 の指摘の再発を、仕組みでは防いでいない | 各規則の対象パッケージに、クラスが 1 つ以上あることを確かめる検査（`verify` の中で動く小さなテスト、または Gradle の確認）を足す。足さないなら、手作業の確かめが 1 回限りで、再発を防がないことを書く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 実物の読み合わせ: `build.gradle.kts` の `calculationCoverage` | 既存の 2 つの `rule`（`element = "PACKAGE"`、`includes`、`LINE` 0.95）と、`classDirectories` の 2 つの `include`。実行データは `tasks.test` | 設計の「2 つ足す」は、既存の形と一致する。実在しない名前は何も見ずに通る性質も、設計の記述どおり |
| 実物の読み合わせ: `Transactions`、`ConcurrencyLimit`、`ConnectionPools` | `STOCK_CHANGES = 8`、待ち 5 秒、主の組 20 本、接続待ち 5 秒、`lock_timeout` 5 秒。始まっている取引の中では門を通らず加わる。`BusyException` は同じ種類の例外 | 段 1 から段 4 の表と、入れ子が 1 回で済む説明は実物と整合する。接続の内訳だけが、Major の件で合わない |
| 実物の読み合わせ: `Passwords`、`Accounts` | 枠は `ConcurrencyLimit(4, 5 秒)`。`logIn` と `changePassword` は、枠の中で取引を始め、その中で確かめる | Major の件の根拠。得意先は接続を持たない設計だが、担当者側は持つ |
| 実物の読み合わせ: `bouquet`、`compose.yaml`、`HealthProbe` | `run_command` の既定は `as_app`、`KEPT_VERSIONS=3`、`ignoreMigrationPatterns("*:future")` は U4 から変わらない。口は `127.0.0.1:${APP_PORT}:8080` だけで、`compose run` は口を公開しない。`HealthProbe` は 1 つの文の `WITH` に読み取りを足せる形 | `check-orders`（読み取りだけ、`as_app`）と `HealthProbe` の拡張は、実現できる。`/shop` は新しい口を足さず、公開しない前提と整合する |
| 上げ下げ 11 手順の追跡（連番、`planned_use` の `O` 番号、完全に戻す順） | `unit4base`、`unit5`、`unit5again` の 3 版で保管の 3 に収まる。手順 2 の連番 7、手順 5 の `O000008`、手順 6 の 9、手順 8 の使用予定の削除（外部キーがないので受注の表を落とす前に行う）、手順 9 の 1 から、手順 10 の 9 に戻り次が `O000010`、のすべてが矛盾なくつながる。手順 3 で `O000007` を消すので、手順 9 で `O` 番号が残らない | 連番と順序に矛盾はない。直す点は、手順番号の参照、手順 1 のデータの細目（Minor） |
| 追跡可能性: `infrastructure-design/traceability.json` と `nfr-design/traceability.json` | 両方 75 件。差の集合は空。coverage の `id` と `upstream_ids` は両方向で一致 | 漏れなし。N/A の 理由も書かれている |

### Summary

動かす場所の設計は、実物（`calculationCoverage`、門、`bouquet`、`HealthProbe`、V5 の上げ下げ）とよく合い、公開前の見直しを足さない範囲も、口を足していない点で妥当である。主な懸念は 1 つで、担当者のログインとパスワード変更が確かめの間に接続を持つため、接続の最悪の内訳（15 本、残り 5 本）が実際には 21 本になりうる点（Major、1 件）。Major は 2 件以下なので READY とし、残りは細かい直し（Minor 6 件）である。
