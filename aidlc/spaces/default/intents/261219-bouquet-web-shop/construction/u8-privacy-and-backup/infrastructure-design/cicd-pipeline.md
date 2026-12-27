# U8 の自動の確認と、版の上げ方

もと: `team.md`、`nfr-design/reliability-design.md`（`reliability-design`）、`performance-design.md`、`scalability-design.md`、`security-design.md`、`observability-design.md`、`logical-components.md`、`infrastructure-specification.md`、`monitoring-design.md`、U7 の `cicd-pipeline.md`。流れ、段、GitHub Actions の作り（`verify`、`container`、`security` の 3 つの job）は U1 から U7 のままとし、段ごとに足す確かめだけを書く。**GitHub の側は、この文書では記述だけで、push はしない**（本人が動かす。`pure-aidlc` への直接の push は、本人の指示があるときだけ）。

表記について: U1 から U7 の NFR と BR を引くときは、「NFR 7.36」のように空白を入れる（U8 自身の ID（BR45.1 から BR52.4、NFR1.47 から NFR15.10）と区別し、センサーが上流の引用を孤立 ID と判定しないため。U7 と同じ形式）。

## U7 から引き継ぐ決まり

- 行の割合の規則は、対象ごとに別の `rule` にし、`element` と `includes` を付ける。`classDirectories` の `include` にも対象を足す。足さないと、規則が何も検査せずに通る（U4 の指摘）。
- 同時の門は、8 席、待ち 5 秒（U1）。確定専用の門 6 席（U5）。結束の列 1 席、`StaffReadGate` 2 席（U7）。**U8 の求めの門は 2 席、待ちは 1 つの 5 秒の予算（`WaitBudget`）**。待ちの確かめは、この値で行う。
- 版を 3 つ（`unit7base`、`unit8`、`unit8again`）作る。`./bouquet` の保管（`KEPT_VERSIONS=3`）に収まる。
- 時間の上限は、測っていない見積もりで「近づく」と言わない。最初の U8 の push で測り、閾値 12 分（`container`）と 15 分（`verify`）を使う。
- 未達の扱い（U5 から U7 と同じ）: 測定の結果は記録し、見積もりと違えば、退き道を `nfr-design/` の設計の順で適用する。**目標は弱めない**。直せなければ GAP に戻して本人に相談する。
- 測定で決める値（区切りの件数、圧縮の強さ、取り込みの並列の数、`ErasureLimits.MAX_ORDERS`、`ledger/` の置き場所）は、**測る前に決めない**（`infrastructure-specification.md` の「置き場所」と `performance-design` の 3、4、6）。
- U8 の入れ物の確かめの節は、**本物のプロセスの強制終了**、**本物のファイル**、**本物の保存場所**を使う。代わりの物（差し替えの部品）で確かめない（止まった所からのやり直しは、代わりの物では確かめられない。`tech-stack-decisions.md`）。

## 段ごとに足す確かめ

