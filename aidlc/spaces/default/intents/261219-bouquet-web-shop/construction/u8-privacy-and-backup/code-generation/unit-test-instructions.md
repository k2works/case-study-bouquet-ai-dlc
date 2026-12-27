# U8 のテストの手引き

## 道具と準備

- Java と Gradle、テスト用の入れ物（Docker）は、Unit ① から ⑦ と同じものを使う。新しく入れるのは、仕組みの入れ物の道具 `postgresql-client-18`（`pg_dump`、`pg_restore`。`Dockerfile` に足す。取りに行くのは入れ物を作るときの 1 回だけ）。
- 本物の PostgreSQL を使うテスト（`integrationTest`、`e2eTest`、`perfTest`）は、Unit ① で入れた入れ物の PostgreSQL（`postgres:18.7`）を使う。Docker が動いていること。手元のテストが使う `pg_dump` と `pg_restore` の置き場所は、計画の手順 1 の測定で確かめる。
- U8 のつないだテストは、**本物のファイル（`ledger/`、`backups/` の一時のディレクトリ）、本物の保存場所、本物の外の命令**を使う。代わりの物（差し替えの部品）で止まった所からのやり直しを確かめない。PC の `ledger/` と `backups/`、動いている仕組みには触れない。
- ブラウザのテストは Chromium と WebKit を使う。担当者の Cookie で S9、C4、S6、S7、S11 と休止中の画面を使う。
- 最初の `u8` のテストは、計画の手順 5（操作の種類 6 つ）で作る。それまでは `-Punit=u8` に該当するテストがない。この手順の最初の赤が、命令の動くことの確かめになる。ただし、手順 1 から 4 の測定と土台の変更は、`./gradlew test`、`integrationTest` の全体で確かめる。

## 動かす命令（U8 だけ。作業場所の最上位から動かせる）

| 目的 | 命令 |
|---|---|
| U8 の小さなテスト | `./gradlew test -Punit=u8` |
| U8 のつないだテスト | `./gradlew integrationTest -Punit=u8` |
| U8 のブラウザのテスト | `./gradlew e2eTest -Punit=u8` |
| U8 の速さの測定 | `./gradlew perfTest -Punit=u8` |
| 計算の部分だけ | `./gradlew test --tests 'bouquet.privacy.calculation.*' --tests 'bouquet.ordering.calculation.*'` |
| 全部（整形、検査、頼り方、全テスト、行の割合） | `./gradlew verify --rerun-tasks` |
| 入れ物での通し（U7 の版から上げ下げ、戻す、強制終了） | `docker/test/bouquet-test.sh` |
| 戻す手順の所要時間（手元だけ。GitHub では動かさない） | `BOUQUET_TEST_MEASURE=1 docker/test/bouquet-test.sh` |
| U1 から U8 の測定を全部（`ScaleData` の影響の確かめ） | `./gradlew perfTest -Punit=u1` から `-Punit=u8` を順に |

## 何を足すか

| 場所 | 種類 | 足すもの |
|---|---|---|
| `src/test` | 小さなテスト | 計算 11 クラス（`RetentionCutoff`、`ErasureProgress`、`ErasureRules`、`LedgerLines`、`LedgerRetention`、`ServiceStateRules`、`DailySchedule`、`BackupNames`、`BackupRetention`、`RestoreGuards`、`StatusRules`）、操作の種類、`SafeLocation` の `erasure`、`PrivacyMessages` の英語混入の走査、ArchUnit の規則（`logical-components.md` の 4 の 1 から 6）、時計と起動で動く仕事を数え上げるテスト |
| `src/integrationTest` | つないだテスト | `EighthMigrationTest`、期限の消去（区切り、境目、冪等、失敗の差し込み、途中で止める）、求めの手順（P1 から P6、全部かゼロ、`LedgerFaults`）、求めの記録、同時の操作と門と接続（`LeakCheck`）、休止（全入口 503）、`HealthProbe`、`BackupServiceTest`、`RestoreImportTest`、`RestoreRedoTest`、`RuntimeProcessTest`、`PrivacyLogTest`、`endAllSessions`、勧告ロック、命令の接続数、実行の計画、`status` の警告 |
| `src/e2eTest` | ブラウザのテスト | S9 の流れ、止まっている求めの枠、消去済みの表示（C4、S6、S7、S9、S11）、休止中の画面。axe、幅 360、768、1,280、キーボードだけ |
| `src/perfTest` | 速さの測定 | S9 の小窓、消す求め（標準と受注の多い得意先）、期限の消去の区切り（250、500、1,000）、5 年分、1 日 1 回の処理、控えの作成、古い控えの消去、休止の判定、消去済みの表示、`status`、`endAllSessions`、戻す手順、通しの負荷と接続の予算 |
| `docker/test/bouquet-test.sh` | 入れ物での確かめ | U7 の版（`514fba7`）から U8 への上げ、控え、消す、1 日 1 回、`status` の警告、戻す、強制終了、休止、`rollback`、完全に戻す、上げ直す、U8 より前の控えを戻す、外向きの通信を止める、待ち受けの口。16 手順。U7 の節も `514fba7` に固定する |

