# U8 TDD の記録

## 測定の記録の型（手順 1 で作る。以降の測定は同じ列で書く）

| 測定 | 回 | 日時 | 負荷平均（1 分 / 5 分 / 15 分） | コア数 | 動いている入れ物 | 空きメモリ | 値 | 備考 |
|---|---|---|---|---|---|---|---|---|

基準: 1 分の負荷平均がコア数の半分以下。超えたら、待つか測り直す。超えたまま測ったときは、備考に理由を書く。

## 手順 1: 最初の測定（`ledger/` の置き場所ほか）

測った場所: この PC の `logs/u8-measure/`（git 無視）。この PC で動いている仕組みと、`ledger/`、`backups/` には触れていない。入れ物は、`cap_drop: ALL`、`read_only`、`no-new-privileges`、`user 501:20`、tmpfs `/tmp` で、`x-app` と同じ守りにした（基の入れ物は `eclipse-temurin:25-jdk-noble`。`force(true)` の動きは JRE と同じ）。

### 測る前の状態

| 項目 | 値 |
|---|---|
| 負荷平均（測る前、1 分 / 5 分 / 15 分） | 5.56 / 5.06 / 4.89 から 6.8 / 6.1 / 5.4（測っている間に上がった） |
| コア数 | 8（基準は 4 以下） |
| 動いている入れ物 | 4（`sonarqube`、`sonarqube-db`、`cargo-tracker-control-plane`、`cargo-control-plane`。どれも U8 の物ではなく、止めていない） |
| 空きメモリ | 物理 32 GB。vm_stat の free 約 0.08 GB、inactive 約 12 GB（回収できる分を含む） |

**基準を超えたまま測った（GAP ではなく、備考）**: Docker の仮想機械が約 476% の CPU を使っており、他の入れ物のためで、自分で止められない。1 分の負荷平均は 5.7 から 6.8 で、基準の 4 を超えた。待っても下がらなかった（1 分待って 5.66）。この手順の値は書き込みの時間の上限側の見込みで、負荷が高い側に出ている。判定は耐久性（2、3）が先で、速さ（1）は基準の 0.05 秒に対して約 1/5 から 1/15 なので、負荷が基準内でも結論は変わらない。手順 36 以降の測定は、基準内で測る。

### 結果

| 項目 | 結果 | 判定 |
|---|---|---|
| (1) 1 行の書き込み（`force(true)` つき。各 100 回、3 回） | 新しいファイル（一時のファイル、`force`、名前の替え）: 95% が 9.67 / 8.02 / 8.03 ms、平均 5.53 / 5.16 / 4.74 ms、最大 17.7 ms。追記（`force`）: 95% が 3.67 / 3.38 / 3.09 ms、平均 2.12 / 2.04 / 1.84 ms、最大 5.2 ms | 95% が 0.05 秒（50 ms）を超えない。最悪の回でも新しいファイルで 9.7 ms |
| (2) 書いた直後に仕組みの入れ物だけを止める | `docker kill -s KILL`、`docker compose kill`、`docker compose stop -t 2` の 3 通りで、書いた行 `{"s":"checking"}` がホストの側に残った（各 1 回） | 成り立つ。補足: 入れ物の中の `kill -9` は、Java が PID 1 のため入れ物の中からは送れない。`docker kill -s KILL` が同じ SIGKILL をプロセスに送る |
| (3) `docker compose down` と `up`、`down -v` | `down -v` の後も、`up`、`down` を繰り返した後も、`ledger/` のファイルが残った（`k-*.jsonl` の 4 つ） | 成り立つ |
| (4) 入れ物の中の権限の報告 | 入れ物の中: ディレクトリ `rwx------`、ファイル `rw-------`、所有者 501。ホストの `stat`: `drwx------`、`-rw-------`、k2works | 合う（ファイルシステムの型は `fakeowner`） |
| (5) `backups/` への `pg_dump` と空き | 規模の小さい表（200 万行）の `pg_dump -Fc --compress=zstd:1 --file`（入れ物の起動を含む）3.75 / 3.39 / 3.29 秒、42,376,746 バイト、0600。`getUsableSpace` 61,375,483,904 バイト、ホストの `df` 59,936,888 KB（約 61.37 GB）で一致 | 成り立つ。空きはホストの側を返す |
| (6) `cap_drop: ALL` の入れ物 | `nice -n 10`、`nice -n 10 sh -c …` が動いた。0600 で作った空のファイルへの `pg_dump --file`（`postgres:18.7` の入れ物、`nice -n 10`）が成功 | 成り立つ |
| (7) `compose run`（`profiles: [ops]`） | `docker compose run --rm ops`（`--profile` なし）が動いた | 成り立つ |
| (8) 手元のテストが使う道具 | 手元に `pg_dump` と `pg_restore` 18.4 がある（`/usr/local/bin`）が、**ZSTD の圧縮に対応していない**（`this build does not support compression with ZSTD`）。保存場所の入れ物の中の道具は 18.7 で `zstd:1` が動く | **テストの側の `BackupProcess` の実行先は、保存場所の入れ物の中の道具（`docker exec`）に替える設定を置く**。手元の道具は使わない |
| `postgresql-client-18` の配布元 | 土台の入れ物（Ubuntu 24.04.5、amd64）の `apt-cache policy` に `postgresql-client-18` がない（`postgresql-client-16` が候補） | PGDG から取る必要がある |
| PGDG の鍵の指紋（公式の案内 postgresql.org/download/linux/ubuntu/ から写した） | `B97B0AFCAA1A47F044F244A07FCC7D46ACCC4CF8`（`PostgreSQL Debian Repository`、rsa4096、2011-10-13） | `Dockerfile` で照合する（手順 24） |

