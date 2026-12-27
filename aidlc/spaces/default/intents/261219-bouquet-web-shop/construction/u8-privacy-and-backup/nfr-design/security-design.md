# U8 の安全の設計

もと: `security-requirements.md`、`tech-stack-decisions.md`（TD-10 と「確認の問い 4 件の扱い」）、`functional-spec.md`、`rules.md`（BR45.1 から BR52.4。D5、D12、D23、D24）、`contract-summary.md`（K2、K3、K8、K9）、U5 から U7 の `nfr-design/security-design.md`、U1 から U7 の実コード（`StaffWebConfiguration`、`StaffGateFilter`、`CustomerSearchController`、`Confirmation`、`web.SafeLocation`、`web.EntryFilter`、V1 と V5 の権限、`docker/db/01-create-app-user.sh`、`compose.yaml`、`bouquet`）。

表記について: U1 から U7 の NFR と BR を引くときは、「NFR 3.22」「BR 35.2」のように空白を入れる（U8 自身の ID と区別し、センサーが上流の引用を孤立 ID と判定しないため。U7 と同じ形式）。

U8 の入口は、すべて社内の担当者の鎖（`staffSecurity`）の下の S9（`/customers`）に足す。得意先の入口（`/shop/**`）には、休止中の画面（503）のほか、何も足さない。S9 の消す操作は、既存の確かめの画面（`Confirmation`。`dialog.js` が小窓にする）の作りで足す。**U8 は、これまでの単位と性質が違う**（security-requirements.md の冒頭）: 元に戻せない操作、個人情報を含むファイル、仕組み全体を止める入口と全データを入れ替える命令。

## 1 入口の分け方（NFR3.44、NFR3.46）

| 項目 | 設計 |
|---|---|
| 鎖 | `staffSecurity`（`/shop/**` 以外のすべて）。U8 の経路は、すべて `/customers` の下。社内のログインの関門が、ログインのない要求を断る。`customerSecurity`（`/shop/**`）は、U8 の経路を知らない。得意先のログインの値は、`/customers/**` で知らない値として拒まれる（U5 の NFR 3.22 の取り違えのテストに、U8 の入口を足す） |
| 担当者の確かめ | `PrivacyProtection` の 4 つの入口（`previewErasure`、`requestErasure`、`listStalledRequests`、`resumeErasureOfCustomer`）は、最初に `Accounts.identifyStaff(actor)` を呼び、使える担当者でなければ `Refusal.NOT_LOGGED_IN` で断る（BR46.1）。取引の前に呼ぶ。決まった `Actor` を、操作の記録（`customer.erasure-completed`、`customer.erasure-declined`）の担当者に使う。画面と要求に、担当者の番号の欄はない |
| 役割 | 使える担当者なら、管理者かどうかにかかわらず使える（D5。U5 から U7 と同じ仮置き）。役割の判定は、`PrivacyProtection` の 1 つの関数 `requireStaff(actor)` に集め、管理者に限る場合に 1 か所で変えられる作りにする（公開前の見直しの (3)。13） |
| 専用の入口 | `resumeStalledRequests`、`runDaily`、`runRetention`、`redoAfterRestore`、`suspendService`、`resumeService`、`endAllSessions`、`anonymizeOrders`、`anonymizeEntries`、`anonymizeCustomer`（K9 の `suspendCustomer`、`resumeCustomer` は契約のとおり）は、**要求の道を持たない**。呼べるのは、下の ArchUnit の規則が許す呼び元だけ |
| 手元の命令 | `backup`、`restore-import`、`restore-redo`、`daily`、`status` は、`./bouquet` が起動する jar の命令（`CommandLine` の命令の表と、`StatusMain`）。画面の受け付けを始めない形（`WebApplicationType.NONE`）で動き、**画面の入口にならない**。動かす人は、この PC の持ち主で、`.env` を読める人（NFR 6.1 と同じ前提） |

U8 の経路（すべて `staffSecurity` の下）:

| 経路 | 方法 | 内容 | 変えるか |
|---|---|---|---|
| `/customers` | GET | S9 の一覧。止まっている求めの枠（`listStalledRequests`）を足す | 変えない |
| `/customers/{customerId}/erasure` | GET | 「個人情報を消す」の確かめの画面（`previewErasure`。消えるもの、残るもの、元に戻せないこと、出荷前の受注の一覧）。`dialog.js` が小窓にする | 変えない |
| `/customers/{customerId}/erasure` | POST | 「消す」の確定（`version`、`_csrf`。`requestErasure`） | 変える |
| `/customers/{customerId}/erasure/resume` | POST | 「もう一度行う」（`_csrf`。`resumeErasureOfCustomer`。版は要らない） | 変える |

### 1.1 呼び元の制限（ArchUnit。`ArchitectureTest` に足す。NFR3.46）

1. `privacy` のパッケージの外へ公開する型と入口は、`PrivacyProtection` の 4 つの入口（上の表）と、その結果の型（`ErasurePreview`、`ErasureOutcome`、`StalledErasureRow`）だけ。`privacy` の中のほかのクラスは、パッケージの外から見えない。
2. `PrivacyProtection` の専用の入口（`resumeStalledRequests`、`runRetention`、`runDaily`、`redoAfterRestore`）は、`privacy` の中、`cli`（手元の命令）、起動のときの追い付き（`privacy` の中の `DailyRunner`）からだけ呼べる。`staffweb`、`customerweb`、`web` のクラスは、これらを呼ばない。
3. `Accounts.suspendService`、`resumeService`、`endAllSessions` は、`privacy` だけが呼べる。K8 の `anonymizeOrders`、K3 の `anonymizeEntries`、K9 の `anonymizeCustomer`、`suspendCustomer`、`resumeCustomer` も、`privacy` だけが呼べる（契約が決めた呼び元。U5 の `purgeExpiredDrafts` などは `privacy` と U5 自身の掃除（`SweepThrottle`）から）。
4. 要求の道の一覧（`RequestMappingHandlerMapping` の全登録）を数え上げ、専用の入口の名前も、同じ働きの道も 1 つもないことを確かめるテスト（NFR3.46 の (1)）。一覧は自動で作る（新しい入口の足し忘れを検出する。13 の「休止を迂回する道」）。
5. `cli` の命令の起動の形のテスト: U8 の命令が `WebApplicationType.NONE` で動くこと（待ち受けを始めないこと）。

## 2 読み取りは GET、変更は合言葉つきの POST（NFR3.45）

| 項目 | 設計 |
|---|---|
| 読み取り | 確かめの画面（`GET .../erasure`）と S9 の一覧は、何も変えない。個人情報（氏名、届け先。確かめの画面は得意先の氏名を示す）を持つので、`Cache-Control: no-store`、`Referrer-Policy: no-referrer`（社内の鎖の応答に `EntryFilter` がすでに付けている。U5 から U7 のまま。ログアウトの後の「戻る」で表示されないことを、ブラウザのテストで確かめる）。要求の場所（URL）に、氏名とメールアドレスを入れない（得意先の番号だけ。経路の中） |
| 変更 | 「消す」と「もう一度行う」は POST で、社内の鎖の合言葉（`CookieCsrfTokenRepository`。隠しの項目 `_csrf`。U1 の NFR 3.3）がなければ、違う合言葉でも断る。**GET では行えない**。Thymeleaf の `th:action` が隠しの項目を入れる。得意先の番号は経路の中、版は隠しの項目 `version`。担当者の番号は送らない |
| 二重の送信 | 成功（`completed`、`already-erased`）は PRG（`/customers?erasure=completed`）。再読み込みで再送信されない。失敗の画面（`in-progress`、`changed-by-other`、`interrupted`、`declined`）は、リダイレクトせずに同じ応答で返す（選んだ内容を残す）。再送信は、求めの順番待ち（reliability-design.md の 2.1）と、終わった求めの扱い（`already-erased` を返す。BR46.5）で、1 つの求めだけが進む |
| 状態番号 | 結果と拒みの区別は U7 と同じ。`declined`（出荷前の受注があるため消していない）は結果として 200 で示す（残っている受注の注文番号と状態を示す）。`changed-by-other` と `in-progress` は 409、`not-found` は 404、`invalid-input`（受注が 1,000 件を超える。performance-design.md の 3.2）は 400、`lock-timeout` と `interrupted` は 503。休止中の 503 は、関門より前の `ServiceStateFilter` が返す（4） |

