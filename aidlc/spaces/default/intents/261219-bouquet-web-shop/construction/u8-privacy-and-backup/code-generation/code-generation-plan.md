# U8 コード生成の計画（個人情報と控え）

## Summary

- Builds: 期限が過ぎた個人情報の消去（受注と操作の記録。区切りの取引）、得意先の求めによる個人情報の消去（S9。求めの記録、求めの門、止まった所からの続き）、仕組み全体の休止（旗、共通の入口、休止中の画面）、1 日 1 回の処理（6 つの段、勧告ロック、追い付き）、控えの作成と 30 日の消去（`pg_dump`、`bouquet_backup`）、控えから戻す手順（取り込み、消し直し、確かめ (a) から (f)、続き）、手元の命令（`./bouquet backup`、`restore`、`daily`、`status` の拡張）、消去済みの表示（C4、S6、S7、S9、S11）。
- Touches: 新しい `privacy`（`PrivacyProtection`、`ErasureService`、`ErasureQueue`、`ErasureGate`、`WaitBudget`、`ErasureLedger`、`LedgerFiles`、`RestoreMarkerStore`、`DailyRunStore`、`Retention`、`DailyRunner`、`AdvisoryLock`、`privacy.backup`、`privacy.restore`、`privacy.calculation`）、`accounts`（K9 の足し、`ServiceStatus`、`endAllSessions`）、`ordering`（K8 の `anonymizeOrders` の `limit` と `after`、`listUnshippedOfCustomer`、`listOrderNumbersOfCustomer`、`advanceOrderNumberTo` の `atLeast`、`calculation/RetentionCutoff`）、`operationlog`（`anonymizeEntries`、操作の種類 6 つ）、`web`（`ServiceStateFilter`、`SuspendedPage`、`SafeLocation`）、`staffweb`（`ErasureController`、S9 の足し、消去済みの表示の部品）、`customerweb`（C4 の表示だけ）、`shared.database`（`DatabaseMigration`、`ConnectionPools.command`）、`cli`（`CommandActions`、`StatusMain`）、`HealthProbe`、`PhotoMaintenance`、`Dockerfile`、`compose.yaml`、`bouquet`、`.gitignore`、`.env.example`、`afterMigrate.sql`、`build.gradle.kts`（`calculationPackages`、`calculationClasses`）、`docker/test/bouquet-test.sh`、`docs/operations.md`、`ScaleData`、`Fixtures`、新しい移行 `V8__privacy_and_backup.sql`、既存の移行のテスト 9 つと `BundlingPerformance`。
- Tests: 小さなテスト（計算 11 クラス、`SafeLocation`、ArchUnit、文言の走査）、つないだテスト（`EighthMigrationTest`、期限の消去、求めの手順と P1 から P6、全部かゼロ、同時実行、門と接続、休止、`BackupServiceTest`、`RestoreImportTest`、`RestoreRedoTest`、`PrivacyLogTest`、`RuntimeProcessTest`、実行の計画）、ブラウザのテスト（S9、消去済みの表示、休止中の画面）、速さの測定（`-Punit=u8`、各 3 回以上）、入れ物での 16 手順（本物のプロセスの強制終了、本物のファイル、本物の保存場所）。
- Adds: 表 1 つ（`service_state`）、使い手 1 つ（`bouquet_backup`）、部分索引 4 つ、入れ物の役目 3 つ（`ops`、`restore`、`redo`）、PC のディレクトリ 1 つ（`ledger/`）、命令 4 つ。設計書の仮置きと測っていない見積もりは `## Assumptions` に列挙している。

もと: `functional-design/`（BR45.1 から BR52.4、`functional-spec.md`、`rules.md`、`entities.md`）、`nfr-requirements/`（NFR1.47 から NFR15.10）、`nfr-design/`（`logical-components.md` 5 の実装順、レビューで確定した直しを含む）、`infrastructure-design/`（`infrastructure-specification.md`、`monitoring-design.md`、`cicd-pipeline.md`、レビューで確定した直しを含む）、U7 の同じ形の計画（`u7-bundling-shipping/code-generation/code-generation-plan.md`）。この計画は、承認されるまでコードを書かない。

表記について: U1 から U7 の NFR と BR を引くときは、「NFR 7.36」のように空白を入れる（U8 自身の ID（BR45.1 から BR52.4、NFR1.47 から NFR15.10、AC9.2.1 から AC9.2.6）と区別するため。U7 と同じ形式）。

## 承認すると、この PC に入るもの

- 新しい依存は入れない（`gradle.lockfile` は変わらない見込み。変わるなら理由を `code-summary.md` に残す）。入れ物の道具 `postgresql-client-18` を `Dockerfile` に足す（PGDG から取る。入れ物を作るときの 1 回だけ。手順 24）。
- この PC のディレクトリが増える: `ledger/`（求めの記録、印、1 日 1 回の処理の記録。0700）。`backups/` は今あるものを使い続け、権限を 0700 に直す。`.env` に `DB_BACKUP_PASSWORD` が足される（`./bouquet upgrade` を本人が動かしたときだけ）。
- データベースには、表 `service_state`、使い手 `bouquet_backup`、部分索引 4 つが増える（`./bouquet upgrade` を本人が動かしたときだけ。アプリを止めて上げる）。**この計画の作業中は、動いている仕組みとそのデータ、PC の `ledger/` と `backups/` に触らない**。測定とテストは、入れ物と一時のディレクトリで行う。
- `docker/test/bouquet-test.sh` は、U7 のコミット `514fba7` を `git archive` で取り出し、捨てる場所で動かす。U7 の節も、U7 のコードに固定する（手順 2）。
- `ScaleData` は、操作の記録の追加（約 300,000 行）、求めの記録 1,000 件、控え 40 個、期限が過ぎた受注 36,500 件、5 年分を足す。U3 から U7 の測定の入力が変わるかを、手順 40 で比べる。

## 前の段階の指摘を、ここで解決する

| 指摘 | 決めたこと | 手順 |
|---|---|---|
| インフラ設計: `ledger/` の置き場所は測るまで決めない（7 項目の測定） | コードより前に測る。結果で置き場所と NFR1.48 の基準を確定し、本人に知らせる | 1 |
| インフラ設計 R-01: 移行の置き換えの値（`DB_BACKUP_PASSWORD`）が届く道。忘れると V8 を足した途端に 6 件失敗する | `DatabaseMigration` の 2 引数のコンストラクタ、`CommandActions`、`TestDatabase`、9 つのテスト、`BundlingPerformance` を同じ手順で直す | 3 |
| インフラ設計: U7 の節の `copy_sources` を `copy_sources_of "$UNIT7"` に切り替える（`UNIT7=514fba7`） | 最初の手順群で行う。切り替え前後の基準線を記録する | 2 |
| インフラ設計: 既存の移行のテストの期待値が 1 ずつ増える（7、6、5、4、3、2）。`DatabaseSchemaTest` は 24 表。`Fixtures` に `service_state` を戻す 1 文 | 期待値の件数だけを直す（弱めない）。理由を `tdd-evidence.md` に残す | 4 |
| インフラ設計 R-05: `ops` の資格は命令ごとに渡す。`daily` に `DB_OWNER_PASSWORD` を渡さない | `./bouquet` が命令ごとに `-e` で渡す。`docker inspect` で確かめる | 24、34 |
| インフラ設計: `rollback-check` は `APP_VERSION` を替える前に、今の版の入れ物で動かす | 順のテストを入れ物の確かめの手順 11 に置く | 27、34 |
| インフラ設計 R-06: 接続の退き道 (c) へ進む条件（数で書く）と U7 の結束の事前の読み取りの記録 | 通しの負荷で、使用中の最大、求めの拒み（`connection`）、接続待ちの 95% を 3 回記録する | 40 |
| インフラ設計: `HealthProbe` に `service_state` を足す（休止では成功のまま） | 読み取りの 1 つの文に足す | 19 |
| インフラ設計: 古い `manual-*.dump` と一覧のない控え（D21）。仕組みは `manual-` を触らない | 名前の形で判定し、`manual-` を消さず、戻す対象に出さない | 22、25 |
| NFR 設計: 時計と起動で動く仕事を数え上げる ArchUnit のテスト。`PhotoMaintenance` は休止の間に飛ばす | 一覧と一致することを確かめる | 20 |
| 人の判断の表（行 1、2、9、10、11 の「Code Generation の前」）: 時刻 2:00、番号の重なり、1,000 件の上限、`--force-rollback` の名前 | 暫定で進め、定数 1 か所にする。結果を `code-summary.md` に残す。**確定は事業責任者** | 8、25、27、36 |
| U7 で未達だった点 (a): ゲートや接続の貼り付き（門の席や接続が戻らないまま次のテストへ進む） | 同時実行のテストの後始末で、門の使用中が 0、`pg_stat_activity` が基準に戻ることを確かめる補助（`LeakCheck`）を、最初の同時実行のテストから入れる | 15、17 |
| U7 で未達だった点 (b): 測定時の負荷平均が記録されない | 各測定の前に `uptime` の負荷平均と動いている入れ物の数を記録し、基準（1 分の負荷平均がコア数の半分以下）を超えたら待つか測り直す | 1、36 から 40 |
| U7 で未達だった点 (c): 赤を観察できなかったテスト | 赤が出ないテストは、製品のコードを一時的に壊して落ちることを見せ、その出力を残す。観察できなかったものは、一覧にして理由を書く（0 件が目標） | 全部（作り方の決まり） |

## 作り方の決まり

- U1 から U7 のテストは、通ったまま保つ。直した既存のテストは、理由とともに `tdd-evidence.md` に残す。**既存の期待値を弱めて通さない**（直すのは、番号 8 を足したことで増える件数と、表の数だけ。手順 4）。
- 手順ごとに、失敗するテストを先に書き、失敗した出力を `tdd-evidence.md` に保存する（赤）。次に通すだけのコードを書き、結果を保存する（緑）。最後に整える（整え）。**赤が出ない（先に通ってしまう）テストは、製品のコードを一時的に壊して落ちるのを見せる**。
- 計算の部分（`bouquet.privacy.calculation`、`bouquet.ordering.calculation`）は、保存、画面、時計、ファイルを知らない。時計は渡す。結果の型は内部型にせず、同じパッケージの独立した型にする。`calculationClasses` と `calculationPackages` への足しは、**そのクラスを作る変更と同じ変更で行う**（先に足さない。`calculationTargetsExist` が落ちる）。
- 層の規則（ArchUnit）は、U7 のものを保ち、U8 の規則を足す（手順 18、20）。
- 本物のプロセスの強制終了、本物のファイル、本物の PostgreSQL を使う。止まった所からのやり直しを代わりの物で確かめない。失敗の差し込み（`FailingStore`、`LedgerFaults`、`KillPoint`）は**テストの側だけ**に置き、製品の jar に入れない。
- 接続の設定、共通の門の値（8 席、待ち 5 秒）、暦の門（6 席）、確定専用の門（6 席）、接続（20 本、待ち 5 秒）、`lock_timeout` 5 秒、`statement_timeout` 10 秒は変えない。U8 が足す値は、求めの門（2 席、待ちは 1 つの 5 秒の予算）、`command` の集まり（3 本）、勧告ロックの接続、消す取引の `SET LOCAL`（`lock_timeout` 3 秒、`statement_timeout` 4 秒）、期限の消去の区切り（3 秒と 5 秒）だけ。U8 は共通の門、`StaffReadGate`、`CalendarGate` を通らない。
- 公開前の見直し（HTTPS、回数の制限、控えの暗号化、控えの外への複写、役割の限定）は作らない。
- **測定のきまり（手順 1、36 から 40）**: 各測定は **3 回以上**動かし、各回の値と**平均**を `tdd-evidence.md` に残す。**各測定の前に、`uptime` の負荷平均、動いている入れ物の数、空きメモリを記録する**。負荷（通しの負荷）は、各回の値と平均を残す。目標は 3 回すべてで満たしたときだけ `[x]` にする。1 回でも満たせなければ `[ ]` のまま、未達の値と回ごとの値を `tdd-evidence.md` と `code-summary.md` に記録し、直して測り直すか、本人に相談する。基準を変えて通さない。測っていない見積もりが外れたときは、外れた値と直した内容を残す。
- 手順の書き方: 赤（先に書くテスト）、緑（通すコード）、整え、対象（ファイル）、完了条件、追跡（BR、AC、NFR の番号）。
- コミットと push はしない（本人の指示まで。`pure-aidlc` だけ。`pure-aidlc` 以外への push と force push はしない）。`audit/` と `aidlc-state.md` は触らない。手順の箱を `[x]` にするのは、完了条件を確かめた後だけ。