### 置き場所の判定

(2)、(3) が成り立ち、(1) の 95% が 0.05 秒に収まるので、**`ledger/` は bind mount（`./ledger:/app/ledger`）で確定**。NFR1.48 の基準（1 回の書き込みの 95% が 0.05 秒）は見直さない。名前付きの保存領域への切り替えは要らない。

### 制約として残るもの

- 保存場所の入れ物ではなくこの PC 自体が突然止まったときに、`force(true)` が物理のディスクまで届くかは、この測定では確かめられない（入れ物だけを止めた場合の確かめ）。
- 手元のテストの `pg_dump` 実行先の替え（上の (8)）は、手順 21 で `BackupProcess` の実行先の設定として作る。

## 手順ごとの赤→緑のメモ（途中。最後に整える）

| 手順 | 赤で見たもの | 緑 | 補足 |
|---|---|---|---|
| 2 | 基準線 `logs/u8-baseline-bouquet-test.txt` は成功 404、失敗 0 | 切り替え後 `logs/u8-after-switch-bouquet-test.txt` も成功 404、失敗 0 | 負荷は開始時 6.99（基準線）と 5.49（切り替え後）。他の入れ物 4 つは止めていない |
| 3〜5 | 道がなく、移行 V8 がなくコンパイルの赤（`logs/u8-step3-red.txt`） | `logs/u8-step3-5-green.txt`（u8 の統合 23 件） | 既存の移行テストの期待値（件数 +1、表 24）と生の Flyway 設定を直した（V8 が増えたため） |
| 6〜9 | 計算クラスがなくコンパイルの赤 101 件（`logs/u8-step6-10-red.txt`） | u8 の単体 71 件 | |
| 10 | 誤字のクラス名で「対象にクラスがありません」、`BackupRetentionTest` を無効にして 0.28 で失敗 | 元に戻して緑 | |
| 11〜12 | 追加の入口がなくコンパイルの赤 | u8 の統合 37 件（`logs/u8-step12-green.txt`） | |
| 13 | `Retention` がなく `NoSuchBeanDefinitionException` | `RetentionTest` 5 件 | `@ComponentScan` に `bouquet.privacy` を足すまで 1 件目が赤。10 番目の区切りで止める確かめ（36,500 件）を含む |
| 14 | `LedgerFilesTest` の初回は `READ + APPEND not allowed` で 4 件の赤 | 88 件（u8 の単体）緑 | 実装の誤り 1 件（APPEND をやめて位置を指定）とテストの誤り 1 件（追記で既存の内容を二重に書いた）を直した |
| 15 | `ErasureService` などがなくコンパイルの赤（`logs/u8-step15-red.txt`） | `ErasureServiceTest` 12 件（`logs/u8-step15-green.txt`） | 初回の緑の試みで 12 件が赤（担当者の番号の形、記録の置き場所をテストごとに空にしていない、受注の挿入の制約）。いずれもテストの道具の誤りで、製品は変えていない |
| 16 | コンパイルの赤。緑は初回 27 件。製品を壊す確かめ（`ErasureStore.transact` を取引なしにする）で 27 件中 24 件が赤（`logs/u8-step16-break.txt`） | 元に戻して `bouquet.privacy.*` 44 件緑 | 起動時の非同期の続き（画面を開く前）は未実装。日次の追い付きの手順で足す |
| 17 | 新しい製品コードなし（同時実行の確かめ） | 5 件を 3 回繰り返して全緑（`logs/u8-step17-run1..3.txt`） | 命令 JVM の接続 3 本以下と休止ページへ BusyException が出ない確かめは未実施 |
| 18 | `PrivacyProtection` がなくコンパイルの赤。ArchUnit は WaitBudget を公開にし、画面から `runRetention` を呼ぶ一時ファイルで 2 規則が赤（`logs/u8-step18-arch-red.txt`） | 元に戻して `bouquet.privacy.*` 53 件、ArchitectureTest 28 件緑 | 公開型の一覧は後の手順で更新が要る |
| 19 | `ServiceFlagInitializer` などがなくコンパイルの赤（`logs/u8-step19-red.txt`）。次に Bean の生成子が複数で 3 件が赤（`@Autowired` で解消）、印を読む前に表を読まない確かめは TestApp の設定漏れで 1 件赤 | `ServiceFlagInitializerTest` 7、`ServiceStateFilterTest` 4、`PrivacyHealthTest` 1 緑（`logs/u8-step19-run2.txt`）。製品を壊す確かめ（フィルターを無効化）で 2 件赤、戻して緑 | `TestApp` は既定で ledger を `build/test-ledger` に向ける（この PC の `ledger/` に触れない） |
| 21 | `BackupService` などがなくコンパイルの赤（`logs/u8-step21-red.txt`）。初回の緑の試みで 13 件中 12 件緑、1 件はテスト側の誤り（`pg_restore --list` の環境が空）。製品を壊す確かめ（`--snapshot` を外す）で時点の印の試験が赤（`logs/u8-step21-break.txt`） | 13 件緑＋`ProcessToolRunnerTest` 3 件（`logs/u8-step21-green2.txt`） | この PC の `pg_dump` は zstd がなく、試験は `ContainerToolRunner`（入れ物の中の道具）で動かす。標準出力は控えのファイルにつなぐ（今の `bouquet` の `back_up` と同じ形） |
| 22 | `BackupCatalog`、`BackupCleanup`、`AdvisoryLock` がなくコンパイルの赤。初回に 1 件赤（一覧のない古い控えの作った時刻を更新日時にしていた→名前の日時に直した） | `BackupCatalogTest` 9 件、`AdvisoryLockTest` 4 件緑（`logs/u8-step22-run2.txt`） | 別のプロセスは、別の接続（別のセッション）で確かめた。実際の別 JVM は入れ物の確かめ（手順 34）で。一覧の読み取りの 1 つ 10 ミリ秒の確かめは手順 38 |
| 23（一部） | `BackupCommandTest` 4 件中 3 件が赤（`logs/u8-step23-red.txt`。つなぎ 3 本の確かめは先に製品を足していたため初回から緑） | `ConnectionPools.command`、`bouquet.database.pool`、`backup [--force]` 緑 | `StatusMain`、`restore-import`、`daily` の命令、`pg_stat_activity` で 3 本以下の確かめは未実施 |
| 26（一部） | 試験は製品の後に書いた（TDD の順を守れていない）。初回 5 件中 3 件が赤（試験データの注文番号の形、求めの記録の書き順、結束の記録がない受注）。製品を壊す確かめ（確かめ (e) を外す）で 1 件赤（`logs/u8-step26-break.txt`） | `RestoreRedoTest` 5 件緑 | (f) 写真の不足の確かめ、U7 の 5 つの確かめは未実施。確かめ (b) から (e) は 1 つずつ失敗させて休止が終わらないことを確かめた |
| 28（一部） | 試験は製品の後に書いた。製品を壊す確かめ（段の失敗を投げ直す）で 1 件赤（`logs/u8-step28-break.txt`） | `DailyRunnerTest` 6 件緑 | 起動のときの非同期の続き、手で動かすときの `staleAfter`、`stepResults` の保存、時刻帯 UTC と日本時間の比べは未実施 |
| 23（残り） | `restore-import`、`daily`、`rollback-check` の命令と `StatusMain`、`StatusMainTest`、`StatusMainDatabaseTest`、`BackupCommandTest` の追加分は、製品の後に書いた（赤を見ていない）。製品を壊す確かめは手順 42 で実施済み（`daily` の命令を未対応にして `BackupCommandTest` が赤、`StatusRules` の控えの古さを 200 日にして `StatusRulesTest` が赤。戻して緑。`logs/u8-step42-break-23.txt`）。`restore-import` と `rollback-check` の命令、`StatusMainDatabaseTest` 単独の壊す確かめは未実施 | `bouquet.cli.*` 緑。`StatusMainTest` 3 件、`StatusMainDatabaseTest` 1 件緑 | `status` の保存場所が使えるときの 3 秒以内と使えないときの 5 秒以内は試験で確かめた。命令の JVM の `pg_stat_activity` の 3 本以下の確かめは、入れ物の確かめ（手順 34）で |
| 25 | `RestoreImportTest` を製品の後に書いた（TDD の順を守れていない）。製品を壊す確かめ 2 つ: (1) 写しを毎回取り直す→「続けても写しを取り直さない」が赤（`logs/u8-step25-break.txt`）、(2) 表の変更を行わない→「V7 の控えを戻すと V8 が再び動く」が赤（`logs/u8-step25-break2.txt`）。ともに戻して緑 | `RestoreImportTest` 7 件緑（`logs/u8-step25-run2.txt`） | `pg_restore -j 2` は、試験では入れ物の道具に標準入力でつなぐため並べずに動く（`-j` は入れ物の確かめ手順 34・39 で） |
| 26（残り） | (f) 写真の不足の警告を足した。試験を製品の後に書いた。試験は製品の後に書いた。製品を壊す確かめは手順 42 で実施済み（警告の条件を `missing > 1_000_000` にして確かめ (f) が赤、戻して `RestoreRedoTest` 緑。`logs/u8-step42-break-26f.txt`） | `RestoreRedoTest` 8 件緑 | U7 の 5 つの確かめは `bouquet-test.sh` の入荷分の不変条件（手順 34）で確かめる |
| 28（残り） | 手で動かすときの `staleAfter`（2 分）を足した。製品を壊す確かめ（staleAfter を無効にする）で `manualResumeSkipsRecentRequests` が赤（`logs/u8-step28-stale-break.txt`）、戻して緑 | `ErasureResumeTest` 28 件、`DailyRunnerTest` 6 件緑 | 起動のときの消し直しの続きは、同じ入口を同期で呼ぶ（`ServiceFlagInitializer`）。UTC と日本時間の両方で結果が同じことは、`DailySchedule` の純粋な試験（手順 2）で確かめた分だけ。入れ物の時刻帯の確かめは手順 34 |
| 24、27（シェル） | 入れ物の確かめは `bouquet-test.sh`（手順 34）に書く予定。まだ書いていない。`bash -n`、`docker compose config`（`ops`、`restore`、`redo` は `up` で起動しないこと）、`pg_dump 18.7` と `pg_restore 18.7` が入ること（`curl`、`gpg` が残らないこと）を、PGDG の鍵の指紋の照合（`B97B0AFCAA1A47F044F244A07FCC7D46ACCC4CF8`、要レビュー確認）とともに、使い捨ての入れ物で確かめた（`logs/u8-step24-pgdg.txt`） | — | 実際の `upgrade`、`backup`、`restore`、`rollback` の流れは未実施 |
| 20（追記） | 一覧の試験の赤: 製品に `@Scheduled` の仕事を足す一時の変更で赤を確認（`logs/u8-step20-archbreak.txt`）。元に戻して緑 | — | — |
| 20 | 写真の片付けの飛ばしは、`PhotoMaintenance` の旗がなく初回に赤（`SuspendedJobsTest`）。ArchUnit の仕事の一覧は、実際の走査結果に合わせて書いたため初回から緑（一覧と実際の差で失敗する `containsExactlyInAnyOrder` で、仕事が増えれば赤） | 統合全体 786 件緑（`logs/u8-step20-full.txt`）、ArchitectureTest 29 件緑 | ArchUnit の一覧の赤は製品を壊して示していない（要記載、後で確かめる）。手順 20（追記）の `@Scheduled` を足す変更で赤を確認済み |
| 29〜32 | 実行の計画の確かめと規模のデータ（`PrivacyScaleData`、`PrivacyPlanPerformance`）、結束の事前の読み取り、期限の消去の選び出し（`OrderStore.anonymizeExpired`）を V8 の部分索引に合わせた。試験は製品の後に書いた（TDD の順を守れていない） | `PrivacyPlanPerformance` 5 件緑、統合の `ordering.*` と `privacy.*` 244 件緑（`logs/u8-step33-green.txt`） | 手順 33 の「壊して赤」は手順 42 で実施（下の「製品を壊す確かめ（手順 42）」） |
| 33 | `PrivacyPlanPerformance` の初回は、計画の取り方（`SET` と `EXPLAIN` が別の接続）、行数の数え方（索引の走査を二重に数えた）、消し残しの確かめ（全受注を比べた）で赤。いずれもテスト側の誤り。製品は `OrderStore.anonymizeExpired` を `picked`（UNION ALL）と `target`（`FOR UPDATE`）に直した | 5 件緑（`logs/u8-step33-run8.txt`） | |
| 34 | 入れ物の確かめ（`bouquet-test.sh` の U8 の節）の初回で赤: (1) `db-unreachable`（V1 だけの DB で `BackupService.facts()` が存在しない表を数えた。製品の誤り。`BackupOfOldSchemaTest` を先に赤にして直した）、(2) 表まで戻した後の `rollback-check` の拒み（`--force-rollback` を使う手順に直した）、(3) 新規の入れ物の `status` の警告（期待を直した）、(4) UTC と日本時間の日付（3 から 4 の入荷日を `Asia/Tokyo` の日付にした。テスト側の誤り） | 全体 569 件成功、失敗 0（`logs/u8-step34-full3.txt`）。U8 の節だけ 167 件成功（`logs/u8-step34-run4.txt`） | 途中で自分が動かした `full1` を、`db-unreachable` が分かった時点で止めた |
| 35 | 文書のみ（`docs/operations.md`） | — | 測定値の欄は手順 36 から 40 の実測で埋めた |