## 期待する範囲

- 全体の行の通過は 80% 以上。計算の部分はパッケージごと（`stockplanning`、`purchasing`、`ordering`、`accounts`、`privacy`）に 95% 以上、さらに U8 の計算のクラス 11 のクラス単位の規則（`$*` を含む）が 95% 以上。これらは全体の `./gradlew verify` で Build and Test が確かめる。U8 だけの命令では確かめない。
- `calculationTargetsExist` が、規則の対象のクラスの存在を毎回確かめる。クラス名は、クラスを作る手順と同じ変更で `calculationClasses` に足す。`bouquet.privacy.calculation` は最初のクラスを作る変更と同じ変更で `calculationPackages` に足す。
- 目標は、通すために緩めない。既存のテストの期待値で直すのは、移行の適用件数（6、5、4、3、2、1 を 7、6、5、4、3、2 に）と、`DatabaseSchemaTest` の表の数（23 から 24）だけで、理由を記録する。
- **赤の観察**: すべての手順で、先に書いたテストが落ちるのを見て、失敗した出力を `tdd-evidence.md` に残す。先に通ってしまうテストは、製品のコードを一時的に壊して落ちるのを見せる。観察できなかったテストは一覧にして理由を書く（0 件が目標）。

## 境目と確かめる観点

- 期限の日: 出荷から 1 年の日は読め、1 年と 1 日が過ぎた日の処理で消える。取り消しと出荷できずは届け日から数える。出荷前（受付済み、結束済み）も届け日から 1 年と 1 日。2 月 29 日の出荷は翌年の 2 月 28 日が期限の日。日本時間の 23:59:59 と 0:00:00（UTC の 14:59:59 と 15:00:00）。入れ物の時刻帯を UTC と日本時間の両方にして結果が同じ。処理の途中で 0 時をまたいでも区切りどうしで期限が変わらない。
- 1 日 1 回の処理: 2:00 の前後、動かなかった日の追い付き、失敗した日の同じ日の自動のやり直しがないこと、休止の間は行わず後で追い付くこと、同時に 2 つ動かないこと（別のプロセスを含む）。
- 控えの日数: 30 日と 31 日。12 月 1 日の控えは 12 月 31 日に消え、12 月 30 日までは残る。種類を問わない。求めの記録は 31 日で、その求めより前の控えが残る間は消さない。
- 期限の消去の区切り: 1 件、区切りの件数、区切りの件数 + 1、36,500 件（10 番目の区切りで止めて続きが成功する）。前に消した受注の番号を渡しても壊れない。受注の版が進まない。
- 求めの手順: 出荷前の受注の有無、得意先の版の食い違い（`changed-by-other`）、受注が上限を超える（`too-many-orders`）、確定の途中（10 秒まで待ち、待ちきれなければ `suspend-timeout` で得意先は使える状態のまま）、`already-erased`、`in-progress`、`ledger-unavailable`、`interrupted`。
- 全部かゼロ: 消す取引の 6 つの点への失敗の差し込みで、5 つの表（`customer`、その得意先の `shop_order`、`operation_entry`、`order_draft`、`customer_session`）が全行の完全一致で前と同じ。止める場所 P1 から P6 のどれからでも続きが成功し、結果が同じ。
- 求めの記録: 書いた内容が確かに残ってから次に進む、最後の行の壊れは捨てる、途中の壊れは止める、追記の冪等、氏名・メールアドレス・注文番号がない、0700 と 0600、`checking` が書けなければ何も行わない。
- 休止: 印と表の組み合わせ 6 通りの起動の動き、全入口（存在しない経路も）が 503、通すのは `/health/live`、`/health/ready`（`UP suspended`）、`/assets/**` だけ、休止を終える順で止まっても食い違わない、確かめ (a) から (f) を 1 つずつ失敗させると休止が終わらず終了番号が 0 でない、`PhotoMaintenance` が休止の間に写真を消さない。
- 戻す: 断り 6 つと指定 3 つ、戻す前の写しを取り直さない、取り込みの途中と消し直しの途中で止めたときの続き、U8 より前の控えを戻すと V8 が再び動く、注文番号が戻す前の最大の番号より大きいところから始まる、ログインの状態がすべて終わる、件数と本数が一覧と一致する、U7 の 5 つの確かめ。
- 個人情報が出ないこと: 動作の記録、要求の記録、求めの記録、戻す途中の印、1 日 1 回の処理の記録、控えの一覧、`status` と命令の出力、エラーの文言、控えの名前、`ProcessBuilder` の引数の一覧（パスワードがない）。個人情報を持つ項目の一覧の全項目が、期限と求めのそれぞれで消える。表の列に、一覧にない個人情報らしい列があれば失敗する。