## 手順

### 測定と土台

- [x] Step 1: 最初の測定（`ledger/` の置き場所ほか）と、負荷平均の記録の型
  - 赤: コードより前に、実際の Docker Desktop で次の 8 項目を測る。(1) 1 行の書き込み（新しいファイルと追記。各 100 回）の時間。(2) 書き込みの直後に、仕組みの入れ物だけを `kill -9`、`docker compose kill`、`docker compose stop` の 3 通りで止め、書いた行がホストの側に残る。(3) `docker compose down` と `up`、`down -v` をしても `ledger/` が残る。(4) 入れ物の中の権限の報告が、ホストの側の実際の権限と合う。(5) `backups/` に `pg_dump` が書く時間と、`getUsableSpace` がホストの側の空きを返すか。(6) `cap_drop: ALL` の入れ物で、`nice -n 10` と、0600 で作った空のファイルへの `pg_dump --file` が動くか。(7) `compose run ops`（`profiles`）が `--profile` なしで動くか。(8) 手元のテスト（Testcontainers）が使う `pg_dump` と `pg_restore` の置き場所（手元に版 18 の道具があるか。なければ、`BackupProcess` の実行先を、保存場所の入れ物の中の道具に替える設定をテストの側に置く）。加えて、`apt-cache policy` で `postgresql-client-18` が土台の入れ物の配布元にないことを確かめ、PGDG の鍵の指紋を公式の案内から写す（レビューで確かめる）。**測る前に `uptime` の負荷平均、動いている入れ物、空きメモリを記録する**。この記録の型（表の列）を `tdd-evidence.md` に作り、以降の測定が同じ型で書く。
  - 緑: 判定は `infrastructure-specification.md` の「置き場所」のとおり。(2)、(3) が成り立てば bind mount で確定。(1) の 95% が 0.05 秒を超えれば、bind mount のまま NFR1.48 の基準の見直しを本人に相談する。(2) か (3) が成り立たなければ、名前付きの保存領域に替える費用（(a) から (d)）を示して、本人に相談してから先へ進む。
  - 整え: 測った値、置き場所の決め、PGDG の鍵の指紋を `tdd-evidence.md` に表にする。結果を本人に知らせる。
  - 対象: `tdd-evidence.md`（測定の記録）。コードは書かない。
  - 完了条件: 8 項目の値が記録され、置き場所が確定している（または本人への相談が済んでいる）。負荷平均の記録の型がある。
  - 追跡: NFR7.45、NFR9.21、NFR1.48、NFR2.30、NFR3.52、NFR14.14、NFR14.15。
- [x] Step 2: U7 の節を U7 のコードに固定し、基準線を取る
  - 赤: `docker/test/bouquet-test.sh` に `readonly UNIT7=514fba7`（直前に「# Unit ⑦ を終えたときのコード。」）を足す。U7 の節（「Unit ⑥ の版から Unit ⑦ に上げる」。1179 行付近）の `copy_sources` を `copy_sources_of "$UNIT7"` に切り替える（直前に「# Unit ⑦ の源で上げる。今の源では、番号 8 の表の変更も当たり、番号 7 だけを完全に戻す確かめが成り立たない。」の 1 行）。切り替え前に、現在のコードで `docker/test/bouquet-test.sh` を一度動かし、通った数と走った時間を基準線として記録する（手順 1 の負荷平均の型で）。
  - 緑: 切り替え後に、もう一度動かし、U7 の節までの確かめ（版の数 3、写しの数、履歴の件数）が基準線と同じ結果になることを確かめる。`./gradlew test`、`integrationTest`、`e2eTest` の通ったテストの数を基準線として記録する。
  - 整え: コメントの言い回しを U4 から U6 の節にそろえる。
  - 対象: `docker/test/bouquet-test.sh`、`tdd-evidence.md`。
  - 完了条件: 切り替え後も U7 の節までが通る。基準線の数が記録される。
  - 追跡: NFR14.11、NFR 14.9、NFR 14.10。
- [x] Step 3: 移行の置き換えの値が届く道（`DB_BACKUP_PASSWORD`）
  - 赤: `DatabaseMigration` が `DatabaseMigration(DataSource)`（値なし。`verify()`、`countPending()` 用）と `DatabaseMigration(DataSource, String backupPassword)`（`migrate()` 用）を持つ。値なしで `migrate()` を呼ぶと明示の例外（「DB_BACKUP_PASSWORD がありません」）。形が `[0-9a-f]{48}` でない値は、移行の前に Java で拒み、失敗の文に値を出さない。`TestDatabase`（`migrated()`、`separateContainer()`、`durable()`）が `BACKUP_PASSWORD`（`SecureRandom` の 24 バイトを 16 進数 48 文字にしたもの。固定の値は書かない）を持ち、`bouquet_backup` でログインする口 `backupDataSource()` を持つ。赤は、新しい 2 引数のコンストラクタがないことによるコンパイル失敗と、値なしの `migrate()` が例外を出さないことで見せる。
  - 緑: `DatabaseMigration`、`CommandActions`（`migrate` が環境の `DB_BACKUP_PASSWORD` を読む。`migrate --pending` と起動時の `verify()` は値なしのまま）、`TestDatabase` を直す。9 つのテスト（`SecondMigrationTest` から `SeventhMigrationTest`、`DatabaseSchemaTest`、`FourthMigrationTest` の補助の呼び出しほか）の `new DatabaseMigration(target.ownerDataSource())` を 2 引数に替える（`verify()` 用の `appDataSource()` は変えない）。`BundlingPerformance`（561 行付近）と、移行を直接呼ぶ `perfTest` の箇所を同じく直す。`perfTest` の源に `TestDatabase` がなければ、同じ作り方の小さな補助を足す。
  - 整え: パスワードの扱いは `OWNER_PASSWORD`、`APP_PASSWORD` と同じ形にそろえる。
  - 対象: `src/main/java/bouquet/shared/database/DatabaseMigration.java`、`cli/CommandActions`、`TestDatabase`、9 つのテスト、`BundlingPerformance`ほかの `perfTest`。
  - 完了条件: V8 がまだないまま、U1 から U7 の統合テストと `perfTest` のコンパイルが通り、通ったテストの数が基準線から減らない。
  - 追跡: NFR14.11、NFR3.51、NFR4.16。
- [x] Step 4: 移行 V8、`EighthMigrationTest`、既存の表の変更のテストの期待値、`Fixtures`
  - 赤: `EighthMigrationTest`（`@Tag("u8")`）。版 7 まで上げた状態から `migrate()` が 1、続けて 0。表の一覧（24 表）と列と権限。`service_state` が 1 行で休止なし（`CHECK` で 1 行を保つ）。部分索引 4 つ（`shop_order_unerased_shipped_idx`、`shop_order_unerased_other_idx`、`operation_entry_personal_order_idx`、`operation_entry_personal_customer_idx`）が `pg_index` で有効（`indisvalid`）で、部分の条件が決めのとおり。`bouquet_backup` が作られ、`LOGIN`、接続数の上限 3、`pg_read_all_data` だけを持ち、書けない、`CONNECT` が明示。`bouquet_app` が `service_state` を `SELECT`、`UPDATE` でき、`DELETE` できない。**`bouquet_app` が `operation_entry` の `personal_content`、`anonymized_at` を更新でき、`content` を更新できない**（列の権限）。**U7 の版の控え（V7 まで）を `pg_restore --clean` で戻してから V8 を行う**: 失敗せず、休止の行が残ったときはその値のまま、使い手の作成が 2 回目で重ならない。値なしの `migrate()` が明示の例外。形の悪い値で移行が失敗し、`bouquet_backup` のパスワードが設定されない。規模のデータ（手順 33 の後）で上げる時間を測って記録する（1 分を超えるなら本人に相談）。既存の 6 つのテストの期待値（`SecondMigrationTest` 6 から 7、`ThirdMigrationTest` 5 から 6、`FourthMigrationTest` 4 から 5、`FifthMigrationTest` 3 から 4、`SixthMigrationTest` 2 から 3、`SeventhMigrationTest` 1 から 2）が、V8 を足すと落ちることを確かめる（赤）。`DatabaseSchemaTest` の表の一覧が 24 表になる。
  - 緑: `V8__privacy_and_backup.sql`（`CREATE TABLE IF NOT EXISTS service_state`、1 行は `ON CONFLICT DO NOTHING`、部分索引 4 つは `CREATE INDEX IF NOT EXISTS`（`CONCURRENTLY` は使わない）、`DO` のブロックで `bouquet_backup` を作る（保存場所の名前は `current_database()`。パスワードは書かない）、権限）と、`afterMigrate.sql` の足し（置き換えの値 `backupPassword` で毎回 `ALTER ROLE bouquet_backup PASSWORD`。形が `[0-9a-f]{48}` でなければ失敗）。既存の 6 つの期待値を直す。`DatabaseSchemaTest` を 24 表にする。`Fixtures.clearBusinessData` に、`service_state` を休止なしの初期の行に戻す 1 文（削除でなく更新）を足す。理由（番号 8 の追加で版指定の後の `migrate()` が適用する件数が 1 増える、表を 1 つ足した）を `tdd-evidence.md` に書く。
  - 整え: 他の移行の書き方（コメント、名前）にそろえる。
  - 対象: `src/main/resources/db/migration/V8__privacy_and_backup.sql`、`afterMigrate.sql`、`src/integrationTest/.../EighthMigrationTest.java`、既存の 6 つのテスト、`DatabaseSchemaTest`、`Fixtures`。
  - 完了条件: `EighthMigrationTest` と U1 から U7 の移行のテストが通る。直したのは件数と表の数の期待値だけ（弱めていない）。
  - 追跡: NFR14.11、NFR2.29、NFR3.51、NFR4.16、NFR3.52、BR48.1。
- [x] Step 5: 契約の足し、`u8` の印、操作の種類 6 つ
  - 赤: 操作の種類の一覧に `customer.erasure-completed`、`customer.erasure-declined`、`system.daily-run`、`system.restored`、`system.service-suspended`、`system.service-resumed` がないことで落ちるテスト（`BundlingOperationKindTest` と同じ形の `PrivacyOperationKindTest`。`@Tag("u8")`。これが最初の `u8` のテストで、`./gradlew test -Punit=u8` が動くようになる）。内容に氏名、メールアドレス、住所、電話番号、メッセージ、注文番号 1 件ごとが入らず、件数と結果だけが入ること。
  - 緑: `contract-summary.md` の K8（`anonymizeOrders` の `limit`、`after`、出力 `{orderNumbers, next}`。`expiredAsOf` は今回消した分だけ）、K3、K9、U5 の `advanceOrderNumberTo` の `atLeast`、`Accounts` の入口（`suspendService`、`resumeService`、`getServiceState`、`endAllSessions`）、`PrivacyProtection` の入口 8 つを `added_by: U8` で書き足す。`StaffWebConfiguration` の `registerOperationKind` に 6 つを足す。
  - 整え: 契約の要約の用語を、既存の書き方にそろえる。
  - 対象: 契約の要約（`inception/contract-design/contract-summary.md` の足し）、`operationlog` の登録、`StaffWebConfiguration`、`src/test/...`。
  - 完了条件: 追加したテストが通り、U1 から U7 のテストが通ったまま。
  - 追跡: BR52.3、NFR10.42、NFR10.43、NFR4.15。

### 計算