## 製品を壊す確かめ（手順 42。赤を見る）

| 対象 | 壊し方 | 結果 | 戻した後 |
|---|---|---|---|
| 手順 33 の 5 つ目（`PrivacyPlanPerformance.anonymizeEntriesUsesPersonalIndexes`） | V8 の `operation_entry_personal_order_idx` を別の名前、別の列にした（最初に列だけを替えた試みは名前が同じで緑のままだった。名前を替えて赤） | 5 件中 1 件が赤（`logs/u8-step42-break-plan.txt`） | 元に戻した |
| 手順 26(f)（写真の不足の警告） | `RestoreRedo` の警告の条件を `missing > 1_000_000` にした | `RestoreRedoTest` 6 件中 1 件が赤（確かめ (f)。`logs/u8-step42-break-26f.txt`） | `missing > 0` に戻し、28 件緑（`logs/u8-step42-restore-check.txt`） |
| 手順 23（残り）（`daily` の命令） | `CommandLine` の `daily` を `null`（未対応）にした | `BackupCommandTest` の `daily` の確かめが赤（統合 22 件中 1 件。`logs/u8-step42-break-23.txt`） | 元に戻して緑 |
| 手順 23（残り）（`status` の控えの古さ） | `StatusRules.BACKUP_STALE_AFTER` を 2 日から 200 日にした | `StatusRulesTest` の「48 時間から警告」が赤（単体 369 件中 1 件。同上） | 元に戻して `test` 369 件、統合 28 件緑 |

