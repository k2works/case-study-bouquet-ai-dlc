# U8 の見守りの作り

もと: `nfr-design/observability-design.md`（`observability-design`）、`reliability-design.md`、`performance-design.md`、`scalability-design.md`、`security-design.md`、`logical-components.md`、`infrastructure-specification.md`、`nfr-requirements/observability-requirements.md`、U7 の `monitoring-design.md`。U1 から U7 の見守り（`logs/` を数える、手順書の SQL、ダッシュボードは作らない）をそのまま使い、足すことだけを書く。出来事の名前と欄は `observability-design.md` の 1 のとおり。ここでは、数え方、目安、警報、手順書への足しを決める。

表記について: U1 から U7 の NFR と BR を引くときは、「NFR 7.36」のように空白を入れる（U8 自身の ID（BR45.1 から BR52.4、NFR1.47 から NFR15.10）と区別し、センサーが上流の引用を孤立 ID と判定しないため。U7 と同じ形式）。

**U8 の見守りは、画面の外が中心**である（控え、1 日 1 回の処理、戻す手順、求めの記録）。画面を開かない時間に、控えが作れている、期限の消去が動いている、止まった求めがない、を、人が気づける形にする。**気づく手段は 2 つだけ**: 人が打つ `./bouquet status`（`observability-design` の 4）と、`logs/` の数え方。自動の通知は作らない（外へ送らない。NFR6.8）。このため、**`status` を見る習慣が見守りの本体**になる（手順書に週に 1 回と書く。気づきの経路は、人の判断に挙げる）。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| 控えの成功と間隔（NFR10.37、NFR10.40） | `./bouquet status` の「最後に作れた日時」、`logs/` の `backup.completed`（`kind`、`millis`、`sizeBytes`、`orderCount`、`stockLotCount`）、`backup.failed`（`reason`、`exitCode`）、`daily-run.json` の `lastBackupAt` | 最後の成功から 26 時間以内が通常、**2 日以上で警告**。`millis` が 10 分を超える（出来事の水準で警告。上限）。目標は 5 分以内（NFR1.53） | 控えがないと、PC の故障と誤りから戻せない（NFR9）。作れていないことは、画面に出ない |
| 控えの大きさと合計（NFR2.30） | `status` の「数、合計の大きさ、ディスクの空き」、`backup.completed` の `sizeBytes` | 合計が 5 GB を超える（目安）。**空きが 10 GB 未満で警告**。1 つが 150 MB を超える（見積もりより大きい） | 30 日の決めで合計は一定に保たれる。大きさの見積もり（圧縮 `zstd:1`）が外れたことの兆し。空きの確かめ（直前の控えの 2 倍と 1 GB）が足りなくなる前に気づく |
| 1 日 1 回の処理（NFR10.36、NFR10.40、NFR1.57） | `daily.step-completed`（`step`、`outcome`、`count`、`millis`、`reason`）、`daily.run-completed`（`millis`、`slow`、`mode`）、`daily.run-skipped`（`reason`）、`daily-run.json`、`status` の「最後の始まりと成功の日」 | 最後の始まりから **36 時間以上で警告**。通常の日は 20 分以内（`millis` で数える。警告にはしない）、**60 分を超えたら `slow=true` の警告**（たまった日の基準）。`failed` の段が 1 つでもあれば、段の名前と `reason` を見る | 期限の消去、掃除、控え、古い控えの消去が、すべてこの処理で動く。処理が動いていないことは、画面に出ない |
| 期限の消去（NFR10.36、NFR1.50、NFR1.51） | `retention.chunk-completed`（`chunkNo`、`orderCount`、`entryCount`、`txMillis`、`lockWaitMillis`、`hasNext`）。`status` の「期限が過ぎた受注が残っています。」 | `txMillis` が 1.5 秒を超える（出来事の水準で警告。NFR1.50 の基準は 95% が 1.5 秒以内、最大 3 秒）。`lockWaitMillis` が 3 秒を超える。**処理の後に、期限が過ぎて消していない受注が残っていれば警告** | 区切りの件数（初期値 500。測って決める）の見直しの手がかり。残りは、個人情報の保存期間（BR45.1）の違反に当たる |
| 消す求めの時間（NFR10.35、NFR1.48、NFR1.49） | `privacy.erasure-completed`（`millis`、`suspendWaitMillis`、`queueWaitMillis`、`txMillis`、`orderCount`、`entryCount`、`draftCount`）、`privacy.erasure-step` | 標準の得意先（受注 50 件まで）で `millis` が 2 秒を超えたものは警告（出来事の水準）。`txMillis` が 3 秒を超える（NFR1.49 の基準は 95% が 3 秒以内、最大 5 秒）。`suspendWaitMillis` が 5 秒を超える（確定の途中の待ち） | 取引の長さが、ほかの操作を待たせる長さ（`lock_timeout` 5 秒より短いこと）の確かめ |
| 求めの断り（1 日、理由ごと） | `privacy.erasure-rejected`（`reason`、`cause`、`waitedMillis`）、`privacy.erasure-declined`（`reason`: `unshipped`、`suspend-timeout`。`unshippedCount`） | `lock-timeout`（原因 `gate`、`connection`）が 1 日 3 件未満。`deadlock` は 0 件。`ledger-unavailable` は 0 件。`interrupted` は 0 件が望ましい（出れば止まった求めになる）。`unshipped` は目安なし（業務の結果） | 求めの門（同時 2 件）、接続の残り 2 本、`ledger/` の書き込み、止まった求めの兆し |
| 止まっている求め、壊れた求め（NFR10.39、NFR7.42、NFR7.46） | `status` の「止まっている求め」「壊れた求め」の数、`privacy.erasure-resumed`（`via`、`fromStep`）、`ledger.corrupt-request`、`ledger.torn-tail-dropped` | 止まった求めが **1 時間以上**残る（警告）。壊れた求めが 1 つ以上（警告。自動では進めない）。`torn-tail-dropped` は 1 年に数件までの目安 | 得意先が使えないまま残る、消し忘れ、の兆し。画面（S9）の枠と `status` で見る |
| 求めの記録の書き込み（NFR7.45、NFR7.46） | `ledger.probe-failed`（`reason`）、`privacy.erasure-rejected` の `ledger-unavailable`、`status` の「求めの記録を書けません。」 | 1 件でも警告（起動、1 日 1 回の処理の最初、`status` の 3 か所で確かめる） | 書けないと、求めを始められない。`ledger/` の置き場所（Docker Desktop の共有ディレクトリ）の不具合、権限、満杯の兆し |
| 休止（NFR10.43、NFR7.49） | `service.suspended`（`reason`）、`service.resumed`（`millis`）、`service.refused`（`count`。1 分ごと）、K3 の `system.service-suspended`、`system.service-resumed`、`status` の「休止」 | 休止が **60 分を超える**（目安。戻す手順の見積もりは 6 分から 33 分）。`status` が「印がないまま休止しています。」を示す。休止なのに動いている人がいない時間帯は目安なし | 休止中は、すべての画面が 503 になる。戻す手順が止まっているサイン |
| 戻す手順（NFR10.38、NFR1.55） | `restore.step-completed`（`step`、`millis`、`count`、`ok`、`reason`）、`restore.completed`（`millis`、`redoneOrders`、`redoneCustomers`、`safetyCopy`）、`restore.failed`（`step`、`stage`、`next`）、命令の出力 | 全体が **30 分を超える**（目標。測ってから確定する仮の値）。**60 分を超える**（要件 NFR9。基準を満たさない）。確かめ (a) から (f) の失敗は警告 | 見積もり（約 6 分から約 33 分。段ごと）と実測を並べる材料。60 分を超えれば、控えの形を見直す |
| 接続の数（NFR1.52） | `pg_stat_activity`（`application_name`: `bouquet-main`、`bouquet-health`、`bouquet-daily-lock`、`bouquet-backup`、`bouquet-command`、`bouquet-restore`）。手順書の SQL。通しの負荷で最大を記録 | 通常の最大 29（控えが上限の 3 を使えば 30）、全部を重ねた最悪 33。**`bouquet-command` が 3 本を超える**（命令の JVM が枠 20 本を作っている兆し）、全体が 40 本を超える | `max_connections` 50（使える 47）の余裕。命令の JVM の集まりが `command` に替わったことの確かめ |
| 勧告ロックの重なり（NFR7.48） | `daily.run-skipped`（`reason`: `already-running`、`suspended`、`lock-lost`）、`backup.skipped` | `lock-lost` は 0 件が望ましい（接続が切れた）。`already-running` は、`./bouquet daily` と仕組みの時計が重なったときに出る（ふつう） | プロセスをまたぐ排他が働いているかの確かめ |
| 古い控えと古い求めの記録の消去（NFR9.17、BR47.4） | `backup.cleanup-completed`（`deleted`、`kept`）、`backup.cleanup-failed`（`name`、`reason`）、`ledger.cleanup-failed`、`status` の「控えを消せていません。」 | 失敗が 1 件でもあれば警告。**30 日を過ぎた控えが残っている**（警告）。古い求めの記録の消去は、控えを読めないとき消さない（安全の側） | 個人情報の保存期間（30 日）の守り |
| ファイルの権限（NFR3.52） | `status` の「権限が広すぎます」。手順書の `stat` | `backups/` と `ledger/` が 0700、中のファイルが 0600 より広い | 控えは個人情報を含む。今の `backups/` は 0755 なので、最初の `upgrade` で 0700 に直ることの確かめ |
| 消去済みの表示の速さ（NFR1.58） | 既存の `request` の記録（U1）。測定は `perfTest -Punit=u8`（C4、S6、S7、S11 を 100 回ずつ） | U5 から U7 の目標のまま（NFR 1.24 から NFR 1.46）。休止の旗の読み取りで、通常の画面が 5% を超えて遅くならない | 消去済みの判定は列の値だけ。表示が遅くならないことの確かめ |
| 動いているかの確かめ（NFR10.41） | `/health/ready`、`health.failed` の `probe` | 失敗は、`probe` に `service_state` が出る場合を含む。**休止、控えの失敗、`ledger/` の失敗では、失敗にならない**（入れ物の再起動を誘わない） | U8 は、`HealthProbe` の読み取りに `service_state` を足した。休止は本文 `UP suspended` |
| 入れ物の道具（NFR14.14） | `docker run --rm --entrypoint pg_dump <入れ物> --version`（手順書）。`docker images` の大きさ | 「18」で始まること。保存場所の大きな版と同じ | 道具と保存場所の大きな版が食い違うと、控えと戻すが壊れる |