- [x] Step 6: `RetentionCutoff`（期限の日）
  - 赤: 数え始めの日は、出荷済みが出荷した日、ほかは届け日。期限の日は 1 年後の暦の日。今日が期限の日より後で対象。ちょうど 1 年の日は対象でない。出荷日が 2026-04-10 なら 2027-04-11 の処理から対象。取り消しと出荷できずは届け日から数える（出荷できずにした日ではない）。出荷前（受付済み、結束済み）も届け日から 1 年と 1 日で対象。2 月 29 日の出荷は翌年の 2 月 28 日が期限の日。日本時間の 0 時のまたぎ（UTC の 14:59:59 と 15:00:00）。時計は引数。入れ物の時刻帯を UTC と日本時間の両方にして結果が同じ。
  - 緑: `bouquet.ordering.calculation` に `RetentionCutoff` と独立した結果の型を作る。`calculationClasses` に `bouquet.ordering.calculation.RetentionCutoff` を**この手順で**足す。
  - 整え: `DeliveryDates` の日本時間の扱いを使い、重ねて持たない。期限の判定をここ 1 か所にする（D2）。
  - 対象: `src/main/java/bouquet/ordering/calculation/`、`src/test/.../RetentionCutoffTest.java`、`build.gradle.kts`。
  - 完了条件: 通る。`RetentionCutoff` のクラス単位の行の通過が 95% 以上。
  - 追跡: BR45.1、AC9.2.1、AC9.2.6、NFR15.9、NFR13.10。
- [x] Step 7: `privacy/calculation` その 1（`ErasureProgress`、`ErasureRules`、`LedgerLines`、`LedgerRetention`）
  - 赤: `ErasureProgress`（`checking` から `declined` か `executing`、`executing` から `completed` だけ。ほかの移りは拒む。止まった所ごとの続き）。`ErasureRules`（形、受注の件数の上限 `ErasureLimits.MAX_ORDERS`（仮 1,000。1 か所の定数）、`too-many-orders`）。`LedgerLines`（正常、最後の行の壊れは捨てる、途中の壊れは止める、移りの誤り、知らない版、得意先の番号の食い違い、氏名・メールアドレス・注文番号を持たない）。`LedgerRetention`（終えてから 31 日以降、かつその求めの終えた日より前の控えが残らないとき消す。控えの置き場所が読めないとき消さない。`checking`、`executing` は消さない）。時計は引数。
  - 緑: `bouquet.privacy.calculation` に 4 クラスと独立した結果の型を作る。`calculationPackages` に `bouquet.privacy.calculation` を**最初のクラスを作る変更と同じ変更で**足し、`calculationClasses` に 4 クラスを各クラスの変更と同じ変更で足す。
  - 整え: 結果の型（拒みの種類など）は内部型にしない。
  - 対象: `src/main/java/bouquet/privacy/calculation/`、`src/test/.../`、`build.gradle.kts`。
  - 完了条件: 通る。4 クラスのクラス単位の行の通過が 95% 以上、パッケージの規則が 95% 以上。
  - 追跡: BR46.1、BR46.2、BR47.1、BR47.2、BR47.4、NFR7.42、NFR7.46、NFR13.10、NFR3.49。
- [x] Step 8: `privacy/calculation` その 2（`ServiceStateRules`、`DailySchedule`、`StatusRules`）
  - 赤: `ServiceStateRules`（印と表の組み合わせ 6 通り。**印を先に見る**。印が読めなければ `restoring` として扱う）。`DailySchedule`（休止でなく、`lastStartedAt` の日が今日でなく、2:00 を過ぎていれば行う。同じ日の重なり。失敗した日の同じ日の自動のやり直しをしない。処理の途中で 0 時をまたぐ。時刻 2:00 は定数 1 か所）。`StatusRules`（警告 10 の閾値の境目: 控えを 2 日以上作れていない、1 時間、10 GB 未満、36 時間、権限 0700 と 0600 ほか。`monitoring-design.md` の一覧どおり）。
  - 緑: 3 クラスと結果の型を作る。`calculationClasses` に各クラスを足す。
  - 整え: 警告の名前と文言を `monitoring-design.md` にそろえる（日本語）。
  - 対象: `src/main/java/bouquet/privacy/calculation/`、テスト、`build.gradle.kts`。
  - 完了条件: 通る。3 クラスのクラス単位の行の通過が 95% 以上。
  - 追跡: BR48.1、BR48.2、BR50.1、NFR7.48、NFR7.49、NFR10.40、NFR15.9、NFR13.10。
- [x] Step 9: `privacy/calculation` その 3（`BackupNames`、`BackupRetention`、`RestoreGuards`）
  - 赤: `BackupNames`（`bouquet-[0-9]{8}-[0-9]{6}(-[0-9]{1,2})?\.dump` の形。`../`、絶対のパス、`;`、`$()`、改行、128 文字超を拒む。名前の時刻が日本時間）。`BackupRetention`（作った日に 30 日を足した日以降。種類（`daily`、`upgrade`、`manual`、`before-restore`）を問わない。12 月 1 日の控えは 12 月 31 日に消え 12 月 30 日までは残る。一覧のない控えは名前の日付、それもなければ更新日時。`manual-` で始まる古い写しは対象外）。`RestoreGuards`（断り 6 つ: 控えがない、読めない、版が新しい、求めの記録の保管場所が読めない、31 日より前、戻す前の写しを取れない。`--allow-old-backup`、`--without-erasure-records`、`--skip-safety-copy` だけが各断りを通す。一覧がない控えは件数の確かめを省いて警告する）。
  - 緑: 3 クラスと結果の型を作る。`calculationClasses` に足す。
  - 整え: 断りの文言を `rules.md` の BR49.3 の文言にそろえる。
  - 対象: `src/main/java/bouquet/privacy/calculation/`、テスト、`build.gradle.kts`。
  - 完了条件: 通る。3 クラスのクラス単位の行の通過が 95% 以上。
  - 追跡: BR49.1、BR49.2、BR49.3、NFR3.50、NFR3.53、NFR9.17、NFR9.19、NFR13.10。
- [x] Step 10: クラス単位の行の割合の規則を確かめる
  - 赤: 11 のクラス（`RetentionCutoff`、`ErasureProgress`、`ErasureRules`、`LedgerLines`、`LedgerRetention`、`ServiceStateRules`、`DailySchedule`、`BackupNames`、`BackupRetention`、`RestoreGuards`、`StatusRules`）のそれぞれについて、テストを一時的に外すと `calculationCoverage` が失敗しクラス名が出ること。クラス名を一時的に綴り違いにすると `calculationTargetsExist` が失敗すること。`privacy/calculation` のパッケージの規則も 1 回確かめる。
  - 緑: なし（確かめだけ。外したものを元に戻す）。綴りが `logical-components.md` の名前と違えば、実際の名前に合わせる。
  - 整え: 外したテストと誤りを元に戻し、通ることを確かめる。
  - 対象: `build.gradle.kts`（変更なし）、`tdd-evidence.md`。
  - 完了条件: 外した状態で失敗し、元に戻すと通る。結果を `tdd-evidence.md` に残す。
  - 追跡: NFR13.10、NFR 13.7。

### 保存と取引

- [x] Step 11: K8 の足し（`anonymizeOrders` の `limit` と `after`、`listUnshippedOfCustomer`、`listOrderNumbersOfCustomer`、`advanceOrderNumberTo` の `atLeast`）
  - 赤: `anonymizeOrders`（`expiredAsOf` に今日を渡す）が、まだ消していない対象を注文番号の順に `limit` 件まで消し、今回消した番号だけを返し、`limit` まで消したときだけ最後の番号を `next` に入れる。前に消した受注の番号を返さない。`customerId` で呼ぶと、その得意先の全受注（状態を問わない）の番号を前に消したものを含めて返す（`limit` は使わない）。個人情報の 5 つが空になり `anonymized_at` が入り、最初に消した日時は何度行っても変わらない。受注の版、状態、商品、価格、材料、日付が変わらない（版を進めない）。V5 の `CHECK` を満たす。境目（期限の日、翌日）は手順 6 と同じ答え。`listUnshippedOfCustomer`（受付済みと結束済み。注文番号と状態）。`listOrderNumbersOfCustomer`（小窓の件数を数えるためだけ。取引では呼ばない）。`advanceOrderNumberTo`（`atLeast` なしは今までどおり。`atLeast` ありは、今の値、戻した後の表の最大の番号、`atLeast` の最も大きいものに進む。何度行っても同じ）。
  - 緑: `Ordering` と `OrderStore` に足す（呼び元は `privacy` だけ。手順 18 の ArchUnit で確かめる）。期限の判定は `RetentionCutoff` を呼ぶ 1 か所にする。
  - 整え: 他の `Store` の書き方にそろえる。
  - 対象: `src/main/java/bouquet/ordering/`、`src/integrationTest/...`。
  - 完了条件: 通る。実行の計画のテスト（手順 33 の後）で部分索引が使われる。
  - 追跡: BR45.1、BR45.2、BR45.3、BR46.3、BR49.5、AC9.2.1、AC9.2.2、AC9.2.6、NFR7.44、NFR7.51、NFR2.29、NFR8.10。
- [x] Step 12: K9 と K3 の足し（`Accounts` の休止と得意先の停止、`anonymizeEntries`、`endAllSessions`）
  - 赤: `suspendCustomer`（得意先を使えない状態にし、ログインの状態を終え、確定の途中の注文の終わりを待つ。待つ上限 10 秒。待ちきれなければ `suspend-timeout`）、`resumeCustomer`（使える状態に戻し、版を 1 進める）、`anonymizeCustomer`（氏名、メールアドレス、パスワードの情報を消し、`isActive` を「いいえ」、`anonymized_at` を入れ、版を 1 進める）。消した得意先のログインの答えが、存在しないメールアドレスと同じ形。同じメールアドレスで新しく登録でき、新しい `customerId` になり、過去の受注は新しい履歴に出ない。`suspendService`、`resumeService`、`getServiceState`（休止中は `identifyStaff` と `identifyCustomer` が `service-suspended`）。`endAllSessions`（社内と得意先のログインの状態をすべて終える。何度行っても同じ。件数が保存場所と合う）。K3 の `anonymizeEntries`（注文番号と得意先の番号で選び、`personal_content` を空にして `anonymized_at` を入れる。`content`、日時、担当者、種類、対象は変えない。前に消した番号を渡しても壊れない。`bouquet_app` の列の権限で動く）。
  - 緑: `Accounts` と `OperationLog` に足す。`service_state` の読み書き。呼び元の制限（`suspendService`、`resumeService`、`endAllSessions`、`anonymizeCustomer`、`suspendCustomer`、`resumeCustomer`、`anonymizeEntries` は `privacy` だけ）は手順 18 で確かめる。
  - 整え: `service-suspended` の文言を U1 と U5 の受け取り側にそろえる（社内「ただいま休止しています。管理者に連絡してください。」、得意先「ただいま休止しています。しばらくしてから、もう一度お試しください。」。理由は出さない）。
  - 対象: `src/main/java/bouquet/accounts/`、`operationlog`、テスト。
  - 完了条件: 通る。
  - 追跡: BR46.3、BR46.4、BR48.1、BR48.3、BR45.2、AC9.2.2、AC9.2.4、NFR3.46、NFR3.48、NFR5.13、NFR10.43。
- [x] Step 13: 期限の消去（`Retention`。区切りの取引）
  - 赤: 1 区切りにつき 1 つの取引で、`anonymizeOrders` と `anonymizeEntries` を同じ取引で呼び、`next` がなくなるまで区切りごとに確定する（区切りの件数は定数 1 か所。初期値 500。手順 37 で 250、500、1,000 の順に測って決める）。取引の中で `SET LOCAL lock_timeout` 3 秒と `statement_timeout` 5 秒。区切りの失敗（差し込み）で、その区切りだけが前と同じで、確定した区切りは残り、次の処理が続きをやり直して成功する。**36,500 件を 10 番目の区切りの中で止めて、次の処理で続きが成功する**。何度行っても結果が同じ。受注の版を進めない。同じ受注の届け日の変更、結束、出荷と重なっても行き詰まり 0（押さえる順）。「今日」は取引の外で 1 度だけ決める。件数（消した受注、消した記録）を結果に残し、注文番号を 1 件ごとに出さない。
  - 緑: `Retention` を作る。再試行は取引の単位で行う。
  - 整え: 区切りの件数の定数を 1 か所にする。
  - 対象: `src/main/java/bouquet/privacy/Retention.java`、テスト。
  - 完了条件: 通る。
  - 追跡: BR45.2、BR45.3、NFR7.44、NFR2.32、NFR1.50、NFR8.10、AC9.2.1。