| 段 | 足す確かめ | 失敗にする条件 | 手元 | GitHub |
|---|---|---|---|---|
| 単位テスト | 保存と時計を知らない計算（`privacy/calculation`）。`ErasureProgress`（移れる先。`checking` から `declined` か `executing`、`executing` から `completed` だけ）、`ErasureRules`（形、受注の件数の上限 1,000）、`LedgerLines`（正常、最後の行の壊れ、途中の壊れ、移りの誤り、知らない版、得意先の番号の食い違い）、`LedgerRetention`（31 日と、その求めより前の控えが残る間は消さない。`backups/` を読めないとき消さない）、`ServiceStateRules`（印と表の組み合わせ 6 通り。**印を先に見る**）、`DailySchedule`（休止でなく、`lastStartedAt` の日が今日でなく、2:00 を過ぎていれば行う。同じ日の重なり）、`BackupNames`（名前の形、`../`、絶対のパス、`;`、`$()`、改行、128 文字超を拒む）、`BackupRetention`（作った日に 30 日を足した日以降。種類を問わない。一覧のない控えは名前の日付）、`RestoreGuards`（断り 6 つとそれを通す指定）、`StatusRules`（警告 10 の閾値の境目。2 日、1 時間、10 GB、36 時間、0700 と 0600）、`ordering/calculation` の `RetentionCutoff`（期限の日と翌日、2 月 29 日の出荷は翌年の 2 月 28 日、出荷できず、取り消し、出荷前、日本時間の 0 時のまたぎ）。時計を引数で受け、境目を確かめる: UTC の 14:59:59 と 15:00:00（日本時間の 23:59:59 と 0:00:00）、期限の日と翌日、うるう日、30 日と 31 日、2:00 の前後、処理の途中で 0 時をまたぐ（**入れ物の時刻帯を UTC と日本時間の両方にして結果が同じ**。NFR15.9）。失敗するテストを先に書く（TDD）。`ArchitectureTest` に足す規則（`logical-components.md` の 4 の 1 から 6。`privacy` の公開は 4 つの入口と結果の型だけ、専用の入口の呼び元は `privacy`、`cli`、起動の追い付きだけ、休止を始める終える入口と K8、K9、K3 の消去の入口と `RestoreMarkerStore.clear` の呼び元は `privacy` だけ、要求の道の一覧を自動で作り専用の入口の名前も同じ働きの道もない、休止の判定が全入口の前の 1 か所、U8 の命令が `WebApplicationType.NONE` で動く、外の命令の起動が引数の並びでシェルを通さない、押さえる順（得意先、受注の注文番号順）が U5 から U7 と輪にならない）。**時計と起動で動く仕事（`@Scheduled`、`ApplicationReadyEvent`、`SmartLifecycle`）の一覧を自動で数え上げ、期待の一覧（`PhotoMaintenance.cleanUp`、`DailyRunner` の 2 つ、`ServiceFlagInitializer`、`SweepThrottle` の裏のスレッド）と一致することを確かめる。一覧の各仕事が、休止の間に保存場所へ触れない（`ServiceFlagInitializer` は例外）ことを、旗を休止にして呼ぶテストで確かめる**。`SafeLocation` の機械の洗い出しのテストに、U8 の名前（`erasure`）を足す。`PrivacyMessages` の文言に英語の混入がない走査 | 1 件でも失敗、全体の行の通過が 80% 未満、`stockplanning/calculation`、`purchasing/calculation`、`ordering/calculation`、`accounts/calculation`、**`privacy/calculation`** のどれかの行の通過が 95% 未満、U8 の計算のクラス 11 のどれかの行の通過が 95% 未満（別の規則。合算しない） | する | する |
| つないだテスト（`src/integrationTest`。本物の PostgreSQL（Testcontainers）と本物のファイル） | **`EighthMigrationTest`**（`@Tag("u8")`。版 7 の状態から V8 を上げて `migrate()` が 1、続けて 0。表（24）と列と権限。`service_state` が 1 行で休止なし。部分索引 4 つが `pg_index` で有効で、部分の条件が決めのとおり。`bouquet_backup` が作られ、`pg_read_all_data` だけを持ち、書けない、接続数の上限 3。`bouquet_app` が `service_state` を `SELECT`、`UPDATE` でき、`DELETE` できない。**`bouquet_app` が `operation_entry` の `personal_content` と `anonymized_at` は更新でき、`content` は更新できない**。**U7 の版の控え（V7 まで）を `pg_restore --clean` で戻してから U8 の移行を行う**: 移行が失敗せず、休止の行が残ったときはその値のまま、使い手の作成が 2 回目で重ならない。規模のデータの上げる時間を測って記録する）。消す取引の各点（`reliability-design` の 2.5 の 6 つの点）へ失敗を差し込み（4 つの方法）、5 つの表（`customer`、その得意先の `shop_order`、`operation_entry`、`order_draft`、`customer_session`）が全行の完全一致で前と同じ（NFR7.41）、再実行が成功する。求めの止める場所 **P1 から P6**（`KillPoint` で処理を途中で捨てる）で、続き（起動、1 日 1 回の処理、画面）のどれからでも成功し、結果が同じ（NFR7.42）。**同じ得意先に 2 人が同時に「消す」**（各 100 回。1 つだけが進み、後の人は `in-progress` か `already-erased`）。違う得意先 10 件を同時に（同時に進むのは 2 件まで。待ちきれないものは `lock-timeout` の原因 `gate` で断られ、再試行で成功する。順番待ちと門の待ちが**合算で 5 秒**。NFR7.43）。確定の途中の得意先に「消す」（10 秒まで待つ。待ちきれなければ得意先は使える状態のまま `declined`（`suspend-timeout`）で、勝手に続きで実行されない）。消す取引と、同じ受注の届け日の変更、結束、出荷、期限の消去の区切りが重なっても、行き詰まり 0（押さえる順。NFR7.47）。期限の消去（区切りの取引の失敗、`lock_timeout`、途中で止める。**36,500 件を 10 番目の区切りの中で止めて、次の処理で続きが成功する**。冪等。境目。版を進めない。NFR7.44、NFR2.32）。求めの記録（`LedgerFaults` で `force` の失敗、満杯、権限の失敗を差し込む。`checking` が書けなければ `ledger-unavailable` で何も行わない。`executing` が書けなければ `interrupted`。最後の行の壊れは捨て、途中の壊れは自動で進めない。追記の冪等。NFR7.45、NFR7.46）。休止（印と表の組み合わせ 6 通りの起動の動き。**全入口を `RequestMappingHandlerMapping` の一覧から自動で作って呼び、休止の間はすべて 503**。存在しない経路も 503。通すのは `/health/live`、`/health/ready`、`/assets/**` だけ。NFR3.47、NFR7.49）。休止を終える順（取引、印、旗。止まる場所 3 つ。NFR7.49）。休止を勝手に終えない（確かめ (a) から (f) を 1 つずつ失敗させて、休止が終わらず、終了番号が 0 でない。NFR3.54）。**消した後**: C4、S6、S7、S9、S11 と検索に、元の氏名、メールアドレス、届け先、贈り主、メッセージが見つからない。消した得意先のログインの答えが、存在しないメールアドレスと同じ形（NFR3.48）。受注の版が進まない。期限の消去の後に、同じ受注の届け日の変更（開いていた画面の版）が成功し、個人情報が復活しない（NFR8.10）。`endAllSessions`（社内と得意先のログインの状態が戻した後に使えない。件数が保存場所と合う。NFR5.13）。**接続**: 命令の JVM の接続が `pg_stat_activity` で 3 本を超えない（`bouquet-command`。`check-orders`、`daily`、`restore-redo`）。勧告ロック（1 日 1 回の処理を 2 つ同時に起動して 1 つだけ動く。別のプロセスを含む。ロックの接続が切れると外れる。NFR7.48、NFR2.33）。`BusyException` が「ただいま休止しています」の画面に流れず、社内の枠で内容を残して返る。`HealthProbe`（`service_state` を足した 1 つの文。休止、控えの失敗、`ledger/` の失敗で成功のまま。保存場所の停止で失敗。NFR10.41）。操作の記録の種類の登録（S11 で読める。消した得意先の番号で記録が読め、氏名は読めない。NFR10.42）。**`BackupServiceTest`**（控えの作成 9 段。時点の印で、書いている間の変更が控えにも一覧にも入らない。書きかけが一覧にも戻す対象にも出ない。7 の後 8 の前で止めた孤立した一覧が次に消える。失敗の原因ごとの後始末と記録。**`pg_restore --list` の出力の終わりが遅れて届いても、正しい控えを失敗と見ない**（今のシェルの `back_up` の確かめを、Java に移すための差し込み）。標準エラーを 4 KB だけ読み種類に分ける。10 分の上限で止め、書きかけを消す。**空きが足りなければ `no-space`**。4 つの種類が同じ形。**使い手: `daily`、`manual` は `bouquet_backup`、`upgrade`、`before-restore` は `bouquet_owner`**）。`RestoreImportTest`、`RestoreRedoTest`（戻す前の断り 6 つと指定。控えの表の変更の番号が新しすぎる控えを断る。印の作り方と止まる場所。戻す前の写しを取り直さない。確かめ (a) から (f)。注文番号の連番が `orderNumberFloor` と表の最大から進む。**消し直し**: 控えの時点で個人情報があった得意先が、戻した後に消えている）。`PrivacyLogTest`（既知の個人情報の文字列を入れた得意先で、U8 の流れのすべてを動かし、`logs/`、`ledger/`、`backups/` の一覧、命令の標準出力と標準エラー、要求の記録を走査して 1 件も見つからない。`ProcessBuilder` の引数の一覧にパスワードがない）。`RuntimeProcessTest`（外の命令の起動が、引数の並びで、シェルを通さない）。結束を走らせたまま控えを取り、戻した後に U7 の 5 つの確かめが成り立つ（NFR 9.13） | 1 件でも失敗、全部かゼロでない（5 つの表が前と違う）、止まった所から成功しない、行き詰まり 1 件以上、`lock-timeout` が基準を超える、命令の JVM の接続が 3 本を超える、個人情報の文字列が 1 件でも見つかる | する | する |
| 実行の計画 | 期限の消去の選び出しが `shop_order_unerased_shipped_idx` と `shop_order_unerased_other_idx` だけを使い、**1 年分と 5 年分で読む行の数が同じ**（`ScaleData.fiveYears`。NFR1.51、NFR2.29）。出荷前の受注の確かめと得意先の全受注の番号の読み取りが `shop_order_customer_idx` を使う。`anonymizeEntries` の選び出しが `operation_entry_personal_order_idx` と `operation_entry_personal_customer_idx` を使う（全件の読み取りなら `UNION ALL` の 2 文に書き替える）。**索引を落とした状態では全件の読み取りになり、テストが落ちる**（索引が効いていることを確かめる）。足りないと分かったら、V8 に `(customer_id, status)` の索引を足す（V8 はまだ上げていないので、番号を変えずに足せる） | 全件の読み取り、5 年分で読む行の数が 1 年分と違う | する | する |
| 端から端（Playwright。`verify` の `e2eTest`） | S9 の流れ（得意先を探す、開く、小窓で消えるものと残るものを読む、出荷前の受注があるとき実行が出ず注文番号と状態の一覧が出る、受注が 1,000 件を超えるとき理由を文で示す、**フォーカスは「やめる」、Esc で閉じ、閉じたら開いたボタンへ戻る**、消す、結果が `role="status"`、断りが `role="alert"`）、止まっている求めの枠と「もう一度行う」。**キーボードだけの流れ**（探す、開く、消す、結果を読む。NFR11.17）。消去済みの表示（C4、S6、S7、S9、S11）が文字で、項目の名前と対になる（NFR11.18）。**休止中の画面**（`lang`、見出し、`role="status"`、得意先向けと社内向けの文言、理由を出さない。503）。axe の違反 0 件（消去済みの受注、得意先、記録の各画面と休止中の画面）。幅 360、768、1280 ピクセルで S9、C4、休止中の画面が横に動かない（NFR12.9）。U1 から U7 の既存の画面のテストが、そのまま通る | 1 件でも失敗、違反 1 件以上 | する | する |
| 入れ物 | `docker/test/bouquet-test.sh` に、下の「U7 の版から U8 に上げる確かめ」の節を足す | 1 件でも失敗 | する | する |
| 速さ | `./gradlew perfTest -Punit=u8`（印 `u8`）と、手元の測定の節（`BOUQUET_TEST_MEASURE=1`）。下の「速さの段の測定項目」 | 目標を超える（測定の結果は記録し、見積もりと違えば、退き道を `nfr-design/performance-design.md` の 3、4、6 と `nfr-design/reliability-design.md` の 9.3 の順で適用する。目標は弱めない） | 単位の終わりに 1 回 | しない |