## Alerts

「Routes to」は、自動の通知ではなく、人が見る場所（`./bouquet status`、`logs/`、手順書）。**警告は、`status` を動かさない限り、画面にも出ない**（気づきの経路。人の判断に挙げる）。

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| 控えを作れていない | `status` の「控えを 2 日以上作れていません。」。`backup.failed` が 2 日続く | 高い | `status`。`logs/` の `backup.failed` の `reason`（`no-space`、`db-unreachable`、`unreadable`、`timeout`、`manifest-failed`、`dump-failed`）に応じて、空き、保存場所の起動、`pg_dump` の版（入れ物の道具）、時間の上限を見る。手で `./bouquet backup` を動かして確かめる |
| 期限が過ぎた個人情報が残っている | `status` の「期限が過ぎた受注が残っています。」 | 高い | `status`、`logs/` の `retention.chunk-completed` と `daily.step-completed`（`step = retention`、`failed`）。1 日 1 回の処理が動いているか（次の行）。`./bouquet daily` で手で行う。個人情報の保存期間（BR45.1）に関わる |
| 1 日 1 回の処理が動いていない | `status` の「1 日 1 回の処理が動いていません。」（最後の始まりから 36 時間以上） | 高い | `status`、`logs/` の `daily.run-skipped`。PC が止まっていたか、休止が続いているか、仕組みが止まっているかを見る。`./bouquet start` で追い付く。手で `./bouquet daily` |
| 止まっている求めがある | `status` の「止まっている求めがあります。」（1 時間以上） | 高い | `status`、S9 の「途中で止まっている消去」の枠、`logs/` の `privacy.erasure-resumed`。「もう一度行う」か `./bouquet daily`（2 分たった求めを続ける）。`checking` は 24 時間を超えると自動では進まない（S9 の人の操作を待つ）。**得意先が使えないまま残る** |
| 壊れた求めがある | `status` の「壊れた求めがあります。」。`ledger.corrupt-request` | 高い | 手順書の「求めの記録」。自動では進めない。**壊れた求めがある間は、`./bouquet restore` が戻さない**（指定で通せない） |
| 求めの記録を書けない | `status` の「求めの記録を書けません。」。`ledger.probe-failed`。`ledger-unavailable` の断り | 高い | `ledger/` の権限、空き、置き場所（共有ディレクトリ）を見る。起動は止まらず、業務の操作は使える。求めの操作だけが断られる |
| 戻す途中で止まっている | `restore.failed`、`status` の休止（`stage` が `restoring` か `redoing`）、`service.suspended` が長く続く | 高い | 命令の出力の「次に行うこと」。`restoring` なら同じ `./bouquet restore <控え>` をもう一度、`redoing` なら `./bouquet restore --continue` か起動し直し。確かめ (a) から (f) のどれが失敗したかを見る |
| 印がないまま休止している | `status` の「印がないまま休止しています。」 | 高い | 手順書。自動では終えない（印だけが消えた、または手で書き換えた）。表の `service_state` と `backups/`、`ledger/` を見て、人が判断する |
| 動いているかの確かめが失敗した | `/health/ready` の失敗。`health.failed` の `probe` | 高い | U1 の「つながらない」の画面と `logs/` の `health.failed`。U8 は `service_state` を足した（表が読めないときは `probe` に出る）。休止、控えの失敗、`ledger/` の失敗では失敗にならない |
| 結束と求めが行き詰まった | `privacy.erasure-rejected` の `cause` が `deadlock`、または `retention.chunk-completed` の失敗の `cause` が `deadlock`。1 件ごと | 高い | `logs/`。押さえる順（得意先、受注の注文番号順。単品と商品は押さえない）が、U5 の確定、U6 の変更、U7 の結束と食い違っていないか（`reliability-design` の 2.4） |
| 控えを消せていない | `status` の「控えを消せていません。」。`backup.cleanup-failed`。30 日を過ぎた控えが残っている | ふつう | `status`、`logs/`。消せなかったファイルの権限と持ち主を見る。**個人情報の保存期間（30 日）に関わる**ので、直す前に放っておかない |
| ディスクの空きが少ない | `status` の「ディスクの空きが少なくなっています。」（`backups/` のあるディスクが 10 GB 未満） | ふつう | `status`。控えの合計（目安 5 GB）、外へ写す、古い写しの整理。空きが直前の控えの 2 倍と 1 GB を下回ると、控えが `no-space` で失敗する |
| 権限が広い | `status` の「`backups/` か `ledger/` の権限が広すぎます。」 | ふつう | `chmod 700 backups ledger ledger/erasure`、中のファイルは 0600。`./bouquet` の `load_settings` が直す |
| 1 日 1 回の処理が遅い | `daily.run-completed` の `slow=true`（60 分超） | ふつう | `logs/` の `daily.step-completed` の `millis`。たまった日（導入の日）の期限の消去か、控えの作成かを見る。処理は止めない |
| 控えの作成が遅い、失敗 | `backup.completed` の `millis` が 10 分を超える。`backup.failed`（1 回） | ふつう | `logs/`。通しの負荷との重なり（`nice` と `zstd:1` で足りるか）。足りなければ、`pg_dump` の動く時刻を 2:00 に固定する案（昼は手で行う命令だけにする。`performance-design` の 5） |
| 求めが遅い、門の待ちきれ | `privacy.erasure-completed` の `millis` が 2 秒を超える（標準の得意先）。`lock-timeout`（`gate`、`connection`）が 1 日 3 件以上 | ふつう | `logs/`。求めの門（同時 2 件）、接続の残り 2 本の取り合い（U7 の結束の事前の読み取り、`StaffReadGate`）。退き道は `infrastructure-specification.md` の「同時の門と接続」 |
| 区切りの取引が遅い | `retention.chunk-completed` の `txMillis` が 1.5 秒を超える（95% の基準）、3 秒を超える（最大） | ふつう | 区切りの件数を 1 段下げる（1,000 → 500 → 250）。測定の結果を `rules.md` の未決の問いに書き戻す |
| 接続が多い | `pg_stat_activity` の合計が 40 本を超える。`bouquet-command` が 3 本を超える | ふつう | 命令の JVM が `command` の集まり（3 本）を使っているかを見る。20 本の集まりを作っていれば、`bouquet.database.pool` の設定を直す |
| 危険を認めた戻し、強制した戻し | K3 の `system.restored`（認めた指定の名前）、`rollback.forced` | 情報 | S11 と `logs/`。誰が、何を認めたかの記録。個人情報を含まない |
| 道具を取りに行けない | `./bouquet upgrade` が「版は上げていません。」で止まった | 情報 | インターネットにつないでから、もう一度。止まった時点で、前の版のまま動いている |
| 写しを戻した後に、確かめが失敗した | `restore-redo` の確かめ (a) から (f) のどれか。U7 の 5 つ（入荷分の不変条件ほか。NFR 9.13）の不一致 | 高い | 命令の出力と `logs/`。休止のまま残る。失敗した確かめと手がかりを見て、直す前に写しを取る |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| U1 の 3 つ（失敗でない操作、2 秒以内、起動し直すまで） | U1 と同じ。U8 の画面（S9）も含めて数える | U1 と同じ |
| 1 日 1 回の控えの成功（`backup.completed`、種類 `daily` の日数） | 29 日以上（96.7%。NFR10.40。仮の値） | 直近 30 日 |
| 控えの鮮度（`status` の「最後に作れた日時」） | 通常は 26 時間以内。2 日以上は警告（NFR10.40） | 常時（`status` を動かしたとき） |
| 期限の消去の遅れ（期限の日の翌日の 0:00（日本時間）から、消えるまで） | **通常は約 2 時間、1 日抜けると約 26 時間**。PC が止まった日と休止の間は、次の起動の追い付きまで延びる（上限なし）。許すかは確認の問い 1（暫定。最終の確認は事業責任者）。警告は処理の後の残り | 毎日。`status` で 1 日 1 回見る |
| 消す求めが、完了か正当な断り（出荷前の受注、確定の途中、入力の誤り、先に変わっていた、すでに消した、上限）で終わった割合（`lock-timeout`、`interrupted`、`ledger-unavailable` で終わらなかった割合） | 99.5% 以上（仮の値） | 続く 30 日（求めは年 100 件。件数が少ないので、割合ではなく件数で見る: 失敗が 1 件でもあれば見る） |
| 標準の得意先（受注 50 件まで）の消す求めが、2 秒以内に終わった割合（`millis`） | 95% 以上（NFR1.48。要件の数。保存の 2 秒と同じ） | 続く 30 日 |
| 1 日 1 回の処理が、通常の日に 20 分以内、たまった日に 60 分以内に終わった割合（`daily.run-completed` の `millis`） | 100%（20 分は目標。60 分は警告の基準。NFR1.57） | 続く 30 日 |
| 戻す手順の所要時間（作業を始めてから、画面を開くまで） | **1 時間以内（要件 NFR9）**。目標は 30 分以内（測ってから確定する仮の値。NFR1.55）。**3 回測って、すべてが 1 時間以内** | 単位の終わりの測定 3 回と、手で戻したとき |
| 動いているかの確かめが、休止、控えの失敗、`ledger/` の失敗の間も成功し続けた割合（NFR10.41） | 100%（保存場所が読み書きできる限り） | 続く 30 日 |