- [x] Step 14: 求めの記録（`LedgerFiles`、`ErasureLedger`、`RestoreMarkerStore`、`DailyRunStore`）
  - 赤: 1 求め 1 ファイルの追記型（`ledger/erasure/<求めの番号>.jsonl`。1 ファイル 4 行以内、1 KB 以内）。書いた内容が保管場所に確かに残ってから次に進む（`force` と読み戻し）。**`LedgerFaults` で `force` の失敗、満杯、権限の失敗を差し込む**: `checking` が書けなければ `ledger-unavailable` で何も行わない。`executing` が書けなければ `interrupted`。最後の行の壊れは捨て、途中の壊れは自動で進めない。追記の冪等。氏名、メールアドレス、注文番号がファイルにない。`RestoreMarkerStore`（`ledger/restore-marker.json`。一時のファイルから名前を替える。`stage` が `restoring` か `redoing`、`orderNumberFloor`、`safetyCopyName`、`ledgerMissingAccepted`）と `DailyRunStore`（`ledger/daily-run.json`）が同じ書き方で、控えの外にある。ディレクトリは 0700、ファイルは 0600。起動のときの `ledger/.probe` の確かめ（書けなければ起動は止めず、状態に示し、求めの操作だけ断る）。得意先の番号から求めへの対応を引ける。
  - 緑: `bouquet.privacy` に 4 つの部品を作る。
  - 整え: ファイルの書き方（一時のファイル、`force`、名前の替え）を `LedgerFiles` 1 か所にする。
  - 対象: `src/main/java/bouquet/privacy/`、`src/test/.../LedgerFaults.java`（テストの側だけ）、テスト。
  - 完了条件: 通る。差し込みの部品が製品の jar に入っていない（ArchUnit か jar の中身の確かめ）。
  - 追跡: BR47.1、BR47.2、BR52.4、NFR7.45、NFR7.46、NFR9.20、NFR9.21、NFR2.31、NFR3.52、NFR4.15。
- [x] Step 15: 求めの門と手順（`ErasureGate`、`ErasureQueue`、`WaitBudget`、`ErasureService`）
  - 赤: 手順は `rules.md` の BR46.2 の 1 から 7 のとおり。(1) 得意先を読む。なければ `not-found`、消去済みなら `already-erased`。(2) `requestErasure` だけ、得意先の版を比べ、違えば `changed-by-other`。終わっていない求めがあれば、新しく作らず続きから進める。(3) 受注が `MAX_ORDERS` を超えれば `too-many-orders`（求めの最初と、得意先を止めた後の 2 回数える）。(4) `checking` を確かに書く。(5) `suspendCustomer`（10 秒まで待つ。待ちきれなければ得意先は使える状態のまま `declined`（`suspend-timeout`）で、勝手に続きで実行されない）。(6) `listUnshippedOfCustomer` が 1 件でもあれば `declined` を書き、`resumeCustomer` と `customer.erasure-declined` を 1 つの取引で行い、注文番号と状態を返す。(7) なければ `executing` を書き、1 つの取引で `anonymizeCustomer`、`anonymizeOrders`（`customerId`）、`anonymizeEntries`、下書きの削除（`deleteDraftOfCustomer`）、`customer.erasure-completed` を行い（得意先、受注の順に押さえる。`SET LOCAL lock_timeout` 3 秒、`statement_timeout` 4 秒）、`completed` を書く。取引の中で出荷前を確かめ直さない。同じ得意先は順番待ち（待ちは門の待ちと合算で 1 つの 5 秒の予算）、違う得意先は同時に 2 件。`ConcurrencyLimit` に `run(Duration, Supplier)` を足す。`BusyException`、`lock_timeout`（55P03）、行き詰まり（40P01）、接続待ちを `lock-timeout`（原因 `gate`、`lock`、`connection`、`deadlock`）に写す。**後始末の確かめ**: 各テストの終わりで、求めの門の使用中が 0、`pg_stat_activity` の接続が基準に戻る（`LeakCheck`）。**BR52.1 の確かめ**: 個人情報を持つ項目の一覧（`entities.md`）の全項目が、期限と求めのそれぞれで消えること。受注、得意先、下書き、操作の記録の列を実際の表から読み、個人情報らしい列で一覧にないものがあれば失敗するテスト。
  - 緑: `privacy` に作る。
  - 整え: 拒みの種類と文言を `rules.md` の「violation」にそろえる。
  - 対象: `src/main/java/bouquet/privacy/`、`ConcurrencyLimit`（足し）、テスト。
  - 完了条件: 通る。`LeakCheck` が全テストで通る。
  - 追跡: BR46.1、BR46.2、BR46.5、BR46.6、BR47.2、BR52.1、AC9.2.2、AC9.2.3、NFR7.41、NFR7.43、NFR3.44、NFR3.49、NFR8.10、NFR1.48。
- [x] Step 16: 取引の「全部かゼロ」と、止まった所からの続き（P1 から P6）
  - 赤: 消す取引の 6 つの点（`reliability-design.md` の 2.5）へ失敗を差し込む（`FailingStore` の 4 つの方法）。5 つの表（`customer`、その得意先の `shop_order`、`operation_entry`、`order_draft`、`customer_session`）が全行の完全一致で前と同じ。再実行が成功する。**止める場所 P1 から P6**（`KillPoint` で処理を途中で捨てる）: 求めを記録した直後、得意先を使えなくした直後、`executing` を書いた直後、取引の中、`completed` を書く前、`declined` を書いた直後。それぞれで、続き（起動、1 日 1 回の処理、S9 の「もう一度行う」）のどれからでも成功し、結果が同じ。取引の途中で止めたとき、何も消えていない。取引の確定後に `completed` を書く前で止めた続きは、何も変えず `completed` を書いて終える。`declined` で得意先が使えないままのものを、続きが `resumeCustomer` で戻す。止まった求めの得意先は、終わるまでログインできない。続きに失敗したら求めが残る。`resumeStalledRequests`（古い順、1 件ずつ）、`resumeErasureOfCustomer`（版を比べない）、`listStalledRequests`（得意先の番号と求めた日だけ。氏名を出さない）。起動のとき、画面を開く前に非同期で続ける。
  - 緑: 続きの経路を 1 つの入口にそろえる。
  - 整え: 差し込みの名前を P の番号にそろえる。
  - 対象: `privacy`、テスト（`FailingStore`、`KillPoint` はテストの側）。
  - 完了条件: 通る。繰り返しても通る。
  - 追跡: BR46.3、BR46.2、BR47.2、BR47.3、BR46.6、AC9.2.2、NFR7.41、NFR7.42、NFR7.45。
- [x] Step 17: 同時の操作、門と接続、押さえる順
  - 赤: 同じ得意先に 2 人が同時に「消す」（各 100 回。1 つだけが進み、後の人は `in-progress` か `already-erased`）。違う得意先 10 件を同時に（同時に進むのは 2 件まで。待ちきれないものは `lock-timeout`（原因 `gate`）で断られ、再試行で成功する。順番待ちと門の待ちが合算で 5 秒）。確定の途中の得意先に「消す」（10 秒まで待つ。確定が先なら出荷前の受注が見つかり、後なら断られる。取りこぼしがない）。消す取引と、同じ受注の届け日の変更、結束、出荷、期限の消去の区切りが重なっても、行き詰まり 0（押さえる順は得意先、受注の注文番号の順）。通常の `lock-timeout` は 0 件。**求めの門を 2 席埋めても、共通の門、`StaffReadGate`、`CalendarGate` の席が動かない**（U8 は通らない）。命令の JVM の接続が `pg_stat_activity` で 3 本（`bouquet-command`）を超えない。`BusyException` が「ただいま休止しています」の画面に流れず、社内の枠で内容を残して返る（「混み合っています。もう一度お試しください。」）。**各テストの終わりで、門の使用中が 0、接続が基準に戻る（`LeakCheck`）。貼り付きを検出したら、そのテストを失敗にする**。
  - 緑: 手順 15 の順と門を直す。
  - 整え: テストの名前を既存にそろえる。
  - 対象: `src/integrationTest/...`。
  - 完了条件: 繰り返しても通る。
  - 追跡: BR46.5、BR46.2、NFR7.43、NFR7.47、NFR2.33、NFR1.52、NFR7.35。
- [x] Step 18: `PrivacyProtection` の公開の入口と ArchUnit の規則
  - 赤: 公開の 4 つ（`previewErasure`、`requestErasure`、`listStalledRequests`、`resumeErasureOfCustomer`）は最初が `Accounts.identifyStaff(actor)` で、取引の前。得意先の ID では全部拒否される。専用の入口（`resumeStalledRequests`、`runDaily`、`runRetention`、`redoAfterRestore`）は画面から呼べない。ArchUnit: `privacy` の外へ公開する型と入口は 4 つの入口と結果の型だけ。専用の入口の呼び元は `privacy`、`cli`、起動の追い付きだけ。`Accounts.suspendService`、`resumeService`、`endAllSessions`、`anonymizeOrders`、`anonymizeEntries`、`anonymizeCustomer`、`suspendCustomer`、`resumeCustomer`、`RestoreMarkerStore.clear` の呼び元は `privacy` だけ。`customerweb` が U8 の入口を呼ばない。**要求の道の一覧を自動で作り、専用の入口の名前も同じ働きの道もないこと**。`staffweb`、`customerweb`、`web` が専用の入口を呼ばない。U8 の命令が `WebApplicationType.NONE` で動く。外の命令の起動が引数の並びで、シェルを通さない（`RuntimeProcessTest`）。押さえる順（得意先、受注の注文番号の順）が U5 から U7 と輪にならない。
  - 緑: `PrivacyProtection` を作り、規則を足す。
  - 整え: 規則の名前。
  - 対象: `privacy`、ArchUnit のテスト。
  - 完了条件: 通る。
  - 追跡: BR52.2、NFR3.44、NFR3.45、NFR3.46、NFR7.47。

### 休止

- [x] Step 19: 休止の旗、共通の入口、`HealthProbe`
  - 赤: `ServiceFlag`（記憶の中の旗）と `ServiceFlagInitializer`（起動のとき、**印を先に、次に表**を読む。印が読めなければ `restoring`）。起動の動き: 印なしはふだん。`restoring` は**表に書かず、消し直しも行わず**、旗だけ立てて画面を受け付け、すべての人を断る。`redoing` は旗を立て、`suspendService`（`restore-redo`）を呼び、消し直しを行う（手順 26 と同じ入口）。印と表の組み合わせ 6 通り。`ServiceStateFilter`（順序 -200。Spring Security の前の 1 か所）と `SuspendedPage`（503、`Retry-After: 300`、`Cache-Control: no-store`。得意先向けと社内向けの文言。理由を出さない。`lang`、見出し、`role="status"`）。**全入口を `RequestMappingHandlerMapping` の一覧から自動で作って呼び、休止の間はすべて 503**（存在しない経路も）。通すのは `/health/live`、`/health/ready`、`/assets/**` だけ。`/health/ready` は 200 で `UP suspended`（保存場所に触れない）。休止を終える順（取引、印、旗）の止まる場所 3 つで食い違わない。休止を勝手に終えない。`HealthProbe` は `service_state` を足した 1 つの文のまま、休止、控えの失敗、`ledger/` の失敗で成功し、保存場所の停止で失敗する。休止の判定は 1 リクエストあたり 1 ミリ秒以内、通常の画面が 5% を超えて遅くならない（測定は手順 38）。
  - 緑: `ServiceFlag`、`ServiceFlagInitializer`、`ServiceStateFilter`、`SuspendedPage`、`HealthProbe` を作る、足す。
  - 整え: 休止中の文言を 1 か所の部品にする。
  - 対象: `shared`、`privacy`、`web`、`HealthProbe`、テスト。
  - 完了条件: 通る。
  - 追跡: BR48.1、BR48.2、NFR3.47、NFR3.54、NFR7.49、NFR10.41、NFR1.56。
- [x] Step 20: `PhotoMaintenance` の休止中の飛ばしと、時計で動く仕事を数えるテスト
  - 赤: 休止の旗が立っている間、`PhotoMaintenance.cleanUp` が写真を消さず、`photo.cleanup-skipped` を出す。時計と起動で動く仕事（`@Scheduled`、`ApplicationReadyEvent`、`SmartLifecycle`）を自動で数え上げ、期待の一覧（`PhotoMaintenance.cleanUp`、`DailyRunner` の 2 つ、`ServiceFlagInitializer`、`SweepThrottle` の裏のスレッド）と一致することを確かめる。一覧の各仕事が、休止の間に保存場所へ触れない（`ServiceFlagInitializer` は例外）ことを、旗を休止にして呼ぶテストで確かめる。一覧にない仕事を足すと落ちる。
  - 緑: `PhotoMaintenance` に旗の確かめを足す。
  - 整え: なし。
  - 対象: `PhotoMaintenance`、ArchUnit のテスト。
  - 完了条件: 通る。
  - 追跡: BR48.1、BR50.1、NFR7.49、NFR3.47。