## 3 入力の確かめ（NFR3.49）

確かめは、`privacy/calculation` の純粋な部品（`ErasureRules`。保存、画面、時計を知らない）に 1 つにまとめ、画面の確かめと受け付ける側が同じ部品を使う（U5 の NFR 3.24 と同じ作り）。

| 入力 | 確かめ | 違うとき |
|---|---|---|
| 得意先の番号（経路） | Accounts が決める形（16 バイトの無作為の値の 16 進数 32 文字。`[0-9a-f]{32}`）。形が違う、または存在しない番号は、同じ答え（`not-found`。「見つかりません」の画面）で、時間の差を作らない | `not-found` |
| 版（`version`） | 1 以上の整数（1 から 9 桁）。画面が見せた得意先の版と、受け付ける側が読んだ今の版を比べる（順番待ちの後。BR46.2）。違えば `changed-by-other` | `invalid-input`（形）、`changed-by-other`（版） |
| 受注の件数 | 1,000 件以下（`ErasureLimits.MAX_ORDERS`。取引の前に数える） | `invalid-input`（原因 `too-many-orders`）。ledger を書かない |
| 出荷前の受注 | 画面の確かめを信じず、受け付けた後にもう一度確かめる（BR46.2 の手順 5）。確かめは、得意先を使えない状態にした**後** | `declined` |
| 入力の渡し方 | `JdbcClient` の別の値（`?` の位置引数、配列）。文字列をつないで文を作らない（U1 の NFR 3.4） | — |

### 3.1 要求の場所に残す名前（`SafeLocation`）

実コードの `web.SafeLocation` は、許可した名前と値の形の一覧（`KEPT`）に合うものだけを残す。U8 が足す名前:

| 名前 | 使う場所 | 値の形 | 扱い |
|---|---|---|---|
| `erasure` | 「消す」の成功の後のリダイレクト先（完了の案内） | `[a-z-]{1,20}`（既存の `WORD`。`completed`、`already-erased`） | **残す** |
| `version` | 隠しの項目だけ（POST の本文） | 既存 | 問い合わせには載せない（U6、U7 と同じ） |

氏名、メールアドレス、届け先、メッセージは、U8 の要求の名前に出ない（確かめの画面は表示するだけで、入力として受けない）。「`@RequestParam` の名前を機械で洗い出すテスト」に、`erasure` を足す。ほかの名前を足したら、そのテストが落ちる。

## 4 休止の守り（NFR3.47、NFR3.54）

| 項目 | 設計 |
|---|---|
| 判定の場所 | `ServiceStateFilter`（`web`。順序 -200。`SecurityProperties.DEFAULT_FILTER_ORDER` の -100 より前）の 1 か所。社内の鎖と得意先の鎖の**どちらよりも前**なので、ログインの確かめ（保存場所を読む）より前に断る。画面ごとに足さない（足し忘れの防止） |
| 通すもの | `/health/live`、`/health/ready`（動いているかの確かめ）、`/assets/**`（公開の静的な資源。個人情報も保存場所の読み取りもない）。休止中の画面は、このフィルターが直接返す |
| 断り方 | 取得でも変更でも、状態番号 503、`Retry-After: 300`（設計者の仮置き）、`Cache-Control: no-store`。得意先（経路が `/shop` の下）には「ただいま休止しています。しばらくしてから、もう一度お試しください。」、社内には「ただいま休止しています。管理者に連絡してください。」を示し、**理由（控えから戻した後の消し直し）を出さない**（D23）。ログインの誤りの文言と取り違えない（休止の文言は別）。個人情報の存在を示さない |
| 休止中の書き込み | `restoring` の旗の間は、保存場所に書かない（BR48.2）。旗は、起動のとき、印（`ledger/restore-marker.json`）を先に見て決める（reliability-design.md の 4）。保存場所の読み取りが要らない作りなので、取り込みの最中（表がない）でも断れる |
| 迂回の防止 | 休止の判定を共通の入口の 1 か所に置く。全入口を呼ぶテスト（NFR3.47 の確かめ方）は、`RequestMappingHandlerMapping` の登録の一覧から**自動で作る**ので、新しい単位が入口を足しても、テストの一覧に足し忘れて検出できない、という状態にならない。未登録の経路（存在しない経路）も 503 になることを確かめる（フィルターが経路の存在を問わない） |
| 休止を勝手に終えない（NFR3.54） | 休止を終える（`resumeService`）のは `PrivacyProtection` だけで、確かめ (a) から (f) がすべて成功した後（NFR7.50）。印がある間は、`ServiceState` が「休止していない」に見えても休止のまま（印を先に見る。D11）。印を消せるのは、`redoAfterRestore` の最後の段だけ（`RestoreMarkerStore.clear` の呼び元を ArchUnit で制限する） |