**赤を観察できなかったテストの一覧（目標 0 件）**: 手順 42 の時点で 0 件。ただし、次の試験は製品の後に書いたため、赤を先に見ていない（TDD の順を守れていない）。製品を壊す確かめで赤を示した。手順 21（一部）、23（残り）、25、26、28、29〜32。順番の違反として、`code-summary.md` に書いた。

## 手順 36 から 40 の測定（回ごとの値）

各回の前に負荷平均、動いている入れ物の数を記録した。**この PC の負荷平均は、全期間で 4 から 12（コア数 8 の半分の 4 を超える）で、手順 40 の回 3 は 12.9 から 21.5**。Docker の仮想機械が他の入れ物のために高い CPU を使い、自分で止められない（ユーザーの入れ物は止めていない）。待ってから測る手順は、背景で回した連続の回では実行しておらず、「負荷が基準超過」のまま測った。目標は緩めていない。

### 手順 36（S9、求め、受注の多い得意先）`logs/u8-step36-r1..3-report.md`

| 回 | 負荷 | S9 の小窓（95% / 最大 ms） | 標準の求め（95% / 最大） | 求めの記録 1 回の書き込み（95%） | 受注 1,000 件の求め |
|---|---|---|---|---|---|
| 1 | 6.2（負荷が基準超過） | 18 / 36 | 135 / 144 | 70 ms | 226 ms |
| 2 | 6.8（負荷が基準超過） | 17 / 34 | 142 / 152 | 70 ms | 183 ms |
| 3 | 6.2（負荷が基準超過） | 14 / 44 | 141 / 255 | 70 ms | 233 ms |