### 控え

- [x] Step 21: `BackupService`（控えを作る）
  - 赤: 控えの作成 9 段（同じ日の `daily` の重複の判定、仮の名前、`pg_dump`、読めることの確かめ（目次）、検査用の値、一覧、名前の替え、後始末）。**時点の印（スナップショット）で、書いている間の変更が控えにも一覧にも入らない**。一覧に受注の件数、入荷分の件数と残りの本数の合計、発注の件数と本数の合計、表の変更の番号、版の名前が入り、同じ時点の値。書きかけが一覧にも戻す対象にも出ない。7 の後 8 の前で止めた孤立した一覧が次に消える。失敗の原因ごとの後始末と記録（`no-space` を含む）。**`pg_restore --list` の出力の終わりが遅れて届いても、正しい控えを失敗と見ない**。標準エラーを 4 KB だけ読み種類に分ける。10 分の上限で止め、書きかけを消す。圧縮は `zstd:1`、`nice -n 10`。4 つの種類が同じ形（使い手: `daily`、`manual` は `bouquet_backup`、`upgrade`、`before-restore` は `bouquet_owner`）。パスワードは環境の値（`PGPASSWORD`）で渡し、`ProcessBuilder` の引数の一覧にない。ファイルは 0600、`.partial`、`.tmp` が残らない。作れなかったら失敗を知らせ、業務は止まらない（`/health/ready` は成功のまま）。一覧に個人情報がない。結束を走らせたまま控えを取れる（U7 の 5 つの確かめは手順 26 と 34 で）。
  - 緑: `bouquet.privacy.backup` に `BackupService`、`BackupProcess`、`BackupManifest` を作る。接続は `bouquet-backup`（時点の印を持つ 1 本と `pg_dump` の 1 本）。
  - 整え: 外の命令の起動を `BackupProcess` 1 か所にする（引数の並び。シェルを通さない）。
  - 対象: `src/main/java/bouquet/privacy/backup/`、`BackupServiceTest`。
  - 完了条件: 通る。
  - 追跡: BR49.1、NFR9.14、NFR9.15、NFR9.16、NFR9.22、NFR4.16、NFR3.51、NFR10.37。
- [x] Step 22: 控えの一覧の読み取りと 30 日の消去、手の写し
  - 赤: `BackupCatalog`（一覧の読み取り。一覧のない控えは名前の日付。1 つ 10 ミリ秒以内の見込みは手順 38 で測る）。30 日の消去（`BackupRetention`。種類を問わない。消せなかったものは残し、失敗として記録し `status` に出す）。**消せなかった控えが残る間は、その控えより後に終えた求めの記録を消さない**（`LedgerRetention`）。`upgrade` が取る写しと、手で取る写しも同じ形（名前、一覧、確かめ）で、種類 `upgrade`、`manual`。**`manual-` で始まる古い写しは消さず、戻す対象にも出さない**。一覧のない古い控え（`bouquet-20261225-110642.dump` のような今の `backups/` の中身）は戻せるが件数の確かめを省いて警告する。勧告ロック（`pg_try_advisory_lock`。鍵は定数 1 つ。`bouquet_app` の枠の外の直接の接続 1 本 `bouquet-daily-lock`）を、控えの作成、1 日 1 回の処理、起動の続き、手元の命令が同じ鍵で使い、2 つ同時に起動して 1 つだけが動く（別のプロセスを含む。接続が切れれば外れる）。
  - 緑: `BackupCatalog`、30 日の消去、`AdvisoryLock` を作る。
  - 整え: 名前の判定を `BackupNames` 1 か所にする。
  - 対象: `privacy.backup`、`AdvisoryLock`、テスト。
  - 完了条件: 通る。
  - 追跡: BR49.1、BR49.2、BR47.4、NFR9.17、NFR14.14、NFR2.30、NFR3.52、NFR3.50、NFR7.48、NFR2.33。
- [x] Step 23: `ConnectionPools.command`（3 本）、命令の足し、`StatusMain`
  - 赤: `bouquet.database.pool` の設定値（`main`、`command`、`migration`）で選ぶ。`command` は最小の待機 0、3 本、時間の上限は `main` と同じ。命令の JVM（`check-orders`、`check-data`、`create-admin`、`daily`、`restore-redo` ほか）が `pg_stat_activity`（`bouquet-command`）で 3 本を超えない。`backup`、`daily`、`restore-import`、`restore-redo`、`rollback-check` の命令（`WebApplicationType.NONE`）。`status` は Spring の文脈を起こさない軽い主クラス `StatusMain`（約 1 秒。接続の待ち 2 秒、文 2 秒）。保存場所が使えないときも、読めた分と理由を示し、5 秒以内に落ちずに終わる。使えるときは 3 秒以内。警告があれば終了番号 1、なければ 0。U7 までの `status` の出力と終了番号は変えない。出力は日本語、氏名やパスワードを出さない。
  - 緑: `ConnectionPools`、`CommandActions`、`StatusMain` を足す。
  - 整え: 命令の出力の形をそろえる。
  - 対象: `shared.database`、`cli`、テスト。
  - 完了条件: 通る。U1 から U7 の命令のテストが通ったまま。
  - 追跡: NFR1.52、NFR2.33、NFR14.13、NFR3.50、NFR10.39、NFR11.19、NFR15.10。
- [x] Step 24: `Dockerfile`、`compose.yaml`、`bouquet` の命令（`backup`、`daily`、`status`、`upgrade`）
  - 赤: 入れ物の確かめ（手順 34 の準備と手順 2、3、15）が見る事実を、先にシェルのテストか `docker/test` の小さな確かめとして書く: 入れ物の中の `pg_dump --version` と `pg_restore --version` が 18、入れ物の `LABEL bouquet.commands` が `u8`、`.env` に `DB_BACKUP_PASSWORD`（`[0-9a-f]{48}`、0600）、`backups/` と `ledger/`、`ledger/erasure/` が 0700、役目 `ops` の環境に命令ごとの値だけがある（`daily` に `DB_OWNER_PASSWORD` がない）、`up` で `ops`、`restore`、`redo` が起動しない。
  - 緑: `Dockerfile` の最後の段の最初（`WORKDIR` の前、`USER` の前）に 1 つの `RUN`（PGDG の署名の鍵を `signed-by` で固定し、指紋を照合し、`postgresql-client-18` だけを `--no-install-recommends` で入れ、`pg_dump --version` と `pg_restore --version` が 18 で始まることを確かめ、`curl`、`gnupg` を `purge` し、`apt` の一覧を消す）と `LABEL bouquet.commands="u8"`。`compose.yaml` に役目 `ops`、`restore`、`redo`（`profiles: [ops]`。`x-app` を使い 1 GB。`depends_on` は `db` だけ。`app` の `depends_on` に入れない）、`app` に `./backups`、`./ledger`、`DB_BACKUP_PASSWORD`（`${DB_BACKUP_PASSWORD:-}`）。`migrate` に `DB_BACKUP_PASSWORD`（`backups` は足さない）。`bouquet` に `backup [--force]`、`daily`、`status` の拡張、`upgrade` の流れ（`.env` に足す、入れ物を作る、`migrate --pending`、止める、`ops` の `backup --kind upgrade`、起動）。`back_up()` と `KEPT_BACKUPS=5` を廃止。`load_settings` が `umask 077` で作り `chmod 700`。`require_backup_password`。`.gitignore` に `ledger/`、`.env.example` に `DB_BACKUP_PASSWORD`。取りに行けないとき「入れ物を作れませんでした。版は上げていません。今の版のまま動いています。インターネットにつないでから、もう一度動かしてください。」で、表にも仕組みにも触れる前に止まる。
  - 整え: 命令の使い方の案内、知らない指定は終了番号 2。
  - 対象: `Dockerfile`、`compose.yaml`、`bouquet`、`.gitignore`、`.env.example`、`docker/test/`。
  - 完了条件: 入れ物が作れ、上の事実が成り立つ。`app` のメモリ（1,536 MB）で足りるかを手順 40 で確かめる。この PC で動いている仕組みに触らない。
  - 追跡: NFR14.13、NFR14.14、NFR14.15、NFR6.8、NFR3.51、NFR3.52、NFR4.16、NFR4.17、NFR9.22。

### 戻す

- [x] Step 25: `RestoreImport`（確かめ、印、戻す前の写し、取り込み、表の変更）
  - 赤: `RestoreImportTest`。戻す前の断り 6 つと、それを通す指定 3 つ（`--allow-old-backup`、`--without-erasure-records`、`--skip-safety-copy`。指定は記録に残る）。名前の形の確かめ（`../`、絶対のパスなど）。控えの表の変更の番号が新しすぎる控えを断る。一覧がない控えを警告つきで戻す。印の作り方（`restoring`。戻す前の連番の値を `orderNumberFloor` に）、戻す前の写し（`before-restore`）は最初の 1 回だけ取り、取り直さない。取り込み（`pg_restore --clean --create`、`-j 2`。`-j 3` との比べは手順 39）に失敗すると印は `restoring` のまま残り、同じ命令をもう一度行うと取り込みからやり直す。取り込みと表の変更がともに終わってから `redoing` に書き換える。**U8 より前の控え（V7 まで）を戻すと、履歴が 7 に戻り、V8 がもう一度動いて成功する**（`service_state`、索引、`bouquet_backup` が残ったまま。休止の行はその値のまま）。`restore` の入れ物の環境の値（`DB_OWNER_PASSWORD`、`DB_BACKUP_PASSWORD`）。
  - 緑: `bouquet.privacy.restore.RestoreImport` と、`restore-import` の命令を作る。
  - 整え: 断りの文言を `rules.md` の BR49.3 の文言にそろえる。
  - 対象: `privacy.restore`、`cli`、テスト。
  - 完了条件: 通る。
  - 追跡: BR49.3、BR49.6、NFR9.19、NFR3.50、NFR3.53、NFR7.50、NFR10.38、NFR14.11。
- [x] Step 26: `RestoreRedo`（消し直しと確かめ (a) から (f)）
  - 赤: `RestoreRedoTest`。`redoAfterRestore` の順: (1) 休止を始める（すでに休止ならそのまま）、(2) `endAllSessions`、(3) `advanceOrderNumberTo`（`orderNumberFloor` を `atLeast` に。戻す前の最大の番号より大きいところから始まる）、(4) 期限の消去（今日を渡す。版を進めない）、(5) 求めの記録のすべての求めを古い順にもう一度行う（`completed` と `executing` は取引から。出荷前の確かめはやり直さない。`checking` は得意先を止めるところから。`declined` は得意先が使える状態であることだけ確かめる）、(6) 入力の途中の内容、ログインの状態、ログインの失敗の記録の期限切れを消す。何度呼んでも結果が同じ。**消し直し**: 控えの時点で個人情報があった得意先が、戻した後に消えている。確かめ (a) から (f)（(a) 取り込み直後の件数と本数が一覧と一致、(b) 消し直しの後も同じ、(c) `check-orders` がずれ 0（結束の整合を含む）、(d) 期限が過ぎた受注と求めの得意先に個人情報が残らない、(e) `checking` が残らない、(f) 写真の不足を警告する（止めない））を**1 つずつ失敗させて、休止が終わらず、終了番号が 0 でない**。失敗したら休止のまま、印は `redoing` のまま。成功したら、表の再開と K3 の `system.restored`、印、旗の順に終える。結束を走らせたまま取った控えを戻した後に、U7 の 5 つの確かめ（NFR 9.13。入荷分の不変条件ほか）が成り立つ。起動のときの `redoing` の続きが同じ入口を呼ぶ。
  - 緑: `RestoreRedo` と `restore-redo` の命令を作る。
  - 整え: 命令の最後の出力（戻した控えの名前、消し直した件数、確かめの結果、戻す前の写しの名前）。
  - 対象: `privacy.restore`、`cli`、テスト。
  - 完了条件: 通る。
  - 追跡: BR49.4、BR49.5、BR48.3、BR45.2、BR46.3、BR52.1、AC9.2.5、NFR7.50、NFR7.51、NFR9.18、NFR3.54、NFR5.13、NFR10.38。