- 規模のデータは、テストの中の `ScaleData` が作る（`infrastructure-specification.md` の「規模のデータ（`ScaleData`）への U8 のデータ」）。Git には置かない。作った件数を件数の表（`COUNTS`）で確かめ、`check-orders` がずれ 0 になることを、作成の直後に確かめる。`ScaleData` が作る `ledger/` と `backups/` は、測定用の一時のディレクトリで、PC の `ledger/`、`backups/` には触れない。
- 日付（期限の日、控えの名前、2:00）は、時計を固定して確かめる。日本時間の 23 時 59 分と 0 時 0 分の端を含める。「今日」は取引の外で 1 度だけ決める（処理の途中で 0 時をまたいでも区切りどうしで期限が変わらない）。
- **失敗の差し込み**: (a) 保存の入口を包む失敗用の部品（`FailingStore`）、(b) ファイルの書き込みを失敗させる（`LedgerFaults`）、(c) 止める点（`KillPoint`。`Error` を投げて処理を途中で捨てる。プロセスが死んだものとして扱う）、(d) 本物のプロセスの強制終了（`docker/test/bouquet-test.sh` の `docker compose kill -s KILL`）。差し込みの部品は**テストの側だけ**に置き、製品の jar に入れない（製品の入れ物に、失敗を起こす入口を作らない。NFR3.46）。
- **既存テストの期待値の更新**（番号 8 を足す変更。`infrastructure-specification.md` の表）: `SecondMigrationTest` から `SeventhMigrationTest` の `migration.migrate()` の戻りの件数を 1 ずつ増やす（7、6、5、4、3、2）。`DatabaseSchemaTest` の表の一覧を 24 表にする。`Fixtures.clearBusinessData` に、`service_state` を休止なしの初期の行に戻す 1 文を足す。これを忘れると、`./gradlew verify` が V8 を足した途端に 7 件失敗する。
- **Code Generation の最初の手順**（`logical-components.md` の 5 と同じ順）: **(0) `ledger/` の置き場所の測定**（`infrastructure-specification.md` の「置き場所」の 7 項目。コードより前。結果で置き場所と NFR1.48 の基準を確定し、本人に結果を知らせる）。(1) V8、`EighthMigrationTest`、**移行の置き換えの値が届く道**（`DatabaseMigration` の 2 引数のコンストラクタ、`CommandActions` の `migrate`、`TestDatabase` の `BACKUP_PASSWORD`（ランダム。`migrated()`、`separateContainer()`、`durable()`）、9 つの移行テストの呼び出し、`BundlingPerformance` ほか `perfTest` の呼び出し。`infrastructure-specification.md` の「移行の置き換えの値が届く道」。`migrate --pending` と `verify()` は値なしのまま）、既存テストの期待値の更新（上の注記）、`Fixtures`、`HealthProbe` の読み取りへの `service_state`、`docker/test/bouquet-test.sh`（**U7 の節の `copy_sources` を `copy_sources_of "$UNIT7"` に切り替えることを含む**。下の「入れ物の確かめ」）、`ScaleData` の足し、`.gitignore`、`.env.example`、`afterMigrate.sql`。(2) 純粋な部品（`privacy/calculation`、`RetentionCutoff`）を、失敗するテストから。**`build.gradle.kts` の `calculationPackages` と `calculationClasses` への名前の足しは、そのクラスを作る手順と同じ変更で行う**（下の「行の割合」）。(3) K8、K9、K3 の足し（呼び元の制限つき）、期限の消去。(4) 求めの記録と求めの手順、S9。(5) 休止の旗とフィルター。(6) 控えの作成と消去、`Dockerfile` の道具、`compose.yaml` の役目、`bouquet` の命令。(7) 戻す手順。(8) 1 日 1 回の処理、見守り。(9) 画面と命令の出力の文言、アクセシビリティ、`docs/operations.md`。以降、テストを先に書く。

## 速さの段の測定項目（`perfTest -Punit=u8`）