SLO の目標値は、設計者の見積もりで、測っていない（要件にある数 — 2 秒と 3 秒、戻す手順の 1 時間 — 以外。`nfr-design/performance-design.md` の 11 と同じ扱い）。事業責任者が、Code Generation の前に確かめる。計算の確かめは、`1 日 1 回の処理の記録を 30 日分作った規模のデータ` での計算のテスト（`StatusRules`）で行う（閾値の条件を作って、`status` と記録の両方で警告が出る。保存場所を止めても `status` が答える。終了番号を確かめる）。

## Logs & Tracing

| 項目 | 内容 |
|---|---|
| 置き場所、残す期間 | U1 と同じ（`logs/`、30 日、1 GB）。**仕組みの入れ物の記録は `logs/`**。手元の命令（`ops`、`restore`、`redo`）の記録は、標準出力（命令の出力。結果、何をしたか、次に行うことの順）と、同じ `logs/`（出来事） |
| 足す出来事 | `privacy.erasure-step`、`privacy.erasure-completed`、`privacy.erasure-declined`、`privacy.erasure-resumed`、`privacy.erasure-rejected`、`retention.chunk-completed`、`daily.step-completed`、`daily.run-completed`、`daily.run-skipped`、`backup.completed`、`backup.skipped`、`backup.failed`、`backup.cleanup-completed`、`backup.cleanup-failed`、`restore.step-completed`、`restore.completed`、`restore.failed`、`service.suspended`、`service.resumed`、`service.refused`、`ledger.torn-tail-dropped`、`ledger.corrupt-request`、`ledger.probe-failed`、`rollback.forced`、`photo.cleanup-skipped`（休止の間に写真の掃除を飛ばしたとき。理由 `suspended`）。欄は `observability-design.md` の 1 のとおり（出来事ごとの許す一覧だけ。個人情報を入れる場所を作らない） |
| 操作の記録（K3）の種類（別の物） | `customer.erasure-completed`、`customer.erasure-declined`、`system.daily-run`、`system.restored`、`system.service-suspended`、`system.service-resumed`。K11 の `registerOperationKind` で起動のときに登録し、S11 に出す。**動作の記録の出来事の名前（`privacy.`、`retention.`、`daily.`、`backup.`、`restore.`、`service.`、`ledger.` で始まる）とは別**（取り違えない）。消した得意先の番号で、「個人情報を消した」記録が読める。氏名は読めない（AC9.2.4） |
| 記録に出さないもの（NFR4.15、NFR4.16） | 氏名、メールアドレス、住所、電話番号、贈り主、メッセージ、パスワードの情報、仮のパスワード、**注文番号**（U8 の動作の記録にも求めの記録にも出さない。件数だけ）、担当者の氏名、`pg_dump` と `pg_restore` の標準エラー（4 KB だけ読み、種類と終了番号だけを残す）。出すのは、得意先の番号、求めの番号、日付、進み具合、件数、時間、種類、理由の種類、控えの名前（日付と時刻だけ）、段の名前 |
| 記録の確かめ | `PrivacyLogTest`: 既知の個人情報の文字列を入れた得意先で、U8 の流れのすべて（求めの全部の進み方、期限の消去、控えの作成、戻す、休止、各失敗の経路）を動かし、`logs/`、`ledger/`、`backups/` の一覧、命令の標準出力と標準エラー、要求の記録を走査して、1 件も見つからない。パスワードは `ProcessBuilder` の引数の一覧にもない |
| 要求の記録の場所の欄 | 問い合わせの文字列は、`SafeLocation` の許可の一覧に合う項目だけを残す。U8 が足す名前は `erasure` の 1 つ（確かめの画面の入口）。氏名やメールアドレスでの探し方の語は、動作の記録と要求の記録に出さない（BR 31.9） |
| 動いているかの確かめ | `HealthProbe` の読み取りに `service_state` を足す（1 つの文にまとめる。文の時間切れ 1 秒は変えない）。休止（`restoring`）の旗のときは、保存場所に触れず `UP suspended` で成功する。ほかの休止のときは、これまでの確かめを行い、成功なら `UP suspended`。**控えの失敗と `ledger/` の失敗は、確かめを失敗にしない**（NFR10.41） |
| 手元の命令の出力 | 日本語。結果（成功、失敗、警告の言葉または記号）、何をしたか、次に行うことの順。色だけに頼らず、`NO_COLOR` で読める。終了番号で成功と失敗を示す（`status` は警告があれば 1）。個人情報を出さない。文言は `PrivacyMessages` の 1 か所の定数に集め、英語の混入を走査で確かめる |
| 処理を追う道具 | 入れない（U1 から U7 と同じ） |
| ダッシュボード | 作らない。`logs/` を数える。`status` が、休止、控え、1 日 1 回の処理、求め、権限を 1 画面（命令の出力）で見せる |