- [x] Step 27: `./bouquet restore`、`--continue`、`rollback-check`、`rollback` の順
  - 赤: シェルの確かめ（入れ物の確かめの手順 8、9、11 の元）。`restore <控えの名前> [指定]` が名前の形を確かめ、動いている `ops`、`restore`、`redo` の入れ物がないことを確かめ（重ねない）、`compose stop app`（猶予 30 秒）、`restore`、`redo`、`launch` の順に動かす。知らない指定は終了番号 2。`--continue`（印が `redoing` なら `redo` から。`restoring` なら案内。印がなければ「戻す途中ではありません」）。動かす人が打つ命令は 3 つ以内（`backup`、`restore`、`status`）。`rollback` が、**`APP_VERSION` を替える前に、今の版（U8）の入れ物で `rollback-check` を動かす**（印がある、止まった求めがある、のどちらかなら戻さず案内して終了番号 1。今の版が変わらない）。`--force-rollback`（名前は仮。人の判断の行 10）のときだけ戻し、`rollback.forced` を残す。U8 の命令がない版（U7 以前）では、`backup`、`daily`、`restore` は「今の版（U7）にはこの命令がありません。」で終了番号 1。`status` は「この版には U8 の確かめがありません。」を添える。判定は入れ物の `LABEL`（版の名前や Git の番号に頼らない）。
  - 緑: `bouquet` に足す。
  - 整え: 案内の文言を `docs/operations.md` と同じ言葉にする。
  - 対象: `bouquet`、`docker/test/`。
  - 完了条件: 通る（実際の命令は手順 34 の入れ物の確かめで通す）。
  - 追跡: BR49.3、BR49.6、NFR14.12、NFR14.13、NFR7.50、NFR3.53。

### 毎日の処理と見守り

- [x] Step 28: `DailyRunner`（1 日 1 回の処理）
  - 赤: 6 つの段を順に行う: (1) `resume-requests`、(2) `retention`、(3) `purge`（`purgeExpiredDrafts`、`purgeExpiredSessions`、`purgeExpiredAttempts`。写真と社内のログインの状態の掃除は呼ばない）、(4) `backup`、(5) `backup-cleanup`、(6) `ledger-cleanup`。**1 つの段が失敗してもほかを行う**。失敗した段は `stepResults` に手がかり（個人情報を含めない）と共に残し、同じ日の自動のやり直しをしない。時計は `@Scheduled(cron, zone = "Asia/Tokyo")` の 2:00 と、追い付き（起動のとき、`initialDelay` 5 分、1 時間ごと）。どちらも仕事を専用の単一スレッド `daily` に渡すだけ（`PhotoMaintenance` のスレッドを占有しない）。動かなかった日は起動のときに追い付く（今日まだ一度も始めていないときだけ）。休止の間は行わず、休止を終えた後に追い付く。同時に 2 つ動かない（勧告ロック。手で動かしたときも）。動いているときに時刻が来たら飛ばす。段 1 は、手で動かすときは最後に書いてから 2 分以上たった求めだけを続ける（`staleAfter`）。結果を `system.daily-run` として操作の記録に 1 件、段ごとの結果と件数を言葉で（個人情報と注文番号なし）。入れ物の時刻帯を UTC と日本時間の両方にして結果が同じ。同じ日に `daily` の控えがすでにあれば `skipped`。
  - 緑: `DailyRunner` を作る。`DailyRunStore`（手順 14）に書く。
  - 整え: 段の名前を設計書にそろえる。
  - 対象: `privacy`、テスト。
  - 完了条件: 通る。
  - 追跡: BR50.1、BR50.2、BR47.3、BR47.4、BR49.1、BR49.2、BR45.2、NFR7.48、NFR10.36、NFR1.57、NFR15.9。
- [x] Step 29: 見守りの出来事、`status` の警告、個人情報を出さないことの走査
  - 赤: 出来事（`monitoring-design.md` のとおり。求め、期限の消去、1 日 1 回の処理の各段、控えの作成と検査と消去、戻す手順の各段 `restore.step-completed`、休止の始まりと終わり、`backup.completed`（`millis`、`sizeBytes`）ほか）が出て、欄名が数え方（手順書）と合う。**`PrivacyLogTest`**: 既知の個人情報の文字列を入れた得意先で U8 の流れのすべてを動かし、`logs/`、`ledger/`、`backups/` の一覧、命令の標準出力と標準エラー、要求の記録を走査して 1 件も見つからない。`ProcessBuilder` の引数の一覧にパスワードがない。`PrivacyMessages` の文言に英語の混入がない走査。`status` の警告 10 のそれぞれを、1 つずつ作って確かめ、直して 0 に戻る。期限が過ぎて消していない受注が残っていれば警告。
  - 緑: 出来事と警告を足す。
  - 整え: 欄名をそろえる。
  - 対象: `privacy`、`cli`、テスト。
  - 完了条件: 通る。
  - 追跡: BR52.4、BR52.3、BR52.1、NFR10.35、NFR10.36、NFR10.37、NFR10.38、NFR10.39、NFR10.40、NFR10.43、NFR4.15、NFR15.10。

### 画面

- [x] Step 30: `SafeLocation` の `erasure` と S9 の「個人情報を消す」（`ErasureController`）
  - 赤: `SafeLocation` に U8 の名前（`erasure`）を足し、`@RequestParam` の機械の洗い出しのテストに足す。`GET /customers/{id}/erasure`（確かめの小窓。消えるもの、残るもの、元に戻せないこと。出荷前の受注があれば実行を出さず、注文番号と状態と S6 へのリンクを示す。受注が上限を超えるときは理由を文で示す）。`POST /customers/{id}/erasure`（版、`_csrf`。成功は結果の状態 `role="status"`、断りは `role="alert"`）。`POST .../erasure/resume`（「もう一度行う」。版なし）。「やめる」が先にフォーカスを受け、Esc で閉じ、閉じたら開いたボタンへ戻る。二重の送信は 2 回目が `already-erased`。`_csrf` なしは拒否。GET では何も変わらない。検索の語は GET のまま、動作の記録と要求の記録に出さない。S9 の上の「途中で止まっている消去」の枠（得意先の番号と求めた日だけ。「得意先は、終わるまでログインできません。」）。結果の文言（`declined`、`already-erased`、`interrupted`、`in-progress`、`ledger-unavailable`、`changed-by-other`、`lock-timeout`）。`th:text` だけ、`no-store`、`no-referrer`。`registerScreenAction` で「得意先の内容」に「個人情報を消す」を足す（まだ使える得意先にだけ）。
  - 緑: `ErasureController` と S9 の足しを作る。`customerweb` からは何も呼ばない。
  - 整え: 確かめの小窓を既存の `Confirmation` と `dialog.js` の作りにそろえる。
  - 対象: `staffweb`、`web.SafeLocation`、テンプレート、`PrivacyMessages`、テスト。
  - 完了条件: 通る。
  - 追跡: BR46.1、BR46.6、BR47.3、BR51.2、AC9.2.2、AC9.2.3、NFR3.44、NFR3.45、NFR3.49、NFR11.17、NFR15.10、NFR1.47。
- [x] Step 31: 消去済みの表示（C4、S6、S7、S9、S11）と探し方
  - 赤: 消去済みかどうかは `anonymized_at`（得意先、受注）と `isAnonymized`（操作の記録）で決め、欄が空であることでは決めない。C4、S6 の内容、S7 の出荷の区切りの届け先の欄に「個人情報は消去済みです」（同じ文言を画面の部品 1 つで持つ）。S6 の検索の結果の行の得意先の氏名と届け先の氏名は「消去済み」。S9 の消去済みの得意先は氏名とメールアドレスの代わりに「消去済み」で、「個人情報を消す」と「仮のパスワードを出す」を出さない。S11 は「個人情報は消されています。」。商品、届け日、出荷日、状態、価格、材料は読める。**消した受注は氏名では見つからず、注文番号で見つかる**。S9 は消去済みの得意先を氏名とメールアドレスの検索に出さず、番号を知っているときだけ開ける。元の氏名、メールアドレス、届け先、贈り主、メッセージが、画面、検索、動作の記録のどこにも出ない。得意先は、ほかの得意先の受注を見られない。消去済みの得意先のログインの答えが、存在しないメールアドレスと同じ形。同じメールアドレスで新しく登録でき、過去の受注が新しい履歴に出ない。期限の消去の後に、同じ受注の届け日の変更（開いていた画面の版）が成功し、個人情報が復活しない。U7 の版が、消した得意先と受注を例外なく表示する（手順 34）。色だけで示さない。
  - 緑: 表示の部品 1 つと各画面の足し。
  - 整え: 言葉をそろえる。
  - 対象: `staffweb`、`customerweb`（C4 の表示だけ）、テンプレート、テスト。
  - 完了条件: 通る。
  - 追跡: BR51.1、BR51.2、AC9.2.1、AC9.2.4、AC9.2.6、NFR3.48、NFR11.18、NFR1.58、NFR8.10。
- [x] Step 32: ブラウザのテスト
  - 赤: S9 の流れ（探す、開く、小窓で消えるものと残るものを読む、出荷前の受注があるとき実行が出ず一覧が出る、上限を超えるとき理由を文で示す、「やめる」にフォーカス、Esc、消す、結果、止まっている求めの枠と「もう一度行う」）を Chromium と WebKit で。キーボードだけの流れ。消去済みの表示（C4、S6、S7、S9、S11）が文字で、項目の名前と対になる。休止中の画面（`lang`、見出し、`role="status"`、得意先向けと社内向けの文言、理由を出さない、503）。`data-testid`、axe（消去済みの受注、得意先、記録の各画面と休止中の画面で違反 0 件）。幅 360、768、1,280 で S9、C4、休止中の画面が横に動かない。U1 から U7 の既存の画面のテストが通る。
  - 緑: 画面を直す。
  - 整え: 色と表示の整理。
  - 対象: `src/e2eTest/...`。
  - 完了条件: 通る。
  - 追跡: AC9.2.1、AC9.2.2、AC9.2.3、AC9.2.4、NFR11.17、NFR11.18、NFR12.9、NFR3.47、NFR15.10。

### データと運用

- [x] Step 33: `ScaleData` の U8 のデータと実行の計画のテスト
  - 赤: (1) 操作の記録（受注 1 件あたり 8 行、`personal_content` を持つ行 3 行。約 300,000 行。最悪の 8 行を測る列も用意）。(2) 1,000 件の受注を持つ得意先 1 人（出荷済みが大半）と、出荷前の受注を持つ得意先 1 人。(3) 消した受注（`anonymized_at` と個人情報の 5 つが空の形。V5 の `CHECK` を満たす）。(4) 求めの記録 100 件（**実コードの書き方 `LedgerFiles` で作る**。測定用に 900 件を足して 1,000 件）。(5) 控え 40 個（実際の `pg_dump` で 1 つ作り、名前と一覧の日付を替えてコピー）。(6) 期限が過ぎた受注 36,500 件（導入の日にたまった形。測定のときだけ）。(7) 5 年分（`ScaleData.fiveYears`。受注 182,500 件、うち消した約 146,000 件、在庫の増減 約 1,825,000 行。測定のときだけ）。件数の表（`COUNTS`）を更新する。作った直後に `check-orders` がずれ 0（消した受注があっても使用予定の整合が保たれる）。確認用の番号（`CHECK-`）の受注を使わない。`ScaleData` の `ledger/` と `backups/` は一時のディレクトリで、PC のものに触れない。**実行の計画のテスト**: 期限の消去の選び出しが `shop_order_unerased_shipped_idx` と `shop_order_unerased_other_idx` だけを使い、1 年分と 5 年分で読む行の数が同じ。出荷前の確かめと得意先の全受注の番号の読み取りが `shop_order_customer_idx`。`anonymizeEntries` の選び出しが `operation_entry_personal_order_idx` と `operation_entry_personal_customer_idx`（全件の読み取りなら `UNION ALL` の 2 文に書き替える）。索引を落とすと全件の読み取りになりテストが落ちる。足りないと分かったら V8 に `(customer_id, status)` の索引を足す。`EighthMigrationTest` で規模のデータの上げる時間を記録する。
  - 緑: `ScaleData` と `COUNTS` を直す。乱数を使わず、番号から決める。
  - 整え: **影響の確かめ**（手順 40 の前後）。U8 の変更の前後で `perfTest` を `-Punit=u1` から `u8` まで動かし、前に記録した値と比べる。U8 の足しが理由で基準を満たさなくなったら、その測定の記録を新しい入力で取り直す（基準は弱めない）。満たさなければ本人に相談する。
  - 対象: `src/perfTest/.../ScaleData.java`、実行の計画のテスト、`Fixtures`。
  - 完了条件: 通る。作った件数が `COUNTS` と一致し、`check-orders` がずれ 0。
  - 追跡: NFR2.28、NFR2.29、NFR2.30、NFR2.31、NFR2.32、NFR1.51、NFR1.54。
