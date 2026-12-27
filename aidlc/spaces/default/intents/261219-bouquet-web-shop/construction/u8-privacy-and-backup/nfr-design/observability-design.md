# U8 の見守りと使いやすさの設計

もと: `observability-requirements.md`、`tech-stack-decisions.md`、`functional-spec.md`（画面と入口、人が使う手順、休止の状態）、`rules.md`（BR45 から BR52、D23）、`contract-summary.md`（K3、K11）、U1 の見守りの設計（`RequestLog`、`OperationalLogFormat`、`HealthProbe`）、U5 から U7 の `nfr-design/observability-design.md`、`security-design.md`（記録に出さないもの）。

表記について: U1 から U7 の NFR と BR を引くときは、「NFR 10.21」のように空白を入れる（U8 自身の ID と区別し、センサーが上流の引用を孤立 ID と判定しないため。U7 と同じ形式）。

U8 の見守りは、画面の外（手元の命令、1 日 1 回の処理、控えのファイル）が中心である。画面を開かない時間に、控えが作れている、期限の消去が動いている、止まった求めがない、を、人が気づける形にする。

## 1 記録（NFR10.35 から NFR10.38、NFR10.43、NFR4.15）

動作の記録は、U1 の形（1 行、`event`、キーと値）を使う。入れる項目は、出来事ごとの許す一覧だけ（個人情報を入れる場所を作らない）。値は、改行と制御文字を取り除く。**動作の記録の出来事の名前と、操作の記録（K3）の種類の名前は、取り違えないよう、別にする**（`privacy.`、`retention.`、`daily.`、`backup.`、`restore.`、`service.`、`ledger.` で始める）。**注文番号、氏名、メールアドレス、届け先は、どの出来事にも入れない**（件数だけ）。