| 測定 | 内容 | 基準（目標。弱めない） |
|---|---|---|
| S9 の小窓 | 規模のデータ（得意先 1 万人、1 人最大 1,000 件の受注）で、探して開いて小窓を出すまで（`previewErasure`、`listUnshippedOfCustomer`、`listStalledRequests`）を 100 回以上 | 95% が 2 秒以内（NFR1.47）。見積もり 0.1 から 0.2 秒 |
| 消す求め（標準の得意先） | 受注 50 件までの得意先で、`requestErasure` の段ごと（求めの記録の書き込み、得意先の停止、出荷前の確かめ、消す取引、`completed` の書き込み）と答えまで。`force` の時間は置き場所の測定の値 | 95% が 2 秒以内（NFR1.48）。1 回の書き込みは 95% が 0.05 秒（置き場所の測定の結果で見直す） |
| 消す求め（受注の多い得意先） | 受注 1,000 件、操作の記録 8,000 行の得意先の消す取引（`txMillis`）。**上限（`ErasureLimits.MAX_ORDERS` 1,000）を、測って 4 秒に収まる最大の件数で決め直す**（1,000 より大きければ上げる） | 95% が 3 秒以内、最大 5 秒以内（NFR1.49）。見積もり 0.55 から 1.65 秒 |
| 期限の消去の区切り | 区切りの件数 250、500、1,000 の順に、36,500 件の「たまった日」と 100 件の通常の日で、区切りの取引の長さ（`txMillis`）と全体の時間。**初期値 500 を、基準を満たす最大の値に決める** | 区切りの取引が 95% で 1.5 秒以内、最大 3 秒以内（NFR1.50）。全体は 60 分以内（NFR1.57）。年がたっても対象がない日の消去が 95% で 0.1 秒以内、対象 100 件の日が 95% で 1 秒以内（NFR1.51。5 年分） |
| 消去済みの表示 | C4、S6、S7、S11 を 100 回ずつ。消した受注を含む規模 | U5 から U7 の目標のまま（NFR1.58）。休止の旗の読み取りで、通常の画面が 5% を超えて遅くならない（NFR1.56） |
| 休止の判定と休止中の画面 | 旗の読み取り 1 要求あたり。休止中の画面（503）の応答 | 1 ミリ秒以内（判定）、95% が 0.5 秒以内（休止中の画面。NFR1.56） |
| 控えの作成 | 1 年分と 5 年分で、5 回。時間（`backup.completed` の `millis`）と大きさ（`sizeBytes`）。圧縮 `zstd:1`、`nice -n 10`。**通しの負荷の最中に作る** | 目標 5 分以内、上限 10 分（NFR1.53）。画面の応答の 95% が NFR 1.46 のまま。大きさが 150 MB 以内（NFR2.30。1 年分）、`backups/` の合計 5 GB 以内。足りなければ、圧縮の強さ、`pg_dump` の動く時刻を 2:00 に固定する案（昼は手で行う命令だけにする）、`app` のメモリの順（`infrastructure-specification.md` の「resource sizing」） |
| 古い控えと求めの記録の消去 | 控え 40 個、求めの記録 1,000 ファイル | 消去が 95% で 5 秒以内、一覧の読み取りが 1 つ 10 ミリ秒以内、100 個で 0.1 秒、走査が 0.5 秒以内（NFR1.54） |
| 戻す手順 | `./bouquet restore` を 3 回（段ごとの時間は `restore.step-completed`。見積もりの低い側と高い側と並べた表を、Build and Test の成果物に残す）。`-j 2` と `-j 3` の比べ。一覧のない古い控えの時間。**人の時間（控えを選ぶ、状態を見る）を、命令 3 つ以内で見積もり、30 分の目標の残りに含める** | 3 回すべてが 1 時間以内（要件。NFR1.55）。目標は 30 分以内（仮の値）。超えたら、`-j` の数、圧縮の強さ、戻す前の写しの順に直す。60 分を超えれば、控えの形を見直し、事業責任者に知らせる |
| 1 日 1 回の処理 | 通常の日（期限の消去 100 件、控え 1 つ、古い控え 1 つ）とたまった日（36,500 件）の全体と段ごと | 通常の日は 20 分以内、たまった日は 60 分以内（NFR1.57）。60 分を超えれば `slow=true` の警告 |
| `status`、`endAllSessions` | `status` を、保存場所が使えるときと、止めたときに各 10 回。`endAllSessions` を、ログインの状態 10,000 件で | `status` は 3 秒以内（使えるとき）、5 秒以内（使えないとき。落ちない）。`endAllSessions` は 2 秒以内（NFR1.59）。見積もり 約 1 秒、0.1 から 0.3 秒 |
| **通しの負荷** | U7 の通しの負荷（得意先 50 人、社内 10 人。5 分。NFR 1.46）に、次を**重ねる**。(a) 期限の消去（「たまった日」36,500 件。500 件区切り）と、同じ受注の範囲の届け日の変更、結束、出荷。(b) 控えの作成。(c) 得意先の求め（違う得意先 10 件を同時に）。(d) 1 日 1 回の処理の全体 | 操作の 95% が NFR 1.31 から NFR 1.46 の目標内（NFR1.52）。区切りの取引の待たせる長さが最大 3 秒で、操作の側の `lock-timeout` が 0 件。控えの作成が 10 分以内で、画面の表示と保存の 95% が 2 秒以内（一覧と可否は 3 秒）。求めのうち待ちきれないものが `lock-timeout`（`gate`）で断られ、再試行で成功する。**接続の使用中の最大が 18 本を超えない**（残り 2 本。`pg_stat_activity` と接続の集まりの計測）。接続待ちの 95% が 0.5 秒以内。**結束の事前の読み取りが重なった最大の使用中の本数を記録する**（`infrastructure-specification.md` の「U7 の予算の表の更新」。20 本に貼り付くなら、事前の読み取りを列の中に入れる案を本人に相談）。**あわせて記録する**: 求めの拒み（`lock-timeout`、原因 `connection`）の件数、接続待ちの 95%。3 回の測定のうち 2 回以上で、使用中の最大が 20 本に 1 秒以上貼り付く、求めの拒み（`connection`）が標準の得意先の求め 100 件のうち 1 件以上、接続待ちの 95% が 0.5 秒超、のどれかが起きたら、退き道 (a)、(b)、続けば (c)（枠 22 本）へ進む（`infrastructure-specification.md` の「退き道 (c) へ進む条件」）。結果は「人の判断」の表の行 8 の確定の材料にする |
| 規模のデータの前後 | `ScaleData` に U8 の足しを入れた後、`-Punit=u1` から `u8` をすべて動かし、前に記録した値と比べる | U8 の変更だけが理由で、基準を満たさなくなる測定が出ない。出たら、その測定の記録を新しい入力で取り直し（基準は弱めない）、基準を満たさなければ本人に相談する |

- 測定は、**見積もりを書いた値と実測を並べて記録する**。実測が見積もりと違えば、設計の文書の「未測定の見積もり」の値を、実測で書き換える。
- 速さの段は、GitHub では動かさない（手元で単位の終わりに 1 回）。
- **手元の測定の節**（`docker/test/bouquet-test.sh` の `BOUQUET_TEST_MEASURE=1` のときだけ動く。GitHub の `container` では動かさない）: 規模のデータ（受注 36,500 件、在庫の増減 約 365,000 行、操作の記録 約 300,000 行、求めの記録 100 件、消し直しの対象 100 件）を、入れ物の保存場所に流し込む小さな命令（`perfTest` の中の `main`。名前は Code Generation で決める）で作り、`./bouquet backup` と `./bouquet restore` を 3 回通す。段ごとの時間は `restore.step-completed` から読む。**20 分の上限（`container`）に入れないための決め**（規模の戻しは 6 分から 33 分かかり、1 回でも 20 分に近づく）。

## 行の割合（NFR13.10）