- [x] Step 34: `docker/test/bouquet-test.sh` の U8 の節（U7 の版から U8 へ。16 手順）
  - 赤: 準備の節の更新（`.env` の `DB_BACKUP_PASSWORD`、`backups/` と `ledger/` の権限、道具の版、`LABEL`）。版を上げる、戻すの節を `back_up()` の廃止に合わせる（差し替えの `docker` の確かめは `BackupServiceTest` に移す）。U8 の節「Unit ⑦ の版から Unit ⑧ に上げる」を、U7 の節の後に書く。1 U7 の版（`unit7base`）を作り、受注 4 件と入荷分で `check-orders` が 0。2 `BOUQUET_VERSION=unit8 ./bouquet upgrade`（`.env` に足される、写しが 1 つ（持ち主の使い手。`schemaVersion` が 7）、表が 1 つ増える、索引 4 つ、`bouquet_backup` がログインでき書けない、列の権限、`/health/ready` が 200）。3 `./bouquet backup`（0600、`.partial` なし、一覧と SQL が一致、2 つ同時は 1 つが終了番号 1）。4 出荷前の受注があるときの「消す」（断る、`C1` は使える、求めのファイルが 2 行、操作の記録 1 件）。5 完了（個人情報が空、版と件数は変わらない、同じ POST が `already-erased`、`C2` は残る、`check-orders` が 0）。6 `./bouquet daily` と期限の消去（2 つ同時は 1 つだけ。`bouquet-command` が 3 本以内）。7 `status` と警告（権限、止まった求め、消せない控え、書けない `ledger/`、保存場所を止めても 5 秒以内）。8 控えを戻す（戻す前の写し、消し直し、ログインの状態が使えない、注文番号が重ならない、入荷分の不変条件 5 つ）。9 止める場所で強制終了（印の `stage` を待って `docker kill`。時間で狙わない。`restoring`、`redoing`、起動で続ける、休止を終える順）。10 休止の間の全入口（すべて 503。`PhotoMaintenance` が写真を消さない）。11 `rollback`（印、止まった求め、どちらもなし、`--force-rollback`。順の確かめ。命令ごとの資格を `docker inspect` で）。12 完全に戻す（5 手順）。13 上げ直す。14 U8 より前の控えを戻して V8 が再び動く。15 外向きの通信を止める（`docker/test/compose.isolated.yaml`。`apt.postgresql.org` の名前が引けない状態で `backup`、`daily`、`restore` が成功）。16 待ち受けの口（Unit ⑧。`127.0.0.1` だけ。版は `unit7base unit8 unit8again` の 3 つ）。U7 の節の最後の「待ち受けの口（Unit ⑦）」を U8 の節の最後へ移す。パスワード（`DB_BACKUP_PASSWORD` を含む）、合言葉、Cookie の値を出力に出さない。`BOUQUET_TEST_MEASURE=1` のときだけ動く手元の測定の節（受注 36,500 件を入れ物の保存場所に流し込み、`backup` と `restore` を 3 回）は手順 39。
  - 緑: 動かして通す。
  - 整え: 共通の部分を整える。
  - 対象: `docker/test/bouquet-test.sh`、`docker/test/compose.isolated.yaml`。
  - 完了条件: 16 手順がすべて通り、U7 の節までも通ったまま。この PC で動いている仕組みとデータ、PC の `ledger/`、`backups/` に触らない。`container` の走りの時間を記録する（12 分の閾値は仮）。
  - 追跡: NFR14.11、NFR14.12、NFR14.13、NFR14.14、NFR14.15、NFR6.8、NFR7.50、NFR9.18、NFR9.20、NFR3.52、NFR3.53、NFR5.13。
- [x] Step 35: `docs/operations.md`
  - 緑: `infrastructure-specification.md` の「運用文書の更新項目」の 15 項目を書く: 控えの手順（手の `pg_dump` を `./bouquet backup` に差し替え。写真は引き続き手で写す）、控えが個人情報を含むこと（消した個人情報が控えに最長 30 日残る、戻した後に消し直される、外へ写した控えは写した人が 30 日で消す、FileVault を前提にする）、戻す手順（指定 3 つとその危険、`--continue`、止まる場所と続き、**測った所要時間**、戻す前の写し、確かめ (a) から (f)、U7 の 5 つの確かめ）、注文番号の重なり、`ledger/`（置き場所、消さないこと、壊れた求め、空のとき、書けないとき）、**1,000 件を超えた得意先を消す手順**（持ち主が手で行う。測って決めた上限の値）、休止の見方、1 日 1 回の処理（日本時間 2:00、追い付き、`./bouquet daily`、警告 36 時間）、`status` の警告 10 と対処、足した出来事の数え方（欄名は実際の出力の形を確かめてから書く）、上げる（インターネットが要る、`.env` に 1 行、写しは持ち主の使い手、上げている間は画面が使えない、規模のデータで測った上げる時間）、戻す（U7 の版に。`rollback-check`、`--force-rollback`、完全に戻す 5 手順）、入れ物の道具を新しくする、時刻の決め方、公開の前の見直し、容量、古い手の写し（`manual-`）。
  - 対象: `docs/operations.md`。
  - 完了条件: 書いた手順と SQL が `bouquet-test.sh` と食い違わない。
  - 追跡: NFR14.13、NFR14.14、NFR4.17、NFR7.51、NFR9.18、NFR10.35、NFR10.39、NFR10.40、NFR15.9。

### 測定

- [ ] Step 36: S9 の小窓、消す求め、受注の多い得意先、`MAX_ORDERS`（`perfTest -Punit=u8`）
  - 赤: 規模は手順 33 のデータ（得意先 1 万人、1 人最大 1,000 件）。**各回の前に負荷平均、動いている入れ物、空きメモリを記録し、基準を超えていれば待つ**。S9 の小窓（`previewErasure`、`listUnshippedOfCustomer`、`listStalledRequests`）100 回以上で 95% が 2 秒以内（NFR1.47）。標準の得意先（受注 50 件まで）の `requestErasure` の段ごとと答えまで 95% が 2 秒以内、1 回の書き込みは 95% が 0.05 秒（手順 1 の測定の結果で見直した値。NFR1.48）。受注 1,000 件、操作の記録 8,000 行の得意先の消す取引の `txMillis` が 95% で 3 秒以内、最大 5 秒以内（NFR1.49）。**`ErasureLimits.MAX_ORDERS` を、測って 4 秒に収まる最大の件数で決め直す**（1,000 より大きければ上げる）。各 3 回以上。
  - 緑: 超えたら、読み取りの形と索引を直す。目標は変えない。
  - 整え: 回ごとの値、平均、負荷平均、決めた上限と理由を記録する。
  - 対象: `src/perfTest/java/`、`ErasureLimits`。
  - 完了条件: **3 回すべてで目標を満たしたときだけ `[x]` にする。** 決めた上限を `code-summary.md` に書く。
  - 追跡: NFR1.47、NFR1.48、NFR1.49、NFR2.28。
- [ ] Step 37: 期限の消去の区切り、5 年分、1 日 1 回の処理（`perfTest -Punit=u8`）
  - 赤: 区切りの件数 250、500、1,000 の順に、36,500 件の「たまった日」と 100 件の通常の日で、区切りの取引の長さ（`txMillis`）と全体の時間を測る。区切りの取引が 95% で 1.5 秒以内、最大 3 秒以内（NFR1.50）。**初期値 500 を、基準を満たす最大の値に決める**。5 年分（`ScaleData.fiveYears`）で、年がたっても対象がない日の消去が 95% で 0.1 秒以内、対象 100 件の日が 95% で 1 秒以内（NFR1.51）。1 日 1 回の処理の全体: 通常の日は 20 分以内、たまった日は 60 分以内（NFR1.57）。段ごとの時間。各 3 回以上。各回の前に負荷平均を記録する。
  - 緑: 超えたら、区切りの件数を下げる（1,000、500、250）、取引を短くする、の順で試す（`nfr-design/performance-design.md` の 3 と `reliability-design.md` の 9.3）。目標は変えない。
  - 整え: 決めた区切りの件数と理由を記録する。
  - 対象: `src/perfTest/java/`、`Retention` の定数。
  - 完了条件: **3 回すべてで目標を満たしたときだけ `[x]` にする。**
  - 追跡: NFR1.50、NFR1.51、NFR1.57、NFR2.32。
- [ ] Step 38: 控えの作成、古い控えの消去、休止の判定、消去済みの表示、`status`、`endAllSessions`
  - 赤: 控えの作成（1 年分と 5 年分で各 5 回。`backup.completed` の `millis` と `sizeBytes`。圧縮 `zstd:1`、`nice -n 10`。**通しの負荷の最中にも作る**）。目標 5 分以内、上限 10 分（NFR1.53）、大きさ 150 MB 以内（1 年分。NFR2.30）、`backups/` の合計 5 GB 以内。古い控え 40 個と求めの記録 1,000 ファイルで、消去が 95% で 5 秒以内、一覧の読み取りが 1 つ 10 ミリ秒以内、100 個で 0.1 秒、走査が 0.5 秒以内（NFR1.54、NFR2.31）。休止の判定が 1 ミリ秒以内、休止中の画面が 95% で 0.5 秒以内、通常の画面が 5% を超えて遅くならない（NFR1.56）。C4、S6、S7、S11 を 100 回ずつ（消した受注を含む規模）で U5 から U7 の目標のまま（NFR1.58）。`status` は使えるとき 3 秒以内、止めたとき 5 秒以内、`endAllSessions` は 10,000 件で 2 秒以内（NFR1.59）。各 3 回以上、各回の前に負荷平均を記録する。
  - 緑: 超えたら、圧縮の強さ、`pg_dump` の動く時刻を 2:00 に固定する案、`app` のメモリ（1,792 MB。本人に相談）の順で試す。目標は変えない。
  - 整え: 回ごとの値と平均を記録する。
  - 対象: `src/perfTest/java/`。
  - 完了条件: **3 回すべてで目標を満たしたときだけ `[x]` にする。**
  - 追跡: NFR1.53、NFR1.54、NFR1.56、NFR1.58、NFR1.59、NFR2.30、NFR2.31。
- [ ] Step 39: 戻す手順の所要時間（受注 36,500 件で 1 時間以内）
  - 赤: `BOUQUET_TEST_MEASURE=1` の手元の測定の節（GitHub の `container` では動かさない）。受注 36,500 件、在庫の増減 約 365,000 行、操作の記録 約 300,000 行、求めの記録 100 件、消し直しの対象 100 件を、入れ物の保存場所に流し込み、`./bouquet backup` と `./bouquet restore` を 3 回通す。段ごとの時間は `restore.step-completed` から読む。見積もりの低い側（約 6 分）と高い側（約 33 分）と並べた表を残す。`-j 2` と `-j 3` の比べ。一覧のない古い控えの時間。**人の時間（控えを選ぶ、状態を見る）を、命令 3 つ以内で見積もり、30 分の目標の残りに含める**。3 回すべてが 1 時間以内（NFR1.55。要件）、目標は 30 分以内（仮）。各回の前に負荷平均を記録する。
  - 緑: 超えたら、`-j` の数、圧縮の強さ、戻す前の写しの順に直す。60 分を超えれば、控えの形を見直し、事業責任者に知らせる。目標は変えない。
  - 整え: 回ごとの値、平均、段ごとの時間を記録する。`docs/operations.md` の所要時間を実測値に書き換える。
  - 対象: `docker/test/bouquet-test.sh`（手元の測定の節）、`src/perfTest/`、`docs/operations.md`。
  - 完了条件: **3 回すべてが 1 時間以内のときだけ `[x]` にする。**
  - 追跡: NFR1.55、NFR7.50、NFR9.18。