| 出来事 | 水準 | 入れる項目 | 出すとき |
|---|---|---|---|
| `privacy.erasure-step` | 情報 | `requestId`、`customerId`、`progress`（`checking`、`executing`、`completed`、`declined`）、`millis`（その段） | 求めの進み具合を ledger に書いたとき（NFR10.35） |
| `privacy.erasure-completed` | 情報（標準の得意先で 2 秒を超えたら警告） | `requestId`、`customerId`、`millis`（答えまで）、`suspendWaitMillis`（確定の途中の待ち）、`queueWaitMillis`（順番待ちと門の合算）、`txMillis`（取引の中）、`orderCount`、`entryCount`、`draftCount` | 消したとき |
| `privacy.erasure-declined` | 情報 | `requestId`、`customerId`、`reason`（`unshipped`、`suspend-timeout`）、`unshippedCount` | 断ったとき |
| `privacy.erasure-resumed` | 情報 | `requestId`、`customerId`、`via`（`startup`、`daily`、`screen`、`restore`）、`fromStep`（続きを行った段） | 止まった求めの続きを行ったとき |
| `privacy.erasure-rejected` | 情報（`lock-timeout` と `interrupted` は警告） | `customerId`、`reason`（`not-found`、`changed-by-other`、`in-progress`、`invalid-input`、`service-suspended`、`ledger-unavailable`、`lock-timeout`、`interrupted`）、`cause`（`lock`、`connection`、`gate`、`deadlock`）、`waitedMillis` | 断ったとき。U5 の `order.rejected` と同じ形で数える |
| `retention.chunk-completed` | 情報（取引が 1.5 秒を超えたら警告） | `chunkNo`、`orderCount`、`entryCount`、`txMillis`、`lockWaitMillis`、`hasNext`（最後の区切りで `false`） | 区切りを確定したとき（NFR10.36） |
| `daily.step-completed` | 情報（`failed` は警告） | `step`（`resume-requests`、`retention`、`purge`、`backup`、`backup-cleanup`、`ledger-cleanup`）、`outcome`（`succeeded`、`failed`、`skipped`）、`count`、`millis`、`reason`（失敗の種類） | 段が終わったとき |
| `daily.run-completed` | 情報（60 分を超えたら警告。項目 `slow=true`） | `millis`、`succeededSteps`、`failedSteps`、`mode`（`scheduled`、`catch-up`、`command`） | 1 日 1 回の処理が終わったとき |
| `daily.run-skipped` | 情報 | `reason`（`already-running`、`suspended`、`lock-lost`） | 飛ばしたとき |
| `backup.completed` | 情報（10 分を超えたら警告） | `kind`（`daily`、`upgrade`、`manual`、`before-restore`）、`millis`、`sizeBytes`、`checksumHead`（検査用の値の先頭 8 文字）、`orderCount`、`stockLotCount` | 控えを作れたとき（NFR10.37） |
| `backup.skipped` | 情報 | `reason`（`already-today`） | 飛ばしたとき |
| `backup.failed` | 警告 | `kind`、`reason`（`no-space`、`db-unreachable`、`unreadable`、`timeout`、`manifest-failed`、`dump-failed`）、`exitCode`。**標準エラーは出さない** | 失敗したとき |
| `backup.cleanup-completed` | 情報 | `deleted`、`kept` | 古い控えを消したとき |
| `backup.cleanup-failed` | 警告 | `name`（日付と時刻だけ）、`reason` | 消せなかったとき |
| `restore.step-completed` | 情報（確かめの失敗は警告） | `step`（`verify`、`stop`、`safety-copy`、`import`、`migrate`、`end-sessions`、`order-number`、`retention`、`redo-requests`、`purge`、`check-a` から `check-f`、`open`）、`millis`、`count`、`ok`、`reason` | 戻す手順の段が終わったとき（NFR10.38） |
| `restore.completed` | 情報 | `millis`、`backup`（日付と時刻）、`redoneOrders`、`redoneCustomers`、`safetyCopy` | 戻し終えたとき |
| `restore.failed` | 警告 | `step`、`stage`（`restoring`、`redoing`）、`next`（次に行うこと。固定の言葉） | 失敗したとき |
| `service.suspended` | 警告 | `reason`（`restore-redo`、`restoring`） | 休止を始めたとき（NFR10.43） |
| `service.resumed` | 情報 | `millis`（休止の長さ） | 休止を終えたとき |
| `service.refused` | 情報 | `count`（直近 1 分に断った数。1 分ごとにまとめる）。要求の中身は出さない | 休止中に断ったとき |
| `ledger.torn-tail-dropped` | 警告 | `requestId` | 最後の行の壊れを捨てたとき（reliability-design.md の 3.3） |
| `ledger.corrupt-request` | 警告 | `requestId` | 壊れた求めを見つけたとき |
| `ledger.probe-failed` | 警告 | `reason` | 起動の書き込みの確かめに失敗したとき |

- 2 秒を超えた標準の得意先の求め（NFR1.48）は、`privacy.erasure-completed` を警告の水準にする（U1 の遅い要求の扱いと同じ）。
- `daily.run-completed` と `restore.step-completed` の時間は、performance-design.md の 6 と 8 の見積もりと並べる材料にする。
- 試験: 各出来事で、項目が一覧の中だけであること、個人情報の文字列が出ないこと（security-design.md の 9 の `PrivacyLogTest`）。段を 1 つ失敗させても、ほかの段の記録が残ること。追い付きと通常を `mode` で区別できること。

## 2 動いているかの確かめ（NFR10.41）

| 状態 | `/health/live` | `/health/ready` |
|---|---|---|
| ふつう | 成功 | 成功（読み書きの確かめ 1 秒以内） |
| 休止（`redoing`、`restore-redo`） | 成功 | これまでの確かめを行い、成功なら本文 `UP suspended` |
| 休止（`restoring`） | 成功 | 保存場所に触れず、本文 `UP suspended` で成功 |
| 控えの失敗、`ledger/` の書き込みの失敗 | 成功 | 成功（失敗にしない。入れ物の再起動を誘わない） |
| 保存場所を読み書きできない（`restoring` 以外） | 成功 | 失敗（これまでどおり） |

- `HealthProbe` の読み取りに `service_state` を足す（reliability-design.md の 10.1）。確かめ専用の 1 本で、1 秒以内は変えない。
- 本文は固定の短い言葉で、個人情報を含まない。`HealthCheck`（入れ物の確かめ）は、HTTP 200 だけを見るので変えない。
- 試験: 休止、控えの失敗、`ledger/` の書き込み失敗、保存場所の停止の各状態で答えを確かめる。