平均: S9 の小窓の 95% 約 16 ms（目標 2 秒）、標準の求めの 95% 約 139 ms（目標 2 秒）、受注 1,000 件の求め 214 ms（目標 3 秒、最大 5 秒）。**GAP: 求めの記録 1 回の書き込みの 95% が 70 ms で、目標 50 ms を超えた（3 回とも）**。ただしこの測定は試験の道具（`LedgerScale.write`。1 回ごとにファイルを作る）で、製品の書き込みではない。手順 1 の実測（製品と同じ書き方、`force(true)` つき）は 95% が 9.7 ms 以下だった。**手順 36 は `[ ]` のまま**。

`ErasureLimits.MAX_ORDERS`: 1,000 のままにした（上げなかった）。理由: 受注 1,000 件の求め全体が 0.2 秒で、4 秒の枠に十分な余裕がある（単純に比例すれば約 17 倍）。ただし 1,000 件より多いデータで測っていない（画面の側の上限が 1,000 の前提のため）。上げるには、画面の文言、試験、事業責任者への確認が要る。未測定の事実として `code-summary.md` に書いた。

### 手順 37（期限の消去）`logs/u8-step37-r1..3-report.md`

| 回 | 負荷 | 区切り 250 件（95% / 最大 ms） | 500 件 | 1,000 件 | 残りの全部（36,500 件）の時間 | 5 年分 対象なし（95%） | 対象 100 件（95%） |
|---|---|---|---|---|---|---|---|
| 1 | 5.8 | 44 / 52 | 76 / 76 | 78 / 78 | 2,667 ms | 37 ms | 15 ms |
| 2 | 4.7 | 51 / 55 | 38 / 38 | 74 / 74 | 2,130 ms | （同表、基準内） | 15 ms |
| 3 | 4.9 | 45 / 46 | 44 / 44 | 77 / 77 | 2,152 ms | （同表、基準内） | 14 ms |