| 項目 | 内容 |
|---|---|
| 全体 | `totalCoverage` で、行の 80% 以上。U1 から U7 のまま、`./gradlew verify` の中で確かめる。基準は変えない（弱めない） |
| 計算の部分（パッケージ） | 現在は 4 つの `rule`（`stockplanning`、`purchasing`、`ordering`、`accounts` の `calculation*`。各 `element = "PACKAGE"`、`LINE` 0.95）と、`classDirectories` の `include` 4 つがある。U8 は新しいパッケージ **`bouquet.privacy.calculation`** を作るので、`calculationPackages` に**足す**（規則と `include` が自動で増える。`calculationTargetsExist` の対象のパッケージも増える）。`ordering/calculation` の `RetentionCutoff` は、既存のパッケージの中なので、パッケージの `rule` は足さない |
| クラス単位の規則（足す） | `ordering/calculation` は U5 から U7 のクラスが高く、パッケージ全体の 95% では、新しいクラスの穴が隠れうる（U4 の「合算で隠れる」指摘と同じ種類。U6 と U7 の扱い）。`privacy/calculation` は全部が新しいが、クラスごとの穴が合算で隠れないよう、**同じく足す**。`build.gradle.kts` の `calculationClasses`（いまは 5 つ）に、次の 11 を**足す**。`bouquet.ordering.calculation.RetentionCutoff`、`bouquet.privacy.calculation.ErasureProgress`、`ErasureRules`、`LedgerLines`、`LedgerRetention`、`ServiceStateRules`、`DailySchedule`、`BackupNames`、`BackupRetention`、`RestoreGuards`、`StatusRules`。**順序（U7 の R-04 と同じ）**: `calculationTargetsExist` は、足した名前に当たる `.class` が出力先になければ失敗する（実物）。名前を先に足し、クラスを後で作ると、その間の `./gradlew verify` が落ちる。そこで、**各クラスの名前は、そのクラスを作る手順（計算のテストを先に書き、クラスを作る変更）と同じ変更で足す**。`bouquet.privacy.calculation` の `calculationPackages` への足しは、**そのパッケージの最初のクラスを作る変更**と同じ変更で行う。各クラスに `rule`（`element = "CLASS"`、`includes = listOf(名前, 名前 + "$*")`、`counter = "LINE"`、`minimum = 0.95`）が、一覧から自動で作られる。**内部型は避ける方針も併せる**: 結果の型（拒みの種類、警告の種類など）は、内部型にせず、同じパッケージの独立した型にする。クラス名は、Code Generation で実際の名前に合わせて綴りを確かめる（`logical-components.md` の名前を元にしたので、綴りが変わりうる） |
| 毎回の検査（変更なし） | `calculationTargetsExist` は、`calculationClasses` から対象を作る（実物）ので、足した 11 が自動で「出力先に `.class` がある」の確認の対象になる。コード変更は要らない。綴りを間違えると、クラスがないとして失敗し、対象の名前が出る |
| 完了条件 | 11 のクラスのそれぞれについて、テストを一時的に外して、クラス単位の規則が実際に失敗し、クラス名が出ることを確かめる（1 回。確かめたら元に戻す）。クラス名を一時的に綴り違いにして、`calculationTargetsExist` が失敗することを確かめる（1 回）。`privacy/calculation` のパッケージの規則も、同じ形で 1 回確かめる |
| 手元と GitHub | どちらも `./gradlew verify`。push の前に手元で全部通し、push の後に GitHub でも同じ確認を動かし、失敗したら次の作業より先に直す（`team.md`）。**この文書では、GitHub の動かし方の記述だけで、push はしない** |

### `./gradlew verify` への組み込み（まとめ）

| 足すもの | `verify` の中のどこ |
|---|---|
| `EighthMigrationTest` ほか、`@Tag("u8")` のつないだテスト | `check`（`integrationTest`。Testcontainers が要るので Docker が動いている手元と GitHub の `verify` で動く） |
| `ArchitectureTest` の足し、`PrivacyMessages` の走査、`PrivacyLogTest` | `check`（単位テストと `integrationTest`） |
| S9、C4、休止中の画面の Playwright と axe | `e2eTest`（`verify` が依る） |
| `calculationCoverage`（`privacy/calculation` と 11 のクラス）、`totalCoverage` | `verify` が依る（`check` の後） |
| `docker/test/bouquet-test.sh`、`perfTest` | `verify` に**入れない**（`container` の job と、手元の単位の終わり） |

## 入れ物の確かめ（`docker/test/bouquet-test.sh`）

U7 の Bolt のコミット `514fba7` を、`UNIT7` として足す（`UNIT1` から `UNIT6` と同じ形。直前に「# Unit ⑦ を終えたときのコード。」の 1 行と `readonly UNIT7=514fba7`）。**先に、U7 の節（1179 行付近）の `copy_sources` を `copy_sources_of "$UNIT7"` に切り替える**（U6 の節が U7 のときに `copy_sources_of "$UNIT6"` へ切り替えたのと同じ。直前に「# Unit ⑦ の源で上げる。今の源では、番号 8 の表の変更も当たり、番号 7 だけを完全に戻す確かめが成り立たない。」の 1 行を足す）。切り替えないと、U7 の節の `unit7` が V8 入りの作業ツリーから作られ、U7 の節の「完全に戻す」（`DELETE FROM flyway_schema_history WHERE version = '7'`）が版 8 を残したまま版 7 だけを消し、続く `unit7again` で Flyway が「適用されていない版 7」を見つけて検証に失敗する（`*:future` は未来の版だけを許す）。**この切り替えは、Code Generation の最初の手順（1）に含める。** U7 の節の最後の「待ち受けの口（Unit ⑦）」の確かめ（`docker port`、版 3 つ）は、**U8 の節の最後へ移し**、「Unit ⑧」にし、版は `unit7base unit8 unit8again` にする（`clean_up` で版が作り直されるため）。U7 の節の中の版の数の確かめは、その節の最後に置き直す。命令は、`./bouquet` の既存のもの（`setup`、`create-admin`、`start`、`upgrade`、`rollback`、`stop`、`check-orders`、`status`）と、**U8 が足す `backup`、`restore`、`daily`**、既存の道具（`sql`、`send`、`visit`、`hidden`、`shop_visit`、`shop_send`、`shop_place_order`）を使う。

### 既存の節の更新（今の作業ツリーで動く、先頭の節）

| 節 | 変更 |
|---|---|
| 準備（NFR14.1、NFR4.2） | **`.env` に `DB_BACKUP_PASSWORD` がある**（`[0-9a-f]{48}`、0600）。`backups/`、`ledger/`、`ledger/erasure/` が 0700。入れ物の中の `pg_dump --version` と `pg_restore --version` が 18。入れ物の `LABEL bouquet.commands` が `u8` |
| 版を上げる、戻す（NFR14.2、NFR9.3） | **`back_up()` の廃止**に合わせる。(1) 「一覧の終わりが遅れて届いても」の差し替えの `docker`（`pg_restore --list` の終わりを遅らせる）の確かめは、**`BackupServiceTest` に移す**（確かめの本体が Java に移ったため。上の「つないだテスト」）。節からは、差し替えの `docker` を外し、「表の変更がある版に上げる」「先に写しを取る（`*.dump` が 1 つ。一覧の `.json` も 1 つ）」「写しは持ち主だけが読める（0600）」に絞る。(2) 「残す版は新しいものから 3 個」は、そのまま。(3) `backups()` の数え方は `*.dump` のまま（一覧 `.json` を数えない） |
| 表まで戻す（`docs/operations.md` の手順） | 手順書の手の `pg_restore` の手順は、`./bouquet restore` に差し替わるが、**手の手順も残し**（`./bouquet` が使えないときの手当て）、この節は手の手順のまま通る。`./bouquet restore` は U8 の節で確かめる |
| 各 Unit の節（U1 から U7） | 変えない（古い源の `bouquet`、`compose.yaml`、`Dockerfile` を使う。手の `docker exec "$DB" pg_dump` の写しも、そのまま） |