## 5 消去済みの個人情報が出ない（NFR3.48）

| 項目 | 設計 |
|---|---|
| 表示 | C4、S6、S7、S9、S11 は、消去済みの値（`anonymized_at` がある行）に、`th:text` で固定の文言（「個人情報は消去済みです」「個人情報は消されています。」）を示す。元の値は、行にない（列が空）。氏名の列が空の行は、氏名での探し方に当たらない。注文番号では見つかる（BR51.2） |
| 得意先どうし | ほかの得意先の受注を見られない（U5 の NFR 3.1 から NFR 3.6 のテストに、消した得意先の番号を足す）。同じメールアドレスで新しく登録した得意先は、新しい番号になり、消した得意先の受注が新しい履歴に出ない（`searchOrders` は呼んだ得意先の番号で絞る） |
| 消した得意先のログイン | 氏名、メールアドレス、パスワードの情報が空なので、メールアドレスで探しても見つからない。ログインの失敗の答えと時間は、存在しないメールアドレスと同じ形（U5 の `LOGIN_FAILED`。消去済みかを区別させない） |
| テスト | 消した後、各画面と検索で、元の氏名、メールアドレス、届け先、贈り主、メッセージを探して、見つからない。消した得意先の番号でのログインの試みの答えが、存在しないメールアドレスと同じ形であること |

## 6 手元の命令の入力（NFR3.50、NFR3.53）

| 項目 | 設計 |
|---|---|
| 控えの名前 | `BackupNames`（`privacy/calculation`。純粋）が、**決まった形**だけを受け付ける: `bouquet-[0-9]{8}-[0-9]{6}(-[0-9]{1,2})?\.dump`。パスの区切り（`/`、`..`）、空白、改行、非常に長い文字列（128 文字を超える）は、形の確かめの前に拒む。受け付けた名前は、`backups/` の中の 1 つのファイルに解決する: `backupsDir.toRealPath().resolve(name)` を求め、**実際のパス（シンボリックリンクをたどった先）が `backups/` の実際のパスの下にあること**、**ファイル自身がシンボリックリンクでないこと**（`NOFOLLOW_LINKS`）を確かめる |
| 指定 | `--allow-old-backup`、`--without-erasure-records`、`--skip-safety-copy`、`--force`、`--continue`、`--kind <種類>`（`daily`、`upgrade`、`manual`、`before-restore` のどれか。内部の命令だけが使う）の**決まった名前だけ**を受け付ける。知らない指定、同じ指定の重なり、値の形が違うものは、使い方の案内を出して終わる（終了番号 2。`CommandLine` の `WRONG_USAGE`） |
| 外の命令 | `pg_dump`、`pg_restore`、`pg_isready` は、Java の `ProcessBuilder` に**引数の並び**で渡し、シェルを通さない（文字列をつないで命令を作らない）。値の確かめを終えた引数だけを渡す。呼び出しの形（`ProcessBuilder` の第 1 引数が実行ファイルの絶対のパス、引数の並びが固定の部分と確かめを終えた名前だけ）を確かめるテスト。`./bouquet`（シェル）も、名前を 1 つの引数として渡す（`eval` や文字列の組み立てを使わない。`"$name"`）。形の確かめは、シェルと Java の両方で行う（二重） |
| 危険を認める指定（NFR3.53） | `--allow-old-backup`、`--without-erasure-records`、`--skip-safety-copy` は、既定で断る（D15、D16）。指定したとき、命令が、何を認めたかを画面に示し、戻す途中の印（`ledgerMissingAccepted` ほか）と、操作の記録（K3 の `system.restored`。個人情報を含まず、認めた指定の名前だけ）に残す。指定を省略した形に既定の値を持たせない（`RestoreOptions` の項目はすべて `false` から始め、指定で `true` にするだけ）。担当者の画面からは行わない（D24。画面にこれらの入口がないことを、1.1 の 4 で確かめる） |
| テスト | 名前に `../`、絶対のパス、シンボリックリンク、`;`、`$()`、改行、非常に長い文字列を入れて、すべて拒まれ、何も起こらない。外の命令の起動が引数の並びで行われること |