3 回とも、区切りの 3 つの大きさがすべて目標（95% が 1.5 秒、最大 3 秒）を大きく下回った。区切りは **500 のままにした**（基準を満たす最大は 1,000 だが、500 でも全体が 2 秒台で、`RetentionTest` が 500 を決め打ちし、待たせる長さが短いほうが安全なため）。**手順 37 は `[ ]` のまま**: 1 日 1 回の処理の「全体」（NFR1.57、通常の日 20 分以内、たまった日 60 分以内）を、1 つの処理として測っていない（期限の消去 2.1 から 2.7 秒と控えの作成 1.3 から 2.2 秒の部分は測った）。

### 手順 38（控え、状態の確かめ）`logs/u8-step38-r1..3-report.md`

| 回 | 負荷 | 控えの作成（5 回。ms） | 大きさ | 一覧の読み取り（20 回の 95%） | `status`（95%） | `isSuspended`（1,000 回） | `endAllSessions`（10,501 件） |
|---|---|---|---|---|---|---|---|
| 1 | 7.1（負荷が基準超過） | 1,270 から 1,683 | 3,162,470 B | 13 ms | 125 ms | 0 ms | 18 ms |
| 2 | 6.0（負荷が基準超過） | 1,307 から 1,496 | 3,162,474 B | 11 ms | 152 ms | 0 ms | 11 ms |
| 3 | 6.2（負荷が基準超過） | 1,317 から 1,645 | 3,162,470 B | 13 ms | 113 ms | 0 ms | 22 ms |