## 同時に動かすテストの基準

- 同じ得意先に 2 人が同時に「消す」（各 100 回）で、1 つだけが進み、後の人は `in-progress` か `already-erased`。
- 違う得意先 10 件を同時に: 同時に進むのは 2 件まで。待ちきれないものは `lock-timeout`（原因 `gate`）で断られ、再試行で成功する。順番待ちと門の待ちが合算で 5 秒。
- 消す取引と、同じ受注の届け日の変更、結束、出荷、期限の消去の区切りを同時に動かして、行き詰まり 0。通常の場合の `lock-timeout` は 0 件。
- 求めの門を 2 席埋めても、共通の門、`StaffReadGate`、`CalendarGate` の席が動かない。
- 命令の JVM の接続が `pg_stat_activity`（`bouquet-command`）で 3 本を超えない。1 日 1 回の処理を 2 つ同時に起動して 1 つだけが動く。
- **後始末の確かめ（U7 で貼り付きがあったため）**: 同時実行のテストの各 `@AfterEach` で、門の使用中が 0、`pg_stat_activity` の接続が基準に戻ることを `LeakCheck` で確かめる。戻らなければ、そのテストを失敗にし、次のテストへ貼り付きを持ち越さない。
- 順のテストは、得意先、受注（注文番号の順）の初回の押さえだけを数える。

## 作り物の使い方

- 本物の PostgreSQL、本物のファイル、本物の外の命令を使う。データベースの代わりの作り物は使わない。
- 時計は固定して渡す。外へ送る部品は使わない。
- 失敗の差し込み（`FailingStore`、`LedgerFaults`、`KillPoint`）は**テストの側だけ**に置き、製品の jar に入れない（ArchUnit か jar の中身の確かめで 0 件）。本物のプロセスの強制終了は `docker/test/bouquet-test.sh` の `docker compose kill -s KILL` で行い、印の `stage` が出るのを 1 秒ごとに読み（30 秒で諦めて失敗）、時間で狙わない。
- 規模のデータ（`ScaleData`）は Git に置かず、測定のたびに作る。操作の記録 約 300,000 行、求めの記録 1,000 件（実コードの `LedgerFiles` で作る）、控え 40 個、期限が過ぎた受注 36,500 件、5 年分。作った直後に `check-orders` がずれ 0。`ScaleData` の `ledger/` と `backups/` は一時のディレクトリ。

## 速さの測定のきまり