## 7 使い手の権限（NFR3.51）

V8 の変更（reliability-design.md の 10）で、権限を次のとおりに**最小**で与える。表の持ち主（`bouquet_owner`）が動かし、何度行っても同じ結果になる形にする（`IF NOT EXISTS`、`GRANT` は重ねて行える）。

| 使い手 | 与える権限 | 与えない権限 |
|---|---|---|
| `bouquet_backup`（新しい。控えを作る） | `LOGIN`、接続数の上限 3、`pg_read_all_data` のメンバー、`CONNECT`（保存場所。`01-create-app-user.sh` が `PUBLIC` から外しているため、明示して与える） | 書き込み、表の作成、ほかの使い手の変更、`CREATEROLE`、`CREATEDB`、継承する管理権限 |
| `bouquet_app`（仕組みの使い手） | `service_state` に `SELECT`、`UPDATE`（作成、削除、表の削除は不可）。**操作の記録の `operation_entry` に、列の権限 `UPDATE (personal_content, anonymized_at)`**（下の設計の指摘）。受注、得意先、下書き、ログインの状態の既存の権限（V1、V5）は変えない | `operation_entry` の `content` ほかの列の更新（追記だけを保つ。BR 7.2）、`service_state` の削除 |
| `bouquet_owner`（表の持ち主） | これまでどおり。戻す手順（`pg_restore`、`pg_terminate_backend`、`migrate`）、`upgrade` の写し、戻す前の写しに使う。仕組みが動いている間は使わない | — |

**設計の指摘（要件の見落とし。traceability.json の deviations）**: 要件（NFR3.51 の (2)）は、`bouquet_app` に足す権限を `service_state` の読み取りと更新だけとした。しかし実コードの V1 は、`operation_entry` に `bouquet_app` へ `SELECT, INSERT` だけを与えている（足すことと見ることだけ。BR 7.2）。K3 の `anonymizeEntries`（期限の消去と求めの消去が呼ぶ。BR45.2、BR46.3）は、`personal_content` と `anonymized_at` を更新する。そのままでは、期限の消去も求めの消去も、権限の不足で失敗する。V8 で、**列の権限**（`GRANT UPDATE (personal_content, anonymized_at) ON operation_entry TO bouquet_app`）を足す。表全体の `UPDATE` は与えず、`content`、日時、担当者、種類、対象は、仕組みから書き換えられないまま（追記だけの決めを、個人情報の列だけ緩める）。「`bouquet_app` が `content` を更新できない」テストを足す。

パスワード（`bouquet_backup` のもの）の扱い:

| 項目 | 設計 |
|---|---|
| 置き場所 | `.env`（持ち主だけが読める。0600）の `DB_BACKUP_PASSWORD`。`./bouquet setup` が作り（`new_password` と同じ作り: 24 バイトの乱数の 16 進数 48 文字）、`./bouquet upgrade` が、なければ足す（今の `.env` に `DB_BACKUP_PASSWORD` がない環境のため。足すだけで、ほかの値は変えない）。移行のファイルにも Git にも書かない |
| 保存場所への設定 | V8 は、使い手を作る（`LOGIN`、パスワードなし。パスワードがない間は、ログインできない）。パスワードの設定は、Flyway の**変更の後の処理**（`afterMigrate.sql`。今ある `GRANT SELECT ON flyway_schema_history` と同じ場所。表の変更が終わるたびに動く）が、Flyway の置き換えの値（`DatabaseMigration` が環境の `DB_BACKUP_PASSWORD` から渡す）で、毎回同じ結果になる形で行う（`ALTER ROLE ... PASSWORD`）。値は、`[0-9a-f]{48}` の形であることを渡す前に確かめ、形が違えば、設定せずに移行を失敗にする。保存場所の記録は、文を残さない設定（`log_min_error_statement=panic`。`compose.yaml`）なので、パスワードが記録に残らない |
| 渡し方 | `pg_dump` には、**環境の値**（`PGPASSWORD`）で渡し、引数に入れない（引数は、ほかの使い手から見える。NFR4.16）。直接の接続（`DriverManager`）の設定値は、メモリの中だけ。動作の記録、エラー、`status` に出さない |