### U7 の版から U8 に上げる確かめ（NFR14.11、NFR14.12、NFR7.50、NFR9.18）

| 段 | することと確かめ（成功の条件） |
|---|---|
| 1 U7 の版を作る | `clean_up` の後、`git archive "$UNIT7"` で U7 の版（`unit7base`）を作って起動し、担当者を作ってログインする。SQL で、仕入先、単品 `BA001`、商品 `HT001`、入荷分 `LOT1`（1,000 本。`received` の行 +1,000 を持つ）。得意先 2 人（`C1`、`C2`）、受注 4 件（`shop_place_order` で確定）: `O000001`（`C1`。出荷前（受付済み））、`O000002`（`C1`。出荷済み）、`O000003`（`C2`。出荷済み）、`O000004`（`C2`。出荷済み）。出荷済みは SQL で状態と日付を整える（U7 の節と同じ道）。`backups/` を 0755 のまま作っておく（実物に合わせる）。確かめ: U7 の版で起動する、`check-orders` が終了番号 0、`.env` に `DB_BACKUP_PASSWORD` がない、入れ物に `pg_dump` がない |
| 2 U8 に上げる | `copy_sources` の後、`BOUQUET_VERSION=unit8 ./bouquet upgrade`。確かめ: 上げる、**`.env` に `DB_BACKUP_PASSWORD` が足され（`[0-9a-f]{48}`、0600）、ほかの値は変わらない**、写しが 1 つ増える（`backups` が 1。一覧の `kind` が `upgrade`、`schemaVersion` が 7。**持ち主の使い手で取った**。`bouquet_backup` がまだない状態で成功する）、`backups/` と `ledger/`、`ledger/erasure/` が 0700、`flyway_schema_history` に版 8 が成功で入る、表の数が上げる前より 1 つ増える（`service_state`）、`service_state` が 1 行で休止なし、部分索引 4 つが `pg_index` で有効で、部分の条件が決めのとおり、`bouquet_backup` が作られ（`rolcanlogin`、接続数の上限 3）、`pg_read_all_data` を持ち、**そのパスワードでログインでき、書き込みはできない**、`bouquet_app` の列の権限（`has_column_privilege`）が `personal_content`、`anonymized_at` の更新は真、`content` は偽、`/health/ready` が 200、受注と使用予定の件数が上げる前と同じ、入れ物の `pg_dump --version` が 18、入れ物の `LABEL` が `u8` |
| 3 控えを作る | `./bouquet backup`。確かめ: 終了番号 0、`backups/` に `bouquet-<日付>-<時刻>.dump` と同じ名前の `.json` が 1 組増え、0600、`.partial`、`.tmp` が残らない、一覧の受注の件数と本数が SQL の値と一致する、`pg_restore --list` で表のデータの項目がすべての表にある、一覧に個人情報（氏名、メールアドレス）がない、名前の時刻が日本時間。もう一度 `./bouquet backup` を動かすと作れる（種類 `manual`。同じ秒なら `-2`）。**`backup` を 2 つ同時に動かすと、1 つは「ほかの処理が動いています」で終了番号 1**。仕組みは動いたまま（`/health/ready` が 200 のまま）。`status` が控えの数と最後の日時を示し、終了番号 0 |
| 4 個人情報を消す（S9。出荷前の受注があるとき） | 担当者として（Cookie 入れを使う）、`C1` の確かめの画面を開く（GET。開いただけで何も変わらない）。消す（POST、合言葉つき）。確かめ: **断る**（出荷前の受注 `O000001` があるため。注文番号と状態が示される）、`C1` は使える状態のまま（ログインできる）、`ledger/erasure/<求めの番号>.jsonl` が 2 行（`checking`、`declined`。`reason` が `unshipped`。**氏名、メールアドレス、注文番号がファイルにない**）、操作の記録に `customer.erasure-declined` が 1 件、受注の個人情報は変わらない |
| 5 個人情報を消す（完了） | `O000001` を、結束と出荷の画面で出荷済みにする（U7 の道）。`C1` を消す。確かめ: 完了（`already-erased` でない）、`C1` の氏名、メールアドレス、パスワードの情報が空で `anonymized_at` がある、`C1` の全受注の個人情報の 5 つが空で `anonymized_at` がある、**受注の版、件数、合計、商品、日付、状態は変わらない**、`C1` の下書きが無い、操作の記録の `personal_content` が空で `content` が同じ、`customer.erasure-completed` が 1 件（氏名なし）、求めのファイルが `checking`、`executing`、`completed` の 3 行、`C1` でログインできず、**答えが存在しないメールアドレスと同じ形**、同じ POST をもう一度送ると `already-erased` で、求めのファイルが増えない、`C2`（消していない）の受注の個人情報は残っている、得意先として見る `C2` の画面に `C1` の受注が出ない、`check-orders` が終了番号 0 |
| 6 1 日 1 回の処理と期限の消去 | SQL で `O000003` の出荷日、届け日、出荷した日を 2 年前に整える（`CHECK` に合う同じ 1 回の更新）。`./bouquet daily`。確かめ: 終了番号 0、`ledger/daily-run.json` に 6 つの段の結果（`succeeded`）、`O000003` の個人情報が空で `anonymized_at` がある（**版は進まない**）、`O000004`（期限が来ていない）は残る、種類 `daily` の控えが 1 つ増える、`status` に「期限が過ぎた受注が残っています。」がない。もう一度 `./bouquet daily` を動かすと、控えの段は `skipped`（`already-today`）。**`./bouquet daily` を 2 つ同時に動かすと、1 つだけが動き、もう一方は「ほかの処理が動いています」で終了番号 1**。動いている間、`pg_stat_activity` の `bouquet-command` が 3 本を超えない |
| 7 `status` と警告 | `./bouquet status` が終了番号 0（今の版、動いている、休止なし、控え、1 日 1 回の処理、求めが 0 件）。警告を 1 つずつ作り、そのたびに確かめ、直す: (a) `backups/` を 0755 にする → 「`backups/` か `ledger/` の権限が広すぎます。」と終了番号 1。(b) 求めのファイルを 2 時間前の `checking` で作る → 「止まっている求めがあります。」。(c) 作った日が 31 日前の名前の控えを置く → 「控えを消せていません。」（次の `daily` で消える）。(d) `ledger/` を書けなくする（0500）→ 「求めの記録を書けません。」。(e) **`docker compose stop db`**（保存場所を止める）→ `status` が **5 秒以内**に終わり、読めた分と理由を示し、落ちない（終了番号 1）。起動し直して 0 に戻る |
| 8 控えを戻す | 先に、`C4` として得意先を 1 人足して、出荷済みの受注 `O000005` を作り、**控え `X` を取る**（`backup`）。次に `C4` を消す（求めが `completed`）。ログインの状態を 1 つ作っておく（社内、得意先）。`./bouquet restore <X の名前>`。確かめ: 終了番号 0、**戻す前の写し**（`kind` が `before-restore`）が 1 つ増える、戻した後、`C4` の個人情報が**空になっている**（控えの時点では個人情報があった。**戻した後に消し直された**）、期限が過ぎた `O000003` が空のまま、戻す前に作ったログインの状態が使えない（ログインの画面へ）、`check-orders` が終了番号 0、確かめ (a) から (f) の成功が命令の出力にある、注文番号の連番が、戻す前の最大の番号より大きいところから始まる（次の受注が `O` の番号の重なりを起こさない）、`status` が休止なし、印がない、`ledger/erasure/` の `C4` の求めが `completed` のまま増えない、入荷分の不変条件 5 つ（`infrastructure-specification.md`、U7 の「控えから戻した後」と同じ）が成り立つ |
| 9 止める場所で強制終了する | (a) **取り込みの途中**: `restore` の入れ物が `pg_restore` を動かしている間に、`docker kill` する。確かめ: 印が `restoring`、`./bouquet start` で画面が **503（休止中の画面）**、`/health/ready` が 200 で本文 `UP suspended`、**保存場所に書かない**（休止の間、`pg_stat_activity` に仕組みの書き込みがない）。同じ `./bouquet restore <X の名前>` をもう一度行うと成功し、**戻す前の写しは増えない**（取り直さない）。(b) **消し直しの途中**: `redo` の入れ物が動いている間に `docker kill` する。確かめ: 印が `redoing`、表は休止。`./bouquet restore --continue` で成功し、取り込み直さない（`pg_restore` が動かない）。(c) **起動で続ける**: (b) をもう一度行い、`./bouquet start` で仕組みが自分で `redoAfterRestore` を行い、休止を終える（印が消え、表が休止なし）。(d) **休止を終える順**: 印が消えた後に表が休止のまま、という状態にならない（途中で止めたとき、再起動で必ずふだんの状態か、やり直せる状態になる） |
| 10 休止の間の全入口 | 印が `redoing` の間（手順 9 の (b) の状態）に、仕組みを起動し、入口の一覧（`/`、`/login`、`/shop/…`、`/customers/…`、`/bundling`、存在しない経路、POST）を呼ぶ。確かめ: **すべて 503**（`Retry-After`、`Cache-Control: no-store`。得意先向けと社内向けの文言が違い、理由を出さない）、`/assets/**` と `/health/live` は通る、`/health/ready` は 200 `UP suspended`。**休止の間、`PhotoMaintenance` が写真を消さない**（`photo.cleanup-skipped`）。印を `restore --continue` で終え、画面が通る |
| 11 `rollback`（NFR14.12） | 3 つの場合。(a) **印がある**（手順 9 の (b) の状態）: `./bouquet rollback unit7base` が、戻さずに、先に済ませる手順（`./bouquet restore --continue`）を示し、終了番号 1、今の版が変わらない。(b) **止まった求めがある**（`executing` の求めを作る）: 同じく戻さず、案内する。(c) **どちらもない**: 戻せる。`rollback --force-rollback` は、(a) と (b) でも戻し、`rollback.forced` が残る。(c) の後の確かめ: U7 の版が番号 8 が履歴にあるままで起動する（`/health/ready` が 200）、**消した得意先と受注を U7 の版が例外なく表示する**（得意先の履歴、S6 の一覧と詳細。空の氏名と住所）、`service_state`、索引、`bouquet_backup` は残る、**`./bouquet backup` が「今の版（U7）にはこの命令がありません。」で終了番号 1**、`./bouquet status` が今の出力だけを示して「この版には U8 の確かめがありません。」を添える、U7 の版の `check-orders` が終了番号 0。**順の確かめ（レビュー R-04）**: `rollback-check` は `APP_VERSION` を替える前に、今の版（U8）の入れ物で動くこと（`docker ps` の入れ物の画像が `unit8`、印があるとき `APP_VERSION` が変わらず、`current` の版も変わらない）。**命令ごとの資格**: `ops` の入れ物の環境に、`daily` では `DB_OWNER_PASSWORD` がないこと（`docker inspect`）。**U8 の命令がない版に戻した後の `rollback`（U7 から U6 へ）が、`rollback-check` を飛ばして戻せる**ことを、入れ物の `LABEL` の有無の判定で確かめる（版の名前に頼らない） |
| 12 完全に戻す（手順書の 5 手順） | U7 の版の間は `backup` がないので、**先に手の写し**（`docker exec "$DB" pg_dump …`。手順書の「U8 の命令がない版の間の写し」）を取る。アプリを止める。`DROP INDEX`（4 つ）、`DROP TABLE service_state`、列の権限の `REVOKE`、`DROP OWNED BY bouquet_backup` と `DROP ROLE bouquet_backup`、`flyway_schema_history` の番号 8 の行を消す。U7 の版を起動する。確かめ: 索引 4 つが無い、`service_state` が無い、`bouquet_backup` が無い、履歴の番号 8 の行が無い、**消した得意先と受注、操作の記録は残っている（業務データが失われない。消した個人情報は戻らない）**、`ledger/` と `backups/` は残る、U7 の版で起動して `check-orders` が 0 |
| 13 上げ直す | `BOUQUET_VERSION=unit8again ./bouquet upgrade`。確かめ: 上げ直せる、写しが増える（持ち主の使い手。`bouquet_backup` がまだない）、V8 が作り直す（`service_state` が休止なし、索引 4 つ有効、`bouquet_backup` が作られ、**`.env` のパスワードでログインできる**）、`check-orders` が 0、**消す操作が動く**（新しい得意先を 1 人足して消せる） |
| 14 U8 より前の控えを戻して V8 が再び動く（NFR14.11） | 手順 2 で取った写し（`kind` が `upgrade`、`schemaVersion` が 7）を、`./bouquet restore <名前>` で戻す。確かめ: 戻す手順が成功する（表の変更の番号が今の版より新しくない控えは通る）、**取り込み直後に履歴が 7 に戻り、`restore-import` の表の変更で V8 が再び動いて成功する**（`service_state`、索引、`bouquet_backup` が残ったまま。休止の行が残っていたら、その値のまま）、控えの時点で個人情報があった `C1` が、**戻した後に消し直されている**（求めの記録から）、`check-orders` が 0、`status` が休止なし |
| 15 外向きの通信を止める（NFR6.8） | 内側だけのネットワーク（`internal: true`。テスト専用の `compose` の重ね書き `docker/test/compose.isolated.yaml`）に切り替え、仕組みを止める。確かめ: **入れ物の中から `apt.postgresql.org` の名前が引けない**（止まっている証拠）、それでも `./bouquet backup`、`./bouquet daily`、`./bouquet restore` が成功する（画面は開けない形なので、HTTP の確かめは行わない）。元のネットワークに戻す |
| 16 待ち受けの口（Unit ⑧） | 既存の待ち受けの確かめ（NFR 6.1）が通ること。`docker port` の出力が `127.0.0.1` だけで、口が増えていないこと。保存場所は公開しない。版が 3 つに収まる（`unit7base unit8 unit8again`） |