## 3 操作の記録（K3。NFR10.42）

K11 の `registerOperationKind` で、起動のときに登録する（S11 に出す）。個人情報を含まない。

| 種類 | 担当者 | 対象 | 言葉 |
|---|---|---|---|
| `customer.erasure-completed` | 担当者 | 得意先の番号 | 「個人情報を消した」 |
| `customer.erasure-declined` | 担当者 | 得意先の番号 | 「消さなかった」と理由（`unshipped` は件数つき、`suspend-timeout`） |
| `system.daily-run` | なし（システム） | なし | 段ごとの結果と件数 |
| `system.restored` | なし | なし | 控えの名前、認めた指定の名前、全体の時間 |
| `system.service-suspended`、`system.service-resumed` | なし | なし | 理由 |

- **消した得意先の番号で、「個人情報を消した」記録を読める。氏名は読めない**（AC9.2.4）。消した受注と得意先に関わる操作の記録の個人情報は消えている。S11 は、消えた記録に「個人情報は消されています。」と示す。
- 登録の試験: 各種類の記録が S11 で読める。消した得意先の番号で探すと記録が読め、氏名が出ない。

## 4 `status` と警告の閾値（NFR10.39、NFR10.40、NFR1.59）

### 4.1 `./bouquet status`

Spring の文脈を起こさない軽い主クラス `StatusMain`（performance-design.md の 9）。保存場所には 1 文だけ（接続の待ち 2 秒、文の時間切れ 2 秒）。出力は日本語で、結果、何をしたか、次に行うことの順。

| 区分 | 内容 | 読み取り元 |
|---|---|---|
| 休止 | 休止中か（理由）、戻す途中の印（`stage`、控えの名前） | `ledger/restore-marker.json`、`service_state` |
| 控え | 最後に作れた日時、数、合計の大きさ、ディスクの空き | `backups/` の一覧、`getUsableSpace` |
| 1 日 1 回の処理 | 最後の始まりと成功の日、段ごとの最後の結果、最後の失敗の理由 | `ledger/daily-run.json` |
| 求め | 止まった求めの数（得意先の番号の数。一覧は S9）、壊れた求めの数、`ledger/` の読み書きの可否 | `ledger/erasure/`、書き込みの確かめ |
| 権限 | `backups/` と `ledger/` の権限 | ファイルの属性 |

保存場所が使えないときは、読めた分と、読めなかった理由を示し、落ちない。終了番号は、警告があれば 1、なければ 0。

### 4.2 警告と閾値（仮の値）

判定は `StatusRules`（`privacy/calculation`。純粋）に 1 つにまとめ、`status` と動作の記録が同じ部品を使う。

| 警告の文言（固定） | 条件 | 出どころ |
|---|---|---|
| 控えを 2 日以上作れていません。 | 最後の成功の控えから 2 日以上（通常は 26 時間以内） | NFR10.40 (1) |
| 求めの記録を書けません。 | 書き込みの確かめ（3.4）が失敗 | reliability-design.md の 3.4 |
| 止まっている求めがあります。 | `checking` か `executing` が 1 時間以上残っている | NFR10.40 (3) |
| 控えを消せていません。 | `backup.cleanup-failed` が最後の処理で残った。または 30 日を過ぎた控えが残っている | BR49.2 |
| ディスクの空きが少なくなっています。 | `backups/` のあるディスクの空きが 10 GB 未満 | NFR10.40 (4) |
| `backups/` か `ledger/` の権限が広すぎます。 | 0700、0600 より広い | security-design.md の 8 |
| 1 日 1 回の処理が動いていません。 | 最後の始まりから 36 時間以上 | NFR10.40 (5) |
| 期限が過ぎた受注が残っています。 | 処理の後に、期限が過ぎて消していない受注がある | NFR10.40 (2) |
| 壊れた求めがあります。 | 壊れた求めが 1 つ以上 | reliability-design.md の 3.3 |
| 印がないまま休止しています。 | 表は休止で、印がない | reliability-design.md の 4.1 |

### 4.3 見守りの目標（SLI と SLO。仮の値）