## 8 ファイルの権限と置き場所（NFR3.52）

| 項目 | 設計 |
|---|---|
| ディレクトリ | `backups/`、`ledger/`、`ledger/erasure/` は 0700（持ち主だけ）。**ホストの側のディレクトリは、`./bouquet` が `umask 077` で作る**（今の `back_up` と同じ。`mkdir -p backups ledger/erasure`）。仕組みの入れ物の使い手（`APP_UID`）が持ち主になる |
| ファイル | 控え（`.dump`）、一覧（`.json`）、求めの記録（`.jsonl`）、印、1 日 1 回の処理の記録は 0600。**入れ物の中の umask は 022 なので、Java が作るときに、権限を明示する**（`Files.createFile(path, asFileAttribute(rw-------))`。`pg_dump` が書く控えは、書き始める前に、空のファイルを 0600 で作ってから `--file` に渡す。`pg_dump` は既存のファイルを開き直すだけで、権限を変えない）。一時のファイル（`.tmp`、`.partial`）も同じ |
| 入れ物への足し方 | `compose.yaml`: `app` に `./backups:/app/backups` と `./ledger:/app/ledger` を足す（書ける）。`db` と `migrate` には足さない。手で行う命令は、使うときだけ起動する 3 つの役目（`ops`、`restore`、`redo`。`profiles: [ops]` で、`up` では起動しない）に足す: `ops`（`backup`、`daily`、`status`。仕組みの使い手と `bouquet_backup`。`backups` と `ledger` を書ける）、`restore`（`restore-import`。持ち主の使い手。`backups` と `ledger` を書ける。**動かす間だけ付く**。要件が NFR Design に残した「`migrate` の `backups/`」は、`migrate` には足さず、この役目に分けて解く）、`redo`（`restore-redo`。仕組みの使い手。`ledger` だけを書ける。`backups` は付けない）。最小の権限（`read_only: true`、`cap_drop: ALL`、`no-new-privileges`）と `tmpfs` は、`x-app` と同じ |
| Git と入れ物 | `.gitignore` に `ledger/` を足す（今の `backups/` と同じ）。`.dockerignore` は許したものだけを渡す形（`*` から始める）なので、`backups/` と `ledger/` は入れ物の材料に入らない（変えない） |
| 外へ写さない | ほかのディスクや外のサービスへ自動で写さない（NFR6.8）。ネットワークの共有にしない |
| 広がった権限 | `status` が、`backups/` と `ledger/` の権限が 0700 と 0600 より広いとき警告する（「`backups/` か `ledger/` の権限が広すぎます。」）。**測るもの**: Docker Desktop の共有ディレクトリ（macOS）で、入れ物の中の権限の報告が実際の権限を表すか。表さないときは、ホストの側のディレクトリ（0700。`./bouquet` が作る）が守りの本体で、`status` の警告は、ホストの側の権限を `./bouquet`（シェル。`stat`）が確かめる形に替える。これを Code Generation の最初の測定の項目に足す（reliability-design.md の 3.5 と同じ時に測る） |

## 9 記録に出さないもの（NFR4.15、NFR4.16）