- 成功の数、失敗の数の出し方、記録に仮のパスワードを出さない決まり、自分が作ったものだけを消す決まりは、既存の道具のままにする。パスワード（`DB_BACKUP_PASSWORD` を含む）、合言葉、ログインの値は、スクリプトの出力に出さない。
- 画面の送信（S9 の確かめと消す）の道具は、Code Generation で決まる入口の名前に合わせて書く。上の確かめ（件数、日付、版、権限、ファイルの中身、索引、使い手）は、入口の名前に依らない。
- **本物のプロセスの強制終了**（手順 9）は、止まる場所（`restoring`、`redoing`）を狙うために、印の `stage` を待ってから `docker kill` する（時間で狙わない）。印の `stage` が出るまで 1 秒ごとに読み、30 秒で諦めて失敗にする。
- つないだテストのほうに置くもの（入れ物の確かめには置かない）: 門と順番待ちの埋め込み、`BusyException` の写し、求めと取引の各点への失敗の差し込み、確かめ (a) から (f) を 1 つずつ失敗させる差し込み、止める点 P1 から P6、期限の消去の途中の停止、接続の数え方、日付の境目。入れ物の確かめは、実際の `./bouquet` と実際の入れ物でしか確かめられないこと（上げる、戻す、完全に戻す、控えを作る、戻す、強制終了、権限、使い手、`LABEL`、外向きの通信、待ち受けの口）に絞る。
- 手順 9 と 11 と 14 は、U7 の節（10 手順）より手順を増やす（全部で 16 手順）。時間は未測定（下の「時間の上限」）。