- 目標: S9 の小窓 95% 2 秒（NFR1.47）、消す求め 95% 2 秒と 1 回の書き込み 95% 0.05 秒（手順 1 の測定の結果で見直した値。NFR1.48）、受注 1,000 件の消す取引 95% 3 秒・最大 5 秒（NFR1.49）、期限の消去の区切りの取引 95% 1.5 秒・最大 3 秒（NFR1.50）、5 年分で対象がない日 95% 0.1 秒・100 件の日 95% 1 秒（NFR1.51）、通しの負荷で NFR 1.31 から NFR 1.46 の目標内・区切りの待たせる長さ最大 3 秒・`lock-timeout` 0 件・接続の使用中の最大 18 本以内・接続待ち 95% 0.5 秒（NFR1.52）、控えの作成 目標 5 分・上限 10 分（NFR1.53）、古い控えと求めの記録の走査（NFR1.54）、戻す手順 受注 36,500 件で 1 時間以内（目標 30 分。NFR1.55）、休止の判定 1 ミリ秒・休止中の画面 95% 0.5 秒（NFR1.56）、1 日 1 回の処理 通常 20 分・たまった日 60 分（NFR1.57）、消去済みの表示は U5 から U7 のまま（NFR1.58）、`status` 3 秒（使えないとき 5 秒）と `endAllSessions` 2 秒（NFR1.59）。
- 各測定は 3 回以上動かし、各回の値と平均（負荷は平均）を `tdd-evidence.md` に記録する。**各測定の前に、`uptime` の負荷平均、動いている入れ物の数、空きメモリを記録する**（1 分の負荷平均がコア数の半分を超えていれば、待つか測り直す。U7 では測定時の負荷平均が記録されなかった）。目標を 3 回すべてで満たしたときだけ `[x]` にする。満たせなければ、未達の値を記録し、直して測り直すか、本人に相談する。基準を変えて通さない。
- `perfTest` と戻す手順の測定は GitHub では動かさない。この PC で単位の終わりに一度動かす。`ScaleData` を変えたので、U1 から U8 の `perfTest` を全部動かして前の値と比べる。
- 見積もりを書いた値と実測を並べて記録し、違えば設計の文書の「未測定の見積もり」を実測で書き換える。

## 入れ物での確かめ

`docker/test/bouquet-test.sh` は U7 のコミット `514fba7` を `git archive` で取り出し、捨てる場所で 16 手順を動かす（U7 の節も `514fba7` に固定する）。この PC で動いている仕組みとデータ、PC の `ledger/` と `backups/` には触らない。パスワード（`DB_BACKUP_PASSWORD` を含む）、合言葉、Cookie の値を出力に出さない。外向きの通信を止めた状態（`docker/test/compose.isolated.yaml`）で、`backup`、`daily`、`restore` が動くことを確かめる。`container` の走りの時間は、閾値 12 分（仮）で記録する。

## 実際の動かし方（手順 36 から 41 の実測で確かめたもの）

- 測定: `./gradlew perfTest --tests 'bouquet.performance.PrivacyErasurePerformance'`（S9、求め）、`PrivacyRetentionPerformance`（期限の消去）、`PrivacyBackupPerformance`（控え、状態）、`PrivacyRestorePerformance`（`pg_restore` の段）、`BundlingLoadPerformance`（クラス全体。`wholeLoadWithPrivacy` が U8 の仕事を重ねた通しの負荷。U7 の試験を先に動かさないと標本の数の確かめが足りない）。結果は `build/reports/performance/u8-*.md`。
- 全体: `./gradlew verify --rerun-tasks`（単体、統合、画面。この PC で約 19 分）と `docker/test/bouquet-test.sh`（約 2 時間。動かしている間は `bouquet-test.sh`、`src`、`docker/`、`bouquet`、`compose.yaml`、`Dockerfile` を変えない）。
- 実測の結果と GAP は `tdd-evidence.md` と `code-summary.md` にある。

## 計画の外のこと

公開前の見直し（控えの暗号化、外への複写、役割の限定、HTTPS、回数の制限）、戻す手順の画面からの実行、U7 のコードの変更のテストは含めない。