| 項目 | 設計 |
|---|---|
| 出してよいもの | 得意先の番号、求めの番号、日付、進み具合、件数、時間、種類、理由の種類、控えの名前（日付と時刻だけ）、段の名前 |
| 出さないもの | 氏名、メールアドレス、住所、電話番号、メッセージ、パスワードの情報、仮のパスワード、**注文番号**（求めの記録にも、U8 の動作の記録にも出さない。件数だけ）、担当者の氏名 |
| 動作の記録 | 出来事ごとの許す項目の一覧だけ（observability-design.md の 1）。個人情報を入れる場所を作らない。値は、改行と制御文字を取り除く（入るのは番号、日付、種類だけ） |
| 外の命令のエラー | `pg_dump` と `pg_restore` の標準エラーは、そのまま記録に出さない（値を含み得る）。**読み取りは最大 4 KB だけ**、メモリの中で**種類**（`no-space`、`permission-denied`、`connection-failed`、`timeout`、`unreadable`、`other`）に分け、種類と終了の番号だけを残す。読んだ文は捨てる。標準出力は読み捨てる |
| 求めの記録 | 得意先の番号、求めの番号、日付、進み具合、書いた日時だけ。注文番号と担当者の名前を持たない（BR47.1） |
| 控えの一覧、`status`、命令の出力 | 個人情報なし。控えの名前は日付と時刻（日本時間）だけ |
| 確かめ | 既知の個人情報の文字列（氏名、メールアドレス、住所、電話番号、メッセージ、パスワード、仮のパスワード、注文番号）を入れた得意先で、U8 の流れ（求めの全部の進み方、期限の消去、控えの作成、戻す、休止、各失敗の経路）をすべて動かし、`logs/`、`ledger/`、`backups/` の一覧、命令の標準出力と標準エラー、要求の記録を走査して、1 件も見つからないテスト（`PrivacyLogTest`）。消した後の、受注の 5 つと得意先の 3 つが空であることの確かめ（BR52.1 の一覧のすべての項目） |
| パスワード | 4 の入力と 7 の渡し方（環境の値）。命令の引数の一覧に、パスワードがないこと（`ProcessBuilder` の引数の走査）。ソースの走査（NFR4.16） |

## 10 控えが個人情報を含むことを人に伝える（NFR4.17）

控えの暗号化は、この版では作らない（設計者の仮置き。確認の問い 3 の暫定）。S9 の小窓には、控えの扱いを足さない。`docs/operations.md` に、次を書く（Code Generation。レビューで確かめる）:

1. 控えは得意先の個人情報（氏名、メールアドレス、パスワードの情報、届け先、贈り主、メッセージ）を含み、この PC の持ち主だけが読めること。
2. 個人情報を消した後も、**その前に取った控えには、最長 30 日、残る**こと。
3. 控えから戻した後は、期限の消去と求めの消し直しがされること（BR49.4）。
4. 外へ写した控えは、写した人が 30 日で消すこと（BR49.2）。仕組みは確かめられない。
5. ディスク全体の暗号化（Mac の FileVault）を、この PC の前提とすること。

## 11 ログインの状態（NFR5.13）

- 戻した後（`redoAfterRestore` の最初）に、`Accounts.endAllSessions`（社内と得意先のログインの状態を 1 つの取引で消し、件数を返す。何度行っても同じ）を呼ぶ。休止の間は新しいログインを受け付けない（4）ので、消した後にログインの状態が作られない。
- 消した後、同じログインの状態での操作は、ログインの画面へ（U1 と U5 の期限切れの扱い）。NFR 5 の時間切れ（得意先 60 分、社内 8 時間）は変えない。入力の途中の内容（`order_draft`）は、控えの時点のものが戻り、期限切れは掃除（BR50.2）で消す。求めを受けた得意先の分は、消し直しで消す（BR49.4）。
- テスト: 戻す前に作ったログインの状態（社内と得意先）が戻した後に使えないこと、休止中の新しいログインが断られること、終えた件数が保存場所の数と合うこと。

## 12 外へつながない（NFR6.8）