- [ ] Step 40: 通しの負荷と接続の予算、全体の影響の確かめ
  - 赤: U7 の通しの負荷（得意先 50 人、社内 10 人。5 分）に、次を重ねる。(a) 期限の消去（36,500 件。区切りの件数は手順 37 の値）と、同じ受注の範囲の届け日の変更、結束、出荷。(b) 控えの作成。(c) 得意先の求め（違う得意先 10 件を同時に）。(d) 1 日 1 回の処理の全体。操作の 95% が NFR 1.31 から NFR 1.46 の目標内（NFR1.52）。区切りの取引の待たせる長さが最大 3 秒で、操作の側の `lock-timeout` が 0 件。控えの作成が 10 分以内で、画面の表示と保存の 95% が 2 秒以内。**接続の使用中の最大が 18 本を超えない**。接続待ちの 95% が 0.5 秒以内。**あわせて記録する**: 使用中の最大の本数、求めの拒み（`lock-timeout`、原因 `connection`）の件数、接続待ちの 95%、**結束の事前の読み取りが重なった最大の使用中の本数**。3 回のうち 2 回以上で、使用中の最大が 20 本に 1 秒以上貼り付く、求めの拒みが標準の得意先の求め 100 件のうち 1 件以上、接続待ちの 95% が 0.5 秒超、のどれかが起きたら、退き道 (a)（区切りの間に譲る）、(b)（区切りの件数を下げる）、続けば (c)（枠 22 本）へ進む。`app` のメモリ 1,536 MB で足りるかを記録する。**各回の前後で門の使用中と接続を記録し、貼り付きを見つけたら先にそれを直す**。`ScaleData` を変えたので、`-Punit=u1` から `u8` を全部動かし、手順 33 の前に記録した値と比べる。各 3 回以上、負荷は各回の値と平均を記録する。各回の前に負荷平均を記録する。
  - 緑: 超えたら、`reliability-design.md` の 9.3 の退き道の順で直す。目標は変えない。U3 から U7 の測定が `ScaleData` の足しで変わったときは、その記録を新しい入力で取り直し、基準を満たさなければ本人に相談する。結果は「人の判断」の表の行 8（U7 のコードの変更）の確定の材料にする。
  - 整え: 回ごとの値と平均を記録する。
  - 対象: `src/perfTest/java/`、`compose.yaml`（メモリの案が出たときだけ。本人に相談してから）。
  - 完了条件: **3 回すべてで目標を満たしたときだけ `[x]` にする。** `lock-timeout` の件数、使用中の最大、接続待ちの 95% を `code-summary.md` に書く。
  - 追跡: NFR1.52、NFR2.33、NFR7.43、NFR7.47、NFR7.35、NFR7.36。

### 締め

- [x] Step 41: 全部を通す
  - 緑: `./gradlew verify --rerun-tasks` と `docker/test/bouquet-test.sh` を通す。通ったテストの数が基準線（手順 2）より増え、減っていないこと。全体の行の通過が 80% 以上、計算のパッケージごと（`stockplanning`、`purchasing`、`ordering`、`accounts`、`privacy`）に 95% 以上、U8 の計算のクラス 11 のクラス単位の規則が 95% 以上。整形、検査、型の検査に未解決がない。`gradle.lockfile` の変更の有無。最初の U8 の push で `container`（12 分）と `verify`（15 分）の時間を記録する（閾値は仮。push は本人の指示まで行わない。指示がなければ未測定と書く）。U7 までの通ったテストが減っていないこと。
  - 完了条件: どちらも通る。
  - 追跡: NFR13.10、NFR14.11、NFR14.13、NFR 13.7。
- [x] Step 42: 成果物
  - 緑: `tdd-evidence.md`（手順ごとの赤と緑、**赤を観察できなかったテストの一覧（0 件が目標。あれば理由）**、直した既存のテストと理由、測定の回ごとの値と平均と負荷平均）、`code-summary.md`（実物の確かめの結果、見積もりの当否、未測定のまま残るもの、決めた区切りの件数と `MAX_ORDERS`、`ledger/` の置き場所の判定、事業責任者への確認の状況、U8 以降への引き継ぎ（公開前の見直し））、`source-manifest.json`（`{"stage":"code-generation","unit":"u8-privacy-and-backup","version":1,"writes":[{"path":"…"}]}`。作った、変えた、消したアプリのソースの全部）、`traceability.json` を作る。
  - 対象: この計画と同じ場所。
  - 完了条件: 全部の手順の `[x]` を確かめ、測定の手順（1、36 から 40）が目標内であること。目標を満たしていない測定が残れば、`[ ]` のまま、未達の値を記録する。
  - 追跡: NFR13.10。

## Assumptions

要件にない設計者の仮置きと、測っていない見積もりを列挙する。

- Step 1: `ledger/` の置き場所は bind mount を既定とし、測定の結果で確定する。手元のテストが使う `pg_dump` と `pg_restore` の置き場所（手元の道具か、保存場所の入れ物の中の道具）は、測定で確かめる。
- Step 8: 1 日 1 回の処理の時刻 2:00（日本時間）、遅れの許容（通常約 2 時間、1 日抜けて約 26 時間）、警告 36 時間は暫定。最終の確認は事業責任者。定数 1 か所。
- Step 7、36: 1 人の得意先の受注の上限 `ErasureLimits.MAX_ORDERS` は、測るまで 1,000（1 か所の定数）。
- Step 13、37: 期限の消去の区切りの件数は、測るまで 500（250、500、1,000 の順に測る）。
- Step 15: 消す操作は、役割にかかわらず使える担当者のだれでも行える。本人確認の欄は足さない（電話の運用で補う）。得意先の確定の待ち 10 秒、同じ得意先の順番待ち 5 秒（門の待ちと合算）は仮。
- Step 25、26: 保存場所が読めない故障から別の控えで戻すと、控えの後の番号が再び使われ得る（読める場合は防ぐ）。確認の問い 2 の暫定。
- Step 27: `--force-rollback` は仮の名前。
- Step 24: `app` のメモリ 1,536 MB のまま。控えの作成の子プロセスの増え（数十 MB）は未測定。
- Step 22: `manual-` で始まる古い写しは、仕組みが触らない。要るなら持ち主が名前を替える。
- Step 4: V8 の索引の作成の時間（数秒から十数秒）は未測定。
- Step 40: 接続の最悪（通常の最大 29、全部重ねた最悪 33）と「残り 2 本」の占有、U7 の結束の事前の読み取りの重なりは未測定。U7 のコードは変えない。
- 測っていない見積もり（手順 36 から 40 で測る）: 控えの作成 1.5 から 3.5 分、控えの大きさ 50 MB から 150 MB、戻す手順 約 6 分から約 33 分、1 日 1 回の処理 通常の日 2 分から 4 分、たまった日 3 分から 6 分、`container` 12 分と `verify` 15 分の閾値。
- 公開前の見直し（控えの暗号化、控えの外への複写、役割の限定、HTTPS、回数の制限）は作らない。

## 物語との対応

| 物語 | 手順 |
|---|---|
| US9.2 AC9.2.1（期限が過ぎた個人情報が消える） | 6、11、13、26、28、31、32 |
| US9.2 AC9.2.2（得意先の求めで消える） | 12、15、16、26、30、32 |
| US9.2 AC9.2.3（出荷前の受注があるとき行わず示す） | 15、30、32 |
| US9.2 AC9.2.4（消した後に新しく登録できる、過去の受注が出ない） | 12、31、32 |
| US9.2 AC9.2.5（控えから戻した後に消し直す） | 25、26、34 |
| US9.2 AC9.2.6（ちょうど 1 年の日は読める。出荷できずと取り消しは届け日から数える） | 6、11、31 |
| 控え、戻す、休止、1 日 1 回（FR17.4、NFR9、NFR14） | 1 から 4、19 から 29、34、35、37 から 40 |

## BR と NFR の網羅

| 範囲 | 手順 |
|---|---|
| BR45.1 から BR45.3 | 6、11、13、26、28 |
| BR46.1 から BR46.6 | 7、12、15、16、17、30 |
| BR47.1 から BR47.4 | 7、14、16、22、28 |
| BR48.1 から BR48.3 | 4、12、19、20、26 |
| BR49.1 から BR49.6 | 9、21、22、25、26、27 |
| BR50.1、BR50.2 | 8、20、28 |
| BR51.1、BR51.2 | 30、31 |
| BR52.1 から BR52.4 | 5、15、18、29 |
| NFR1.47 から NFR1.59 | 1、19、36、37、38、39、40 |
| NFR2.28 から NFR2.33 | 4、11、14、17、22、33 |
| NFR3.44 から NFR3.54 | 4、7、9、12、15、18、19、23、24、30、31 |
| NFR4.15 から NFR4.17 | 5、14、21、24、29、35 |
| NFR5.13、NFR6.8、NFR8.10 | 12 と 26、24 と 34、11 と 31 |
| NFR7.41 から NFR7.51 | 7、8、11、13、14、15、16、17、19、25、26、28 |
| NFR9.14 から NFR9.22 | 14、21、22、25、26、34 |
| NFR10.35 から NFR10.43 | 5、12、19、21、23、25、28、29 |
| NFR11.17 から NFR11.19、NFR12.9、NFR15.9、NFR15.10 | 30、31、32、23、6、8、28 |
| NFR13.10、NFR14.11 から NFR14.15 | 6 から 10、41、4、24、27、34、35 |

## この計画でしないこと

- 公開前の見直し（控えの暗号化、控えの外への自動の複写、役割の限定、HTTPS、回数の制限）。戻す手順の画面からの実行。消す操作の一括。`HealthProbe` に控えと求めの記録の確かめを足すこと。自動の通知。PC の定期の予約（cron、launchd）。入れ物の道具の自動更新。
- U7 のコードの変更（結束の事前の読み取りを列の中に入れる案）。通しの負荷で 20 本に貼り付いたときだけ、本人に相談する。
- 今この PC で動いている仕組みとそのデータ、PC の `ledger/` と `backups/` を変えること。U8 を使い始めるときは、本人が `./bouquet upgrade` を動かす。
- コミットと push（本人の指示まで。`pure-aidlc` だけ）。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "tdd",
  "source": "team",
  "ordering": "振る舞いごとに、失敗するテストを先に書き、それを通すコードを書いて、最後に整える。",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: tdd\n- **Ordering**: 振る舞いごとに、失敗するテストを先に書き、それを通すコードを書いて、最後に整える。\n- **Methodology evidence**: 進め方の聞き取りで、本人が TDD を選んだ。\n- コードの行の 80% 以上をテストで通す。\n- push の前に、手元で全部のテストを通す。push の後に、GitHub でも同じ確認（CI）を動かす。失敗したら、次の作業より先に直す。\n- 直接 push するため、`org.md` の既定である「取り込む前に CI を通す」は、上の進め方に置き換える。"
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "tdd",
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
      "Data model / database behavior - Red: write the failing tests and record the failing command output.",
      "Data model / database behavior - Green: implement only enough behavior to pass.",
      "Data model / database behavior - Refactor: improve the implementation while tests stay green.",
      "Repository / data access - Red: write the failing tests and record the failing command output.",
      "Repository / data access - Green: implement only enough behavior to pass.",
      "Repository / data access - Refactor: improve the implementation while tests stay green.",
      "Business logic - Red: write the failing tests and record the failing command output.",
      "Business logic - Green: implement only enough behavior to pass.",
      "Business logic - Refactor: improve the implementation while tests stay green.",
      "API / endpoint - Red: write the failing tests and record the failing command output.",
      "API / endpoint - Green: implement only enough behavior to pass.",
      "API / endpoint - Refactor: improve the implementation while tests stay green.",
      "Frontend behavior - Red: write the failing tests and record the failing command output.",
      "Frontend behavior - Green: implement only enough behavior to pass.",
      "Frontend behavior - Refactor: improve the implementation while tests stay green.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:f7adf48ce95a9dd8780bf8f73f058509a4d3ccc61c6f294adfad5bc35b29d295",
  "contract_sha256": "sha256:ca3a36b042f1f7e400b0ce467cb0af203a0cd34e28deb804d42849147247c0b0"
}
```