## 手順書に足す数え方（`docs/operations.md`）

```sh
week | grep '"event":"daily.run-completed"' | cut -c10-19 | uniq -c            # 日ごとの、1 日 1 回の処理（millis、slow、mode を見る）
week | grep '"event":"daily.step-completed"' | grep '"outcome":"failed"'        # 失敗した段（step、reason を見る）
week | grep '"event":"backup.completed"' | cut -c10-19 | uniq -c               # 日ごとの、控えの作成（kind、millis、sizeBytes を見る）
week | grep '"event":"backup.failed"'                                          # 控えの失敗（reason を見る）
week | grep '"event":"retention.chunk-completed"' | cut -c10-19 | uniq -c       # 日ごとの、期限の消去の区切り（txMillis、orderCount を見る）
week | grep '"event":"privacy.erasure-completed"'                              # 消した求め（millis、txMillis、queueWaitMillis を見る）
week | grep '"event":"privacy.erasure-rejected"' | cut -c10-19 | uniq -c       # 日ごとの、求めの断り（reason、cause を見る）
week | grep '"event":"service.suspended"\|"event":"service.resumed"'           # 休止の始まりと終わり
week | grep '"event":"ledger\.'                                                # 求めの記録の警告（torn-tail-dropped、corrupt-request、probe-failed）
```