- 控えの成功: 直近 30 日の 1 日 1 回の控えの成功が 29 日以上（96.7%）。
- 期限の消去の遅れ: 通常は約 2 時間、1 日抜けると約 26 時間。PC が止まった日と休止の間は、次の起動の追い付きまで延びる（上限なし）。許すかは確認の問い 1（調整役の暫定）。
- 計算は `1 日 1 回の処理の記録を 30 日分作った規模のデータ` での計算のテストで確かめる。閾値の条件を作って、`status` と記録の両方で警告が出ること。保存場所を止めても `status` が答えること。終了番号を確かめること。

## 5 使いやすさ（NFR11.17、NFR11.18、NFR11.19）

| 項目 | 設計 |
|---|---|
| 小窓（S9 の「個人情報を消す」） | 既存の `Confirmation` と `dialog.js` の作り。`<dialog>` に `role="dialog"`、`aria-modal="true"`、見出しで名前を付ける。開くとフォーカスは**「やめる」**（先。D6）。小窓の中でフォーカスが循環し、Esc で閉じ、閉じたら開いたボタンへ戻す。実行は「消す（元に戻せません）」と文言で示し、色だけに頼らない。出荷前の受注があるとき、実行のボタンを出さず、注文番号と状態の一覧を出す。受注が 1,000 件を超えるときも実行を出さず、理由を文で示す |
| 結果 | 成功は `role="status"`、失敗と断りは `role="alert"`。フォーカスは結果の見出しに移る（PRG の後の画面で `autofocus` 相当を 1 か所に） |
| 止まっている求めの枠 | S9 の一覧の上。見出し付きで、各行に得意先の番号と「もう一度行う」（POST のボタン）。キーボードだけで行える。休止中でないときだけ出る |
| 消去済みの表示 | 「個人情報は消去済みです」「個人情報は消されています。」は文字で示し、項目の名前と対にして読み上げられる（空の欄に見せない。`th:text` と `<dl>` の対）。取り消し線と色だけに頼らない |
| 休止中の画面 | `lang="ja"`、見出し、本文、`role="status"`。ふつうの操作の部品（ログインの入力欄など）を出さない。得意先向けと社内向けの文言を分ける（D23）。コントラストは AA |
| 命令の出力 | 結果（成功、失敗、警告）、何をしたか、次に行うことの順。記号か言葉（「成功」「失敗」「警告」）を付け、色だけに頼らない。`NO_COLOR` で読める。個人情報を出さない。終了番号で成功と失敗を示す |
| 確かめ | キーボードだけで、探す、開く、消す、結果を読む流れを終えるテスト（Playwright）。axe の違反が 0 件（消去済みの受注、得意先、記録の各画面と休止中の画面）。フォーカスの移り（開く、閉じる、結果）のテスト。各命令の出力の文言の確認 |

## 6 機器（NFR12.9）

S9 の小窓、止まっている求めの枠、消去済みの表示は、社内向けの PC（Chrome、Safari、Edge の最新版とその 1 つ前）で崩れない。得意先向けの休止中の画面と C4 の消去済みの表示は、幅 360 ピクセルで横に動かさずに読める（自己完結の最小の `style`。`meta viewport`）。幅 360、768、1280 ピクセルで、S9、C4、休止中の画面を開き、横の動きがないことを確かめる（Playwright。U5 から U7 と同じ形）。

## 7 言葉と時刻（NFR15.9、NFR15.10）

- 日本時間の扱いは reliability-design.md の 11。「今日」は差し替えられる `Clock` から日本時間で決め、境目のテスト（UTC 14:59:59 と 15:00:00、期限の日と翌日、うるう日、30 日と 31 日、2:00 の前後）を、入れ物の時刻帯を UTC と日本時間の両方で行う。
- 画面と命令の出力の文言は、`functional-spec.md` と `rules.md` の文言と合わせ、英語の文言を出さない。文言は 1 か所の定数（`PrivacyMessages`）に集め、走査のテストで英語の混入を確かめる。出来事の名前と値の種類（`succeeded` など）は英語のままでよい。業務の言葉（消去済み、求め、控え、休止）をそろえる。