U8 は、ほかの機器へ開く口、実行時の外への通信を足さない。`compose.yaml` に、新しい公開のポートを足さない（待ち受けは U1 と同じ 1 つ。`127.0.0.1` だけ）。`pg_dump`、`pg_restore` は、入れ物の中から、入れ物どうしの内側のネットワークで `db` へつなぐ（`db` は外へ公開されていない）。**例外**: 仕組みの入れ物を作るとき（`./bouquet upgrade` と `setup`）だけ、PostgreSQL の公式の配布元（PGDG）から、`postgresql-client-18` を取りに行く（Dockerfile の最初の段。取れないときは、`upgrade` が版を上げずに止まる。reliability-design.md の 10.4）。取りに行く先の鍵は、PGDG の署名の鍵を `signed-by` で固定し、版は 18 に固定する。作った後の実行時は、インターネットなしで動く。確かめ: `docker/test` に、入れ物の外向きの通信を止めて、控え、戻す、1 日 1 回の処理が動くテストを足す。

## 13 インターネットに公開する前に見直すこと

NFR6 のとおり、最初の版は手元の PC の中だけで動く。U5 から U7 の見直しの一覧に、次を足す（いずれも最初の版では作らず、公開の条件として残す）。

| 項目 | 内容 |
|---|---|
| 控えの暗号化 | ディスクの暗号化に頼らず、控えのファイル自体を暗号化する（鍵の置き場所と、鍵をなくしたときの戻せなさを決める） |
| 控えの保存先 | 同じ PC の外（別のディスク、別の場所）にも持つ。外へ写した控えを 30 日で消す手順を、仕組みで確かめられる形にする |
| 役割 | 消す操作と戻す命令を、役割で絞る（今は社内の担当者のだれでも。`requireStaff` の 1 か所で変えられる） |
| 休止中の画面 | 通信の暗号化と、再試行の目安（`Retry-After`）の見直し |
| 求めの記録の置き場所 | 保存場所の外の、改ざんを検知できる形（署名つきの追記）にする |
| 個人情報の閲覧の記録（R-07） | S9 の確かめの画面は、得意先の氏名を示す。どの担当者がいつ見たかの記録は、最初の版は残さない（U7 の出荷の区切りと同じ。公開の前に要否と保存期間を決める） |

## 14 脅威と守り

| 脅威 | 守り |
|---|---|
| ログインしていない人、得意先が、消す操作を呼ぶ | 社内の関門が断る。さらに `PrivacyProtection` の入口が `identifyStaff` を呼ぶ（2 重）。得意先のログインの値は `/customers/**` で拒まれる |
| 別の場所のページから、消す操作を送らせる | 合言葉。違うものを拒む。GET では行えない |
| 古い画面から、状況が変わったのに消す | 得意先の版の確かめ（`changed-by-other`）。出荷前の受注は、受け付けた後にもう一度確かめる |
| 担当者の悪意または誤りで、得意先を消す（元に戻せない） | 1 人ずつ（一括は作らない）。確かめの画面で、やめるが先、消すは後。操作の記録に、担当者、得意先の番号、結果を残す。誤りは、控えから戻して消し直す（30 日以内） |
| 控えのファイルを盗まれる、コピーされる | ディレクトリ 0700、ファイル 0600。外へ自動で送らない。30 日で消す。FileVault を前提にする。暗号化しない（残る限り。公開前の見直し） |
| 求めの記録を消される、書き換えられる | 追記型。壊れた最後の行だけ捨て、途中の壊れは安全な側へ止める（reliability-design.md の 3.3）。戻す手順は、求めの記録が読めないと戻さない |
| 戻す命令の引数で、`backups/` の外のファイルを読ませる、命令を挿し込む | 名前の形と実際のパスの確かめ、引数の並びで外の命令を起動、シェルを通さない |
| 休止中に、休止を迂回して操作する | 共通の入口 1 か所。入口の一覧を自動で作るテスト |
| 控えを作る使い手の資格の盗み取り | 読み取りだけ。パスワードは `.env` のみ。接続は入れ物どうしの内側だけ |
| 古い控え、別の版の控えを戻して、表を壊す、個人情報を復活させる | 版が新しすぎる控えを断る、古すぎる控えを断る、求めの記録がないと断る、戻す前の写しを取る、戻した後に必ず消し直す。指定で認めた場合は、人が責任を持つ |
| 記録の注入（改行を含む文字列） | 値の改行と制御文字を取り除く。入る値は、番号、日付、種類だけ |
| 外の命令の標準エラーから、個人情報が漏れる | 標準エラーを記録に出さず、種類と終了の番号だけを残す |