```sh
# 接続の数（application_name ごと。通常 29、全部重ねた最悪 33 が目安。bouquet-command が 3 本を超えないこと）
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT application_name, count(*) FROM pg_stat_activity WHERE datname = 'bouquet' GROUP BY 1 ORDER BY 1"
# V8 の索引の有無（4 行が正しい）と有効かどうか
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT c.relname, i.indisvalid FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid WHERE c.relname IN ('shop_order_unerased_shipped_idx', 'shop_order_unerased_other_idx', 'operation_entry_personal_order_idx', 'operation_entry_personal_customer_idx')"
# 休止の行（休止していないのが正しい）
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT is_suspended, reason FROM service_state"
# 控えの大きさ、ファイルの権限
du -sh backups; ls -l backups | head; stat -f '%Sp %N' backups ledger ledger/erasure
./bouquet status
```

- 数え方の `grep` の欄名（`millis`、`txMillis` など）は、実際の出力の形（U1 の `OperationalLogFormat`）に合わせて、Code Generation で確かめてから手順書に書く（U7 と同じ）。
- 手で行う命令の記録（`ops` の `daily` と `backup`）も同じ `logs/` に出る（役目の入れ物が `./logs` を書ける）。`mode` が `command` で、仕組みの時計（`scheduled`、`catch-up`）と区別できる。
- 週に 1 回、**`./bouquet status` を動かす**。警告が 1 つでもあれば、上の「Alerts」の対処を行う。`./bouquet upgrade` の後にも動かす。
- 控えの外への写しは、持ち主が行い、30 日で消す（仕組みは確かめられない）。