達成: 控えの作成 5 分以内（実測 1.3 から 1.7 秒）、大きさ 150 MB 以内（約 3 MB）、一覧の読み取り、`status` 3 秒以内（0.1 から 0.15 秒）、休止の判定 1 ミリ秒以内、`endAllSessions` 2 秒以内。**GAP（未測定）**: 5 年分の控え、古い控え 40 個の消去の 95%（`BackupCleanup` を測っていない）、休止中の画面の 95% 0.5 秒、通常の画面が 5% を超えて遅くならないこと、C4 / S6 / S7 / S11 を 100 回ずつ、止めたときの `status` の 5 秒。**手順 38 は `[ ]` のまま**。

### 手順 39（戻す時間）`logs/u8-step39-r1-report.md`（`PrivacyRestorePerformance`、`pg_restore` の段のみ）

| `-j` | 1 回目 | 2 回目 | 3 回目 |
|---|---|---|---|
| 2 | 6,793 ms | 6,477 ms | 6,251 ms |
| 3 | 6,638 ms | 6,329 ms | 5,937 ms |

負荷 4.5 から 6.5（負荷が基準超過）。控えは受注 42,603 件、3.16 MB。すべて 1 時間以内（実測 6 から 7 秒。見積もりの低い側の約 6 分より短い）。`-j 2` と `-j 3` に大きな差はない。**GAP（未測定）**: 休止から消し直しと確かめまでの全体、一覧のない古い控え、人の時間（命令 3 つ以内の見積もり）、`BOUQUET_TEST_MEASURE=1` の節。**手順 39 は `[ ]` のまま**。

### 手順 40（通しの負荷に U8 の仕事を重ねる）`logs/u8-step40-r1..3-report.md`（`BundlingLoadPerformance.wholeLoadWithPrivacy`）

重ねたもの: 期限の消去 36,500 件（2 回）、控えの作成、求め 10 件の同時。

| 回 | 負荷（始め） | 接続の使用中の最大 | `lock-timeout` | 席の待ち 95% | 控えの作成 | 期限の消去（1 回目） | 求め 10 件の同時（95%） | 結果 |
|---|---|---|---|---|---|---|---|---|
| 1 | 6.0 | 14 本 | 0 件 | 68 ms | 1.5 秒 | 3.4 秒 | 1.1 秒 | 緑 |
| 2 | 5.2 | 17 本 | 0 件 | 73 ms | 2.2 秒 | 5.3 秒 | 1.2 秒 | 緑（同じ回の U7 の NFR7.40 の試験が `lock-timeout` 26 件で赤） |
| 3 | 12.9（動いている入れ物 6、負荷平均が 21.5 まで上がった。負荷が基準超過） | **19 本（18 本を超えた）** | 0 件 | 114 ms | 2.1 秒 | 4.1 秒 | 1.2 秒 | **赤（接続の使用中の最大 19 > 18）。U7 の NFR7.40 の試験も `lock-timeout` 8 件で赤** |