## 時間の上限

`verify` と `container` は、それぞれ 20 分の上限のままとする（`.github/workflows/verify.yml`。変えない）。

測った値は少ない。U5 から U7 の記録にある `container` の走りは、U1 の push の約 3.6 分（2026-12-19）の 1 件だけで、U2 から U7 の入れ物の時間は未測定である。**U8 の入れ物の確かめは、U7 の節より重い**（強制終了と取り込みを含む。控えの作成と戻すを実際に動かす）。**U8 の節の前に U7 までの節が走る**（節は積み上がる）ので、`container` の時間は、節が増えるたびに伸びる。増える時間は未測定。

- 12 分と 15 分の閾値は、U1 の 1 回の実測（約 3.6 分）を根拠にした仮の値で、U2 から U7 の実測はない。**最初の U8 の push の後、実測値で見直す**。
- 最初の U8 の push で、`container` と `verify` の時間を記録する（GitHub の走りの時間を、この文書か手順書に 1 行足す）。
- 閾値は 12 分。超えたら、テストを減らさず、U7 の版の作成を U6 から U7 の節と共有する（続きから始める）か、版の作成の待ちを並べる。節が積み上がって 12 分を超える場合は、古い節（U1 から U5）の版の作成を共有する案も試す。**規模のデータでの戻す測定は、`container` に入れない**（手元の節。上の「速さの段の測定項目」）。
- 15 分を超えたら、本人に相談して上限を見直す（暗黙に 20 分を上げない）。20 分に達したら、失敗とする。
- `verify` は、つないだテスト（止まる場所、同時の操作、控えの作成と戻すの検査）と、端から端（S9、休止中の画面、axe と幅 3 つ）が増える。同じ扱いで、最初の U8 の push で測り、閾値は 15 分（仮）とする。
- **入れ物の道具の層**（`postgresql-client-18`）は、`container` の最初の U8 の版の作成で取りに行き、同じ job の中の後の版では作り置きが使われる（層は命令の文字が同じなら再利用される）。GitHub の走りでは、PGDG に届かないときに job が失敗する（ネットワークの問題は、再実行で確かめる）。

## GitHub の動かし方（記述のみ。push はしない）

| 項目 | 内容 |
|---|---|
| ワークフロー | `.github/workflows/verify.yml`。`verify`（整形、検査、全部のテスト、行の割合）、`container`（`docker/test/bouquet-test.sh`）、`security`（秘密の値と外部の部品の探索）の 3 つの job。**U8 では変えない**。`BOUQUET_TEST_MEASURE` は、`container` に渡さない（手元だけ） |
| 履歴の取り出し | `container` は `fetch-depth: 0` で、全履歴を取り出す。`UNIT7=514fba7` は `pure-aidlc` の履歴にあり、そのまま取り出せる。コミットが別のブランチに移るなどして届かなくなったときは、`git archive` が失敗し、入れ物の確かめが落ちる（その場合は、コミットの名前を直す） |
| 動かすとき | 本人が push したとき。この段階（インフラの設計）では、push しない。push の前に、手元で `./gradlew verify` と `docker/test/bouquet-test.sh` を通す（`team.md`）。通らないものは、次の作業より先に直す |
| 失敗したとき | 失敗した job の報告（`reports`）と画面の写真を残す（既存）。`container` の失敗は、手元で `docker/test/bouquet-test.sh` を動かして再現する。強制終了の確かめの失敗は、`docker compose logs` と `ledger/`、印の `stage` を見る |
| 秘密の値 | テストの `.env` は、`./bouquet setup` が無作為に作る（`DB_BACKUP_PASSWORD` を含む）。**固定の値をテストにも書かない**。`security` の job（`gitleaks`）は、履歴に `DB_BACKUP_PASSWORD` の値が入っていないことを引き続き確かめる |
| 禁止（`project.md`） | 明示の許可なしに `pure-aidlc` 以外のブランチへ push すること、および force push することは、しない |

## 版を上げる、戻す

| 項目 | 内容 |
|---|---|
| 方式 | U1 から U7 のまま。本人が `./bouquet upgrade` を動かす。自動では配置しない |
| 上げる前 | 表の変更（番号 8）があるため、命令が写しを取る。**写しは `ops` の `backup --kind upgrade`（持ち主の使い手）**。写しに失敗したら上げない。**アプリを止めて上げる**（索引の作成の間）。最初の U8 への上げは、インターネットが要る（道具を取りに行く。取れなければ、版を上げずに止まる） |
| U7 の版に戻す | `./bouquet rollback <版>`。**先に `rollback-check`**。表も索引も使い手も戻さない。U7 の版は、番号 8 の履歴があっても起動する（`*:future`）。U7 の版は、Git の履歴にある U7 のコミット `514fba7` から、捨てる場所に取り出して作る |
| 戻したときに変わること | 消す画面、1 日 1 回の処理、控えの自動作成、休止の仕組みが無くなる。**消した個人情報は戻らない**。`service_state`、索引、`bouquet_backup`、`ledger/`、`backups/` は残る。U8 の命令（`backup`、`daily`、`restore`）は「この版にはありません」と断る |
| 完全に戻す | 手順書の 5 手順（先に写し、止める、V8 の物を落とす、版 8 の行を消す、U7 の版を起動する）。業務データは失われないが、消した個人情報は戻らない |
| 控えから戻す | `./bouquet restore <名前>`（`restore-import` と `restore-redo`）。戻した後に消し直しと確かめ (a) から (f) が動き、成功するまで休止を終えない。控えの後の変更は失われる。戻した後に、U7 の 5 つの確かめ（NFR 9.13）も成り立つこと |
| 秘密の値 | 足すのは `.env` の `DB_BACKUP_PASSWORD` だけ。`./bouquet upgrade` が足す。ほかの値は変えない |