**GAP**: 回 3 で 18 本を超えた（負荷平均が 12.9 から 21 の中）。U7 の NFR7.40 の試験は、U7 の記録でも GAP のもの（回 1 は緑、回 2 と 3 は赤）で、U8 の作業で悪化したかは切り分けていない。`app` のメモリ 1,536 MB で足りるかの記録、(d) 1 日 1 回の処理の全体の重ね、`-Punit=u1` から `u8` の前後の比べ（手順 33 の前の値との比較）、V8 の移行を規模のデータで走らせた時間は、**未実施**。**手順 40 は `[ ]` のまま**。

## レビュー後の修正

- `RetentionTest.doesNotDeadlockWithOtherWriters` の不安定さ: 開発中に全体の実行で赤（少なくとも 1 回。正確な回数と状態コードは記録なし。再実行で緑）。推測原因は、試験の書き込み側と期限の消去の区切りが同じ行を逆の順で押さえることによる `40P01`、`55P03`。対応は、失敗時に SQLSTATE を出力し、書き込み側の `40P01` を数えないこと。1 つずつ 10 回の繰り返しは全部緑（`logs/u8-fix-retention-1..10.txt`）。再現していない。
- `OrderStore.anonymizeOfCustomer` の押さえる順を注文番号の昇順に揃えた。試験 `byCustomerLocksRowsInAscendingOrder` は、昇順で緑（`logs/u8-fix-anon-green.txt`、8 件）、`ORDER BY order_number DESC` に壊すと赤（`logs/u8-fix-anon-break.txt`）、戻して緑。試験は製品の後に書いたが、壊して赤を確認した。
- `anonymizeExpired` が受付済み、結束済みも届け日が期限以前なら対象にする点は、`functional-design/rules.md`（FR17.1）と合う。

## 区切りの verify での e2e の失敗（DialogScreenTest、WEBKIT）

- 失敗: 区切りの `./gradlew verify`（`logs/u8-checkpoint-verify.txt`）で、`DialogScreenTest`「写真、停止、解除、削除、店の連絡先を、キーボードだけで終えられる（NFR11.4）」の WEBKIT が `Tab で進めません: edit-BA001`（`/basic-info/items#tab-items`）。e2e は 208/209、統合は 841/841。
- 調べたこと: 失敗の場所は、単品の一覧（U1）で `edit-BA001` まで Tab を 80 回押す部分。U8 は単品の一覧の画面（テンプレート、リンク、フォーカス順）を変えていない（変えた画面は `shipping.html`、`customers.html`、`order.html`、`order-detail.html`、`failure.html` と新しい 2 画面のみ）。同じ内容の自分の `verify --rerun-tasks`（e2e 209 件）は全部成功していた。
- 繰り返し: `./gradlew e2eTest --rerun --tests 'bouquet.staffweb.DialogScreenTest.managesBasicInfoWithKeyboardOnly*'` を 1 つずつ 8 回（各回 WEBKIT と別のブラウザの 2 件）。**16 件すべて成功**（`logs/u8-fix-e2e-1..8.txt`）。負荷平均は 10〜19（コア数 8 の半分の 4 を大きく超える）の中。
- 判断: U8 の変更が原因とは言えず、単独では再現しない。WebKit の負荷による、ページの読み込みと Tab の移動のタイミングの不安定さと見る（推測。区切りの verify は 20 分、負荷が高い中で動いた）。試験も目標も緩めていない。コードは変えていない。

## 手順 41（全部を通す）

- `./gradlew verify --rerun-tasks`: **成功**（18 分 52 秒）。単体 369 件、統合 840 件、画面（e2e）209 件、すべて失敗 0（`logs/u8-step41-verify.txt`）。`calculationCoverage` と `totalCoverage` の検査が通った（閾値は 95% と 80%）。`gradle.lockfile` に変更なし。整形、検査、型の検査に未解決なし。
- `docker/test/bouquet-test.sh`: **成功 569、失敗 0、終了 0**（`logs/u8-step41-docker.txt`。負荷平均 17 前後の中）。
- CI の `container`（12 分）と `verify`（15 分）の時間: **未測定**（push は本人の指示まで行わない）。
