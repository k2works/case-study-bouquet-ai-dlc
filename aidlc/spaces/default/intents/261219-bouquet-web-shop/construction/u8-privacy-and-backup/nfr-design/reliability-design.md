# U8 の信頼性と正しさの設計

もと: `reliability-requirements.md`、`tech-stack-decisions.md`（TD-10 と「確認の問い 4 件の扱い」）、`functional-spec.md`、`entities.md`、`rules.md`（BR45.1 から BR52.4。D7、D8、D11 から D17）、`contract-summary.md`（K3、K8、K9）、U5 から U7 の `nfr-design/reliability-design.md`、U1 から U7 の実コード（`ConnectionPools`、`Transactions`、`ConcurrencyLimit`、`PhotoMaintenance`、`SweepThrottle`、`OrderDrafts`、`CustomerAccounts`、`HealthProbe`、`HealthController`、`CommandLine`、V1、V5、V7、`afterMigrate.sql`、`Dockerfile`、`compose.yaml`、`bouquet`、`docker/db/01-create-app-user.sh`）。

表記について: U1 から U7 の NFR と BR を引くときは、「NFR 7.37」「BR 31.2」のように空白を入れる（U8 自身の ID と区別し、センサーが上流の引用を孤立 ID と判定しないため。U7 と同じ形式）。

測っていない数は「未測定の見積もり」と書く。確かめるのは、Code Generation の測定と Build and Test。

## 1 実コードで確かめた前提

| 前提 | 実物 | この設計への効き方 |
|---|---|---|
| 接続の集まり | `ConnectionPools.main`: 20 本、接続待ち 5 秒、`lock_timeout` 5 秒、`statement_timeout` 10 秒、`idle_in_transaction_session_timeout` 30 秒、最小の待機 2 本。`healthCheck`: 1 本（確かめ専用）。`migration`: 5 本 | U8 は枠 20 本を変えない。直接の接続（勧告ロック、控えの作成）は、この集まりの外に別に開く（9.1）。取引の中の `SET LOCAL` で、時間の上限を短くするだけ（長くしない） |
| 取引の入口 | `Transactions.runInOneTransaction(actor, work)`、`runChangingStock`（共通の門 `ConcurrencyLimit(8, 5 秒)`）、`runKeepingChanges`、`readWithin` | U8 の取引は、共通の門を通らない（在庫を変えないため。BR46.3）。`runInOneTransaction` で始める |
| 門の部品 | `ConcurrencyLimit(permits, wait)`、`run(Supplier)`。待ちを呼ぶ側が指定する形はない | 待ちを残りの時間で渡せる `run(Duration, Supplier)` を足す（既存の動きは変えない）。9.2 |
| 写真の掃除 | `PhotoMaintenance`: `@ConditionalOnWebApplication`、`@EnableScheduling`、`@Scheduled(initialDelay = PT1M, fixedRate = PT24H)`。Spring の既定の時計（1 つのスレッド）を使う | 1 日 1 回の処理の時計は、同じ作り（画面を動かすときだけ）にし、**仕事は別のスレッドに渡す**（既定の時計のスレッドを 1 時間占有して、`PhotoMaintenance` を止めない。6.1） |
| 掃除の間引き | `SweepThrottle`: 30 秒に 1 回、単一の裏のスレッド、100 件を最大 20 回。U5 の下書き、ログインの状態、ログインの試行 | 今の動きのまま変えない。U8 の 1 日 1 回の処理の `purge` は、`purgeExpiredDrafts()`（100 件ずつ）、`purgeExpiredSessions(limit)`、`purgeExpiredAttempts(limit)` を、返る件数が上限未満になるまで呼ぶ（6.3） |
| 操作の記録の権限 | V1: `bouquet_app` は `operation_entry` に `SELECT, INSERT` だけ | `anonymizeEntries` が動かない。V8 で列の権限を足す（security-design.md の 7。10.1） |
| 受注と得意先の表 | V5: `shop_order` と `customer` に、消去済みの形を強制する CHECK（`anonymized_at` が入ると、個人情報の列がすべて空）。`shop_order_customer_idx`（得意先の番号、注文番号の降順）、`customer_email_idx`（消去済みを除く一意）。`bouquet_app` は `SELECT, INSERT, UPDATE`（`DELETE` は不可） | 消す文は、CHECK を満たす形（5 つの値と `anonymized_at` を同時に設定）で書く。注文番号の順の押さえは `ORDER BY order_number FOR UPDATE`。得意先と受注に `DELETE` は使わない |
| 入口の確かめ | `HealthController`: `/health/live`（常に UP）、`/health/ready`（`HealthProbe.isReady()`。確かめ専用の 1 本で、1 秒以内） | 休止の間も `live` は変えない。`ready` は、`restoring` の旗では保存場所に触れず、本文 `UP suspended` で成功する（4.2）。ほかの休止の間は、これまでの確かめを行う |
| 命令の起動 | `CommandLine`: 名前、使い手（`app` か `owner`）、表の版の確かめの有無の 3 つで命令を決め、`SpringApplicationBuilder(...).web(NONE)` で Spring の文脈を作って動かす（`migrate`、`create-admin`、`check-data`、`check-orders` ほか） | U8 の `daily`、`restore-redo` は、この表に足す（文脈を作る）。`status` は文脈を作らない軽い主クラス（performance-design.md の 9）。`backup` と `restore-import` も、保存場所の接続と外の命令だけを使うので、軽い主クラスにする（文脈の起動を待たない） |
| 入れ物 | `Dockerfile`: `eclipse-temurin:25-jre-noble`、`USER 10001`。`compose.yaml`: `app` は `read_only: true`、`tmpfs /tmp`（64 MB）、`mem_limit 1536m`、`stop_grace_period 30s`。`db` は `postgres:18.7`、`max_connections=50`、`timezone=UTC`、`stop_grace_period 30s` | `pg_dump`、`pg_restore` を入れる（10.4）。`app` に `backups`、`ledger` を足す（security-design.md の 8） |
| 控えの今の作り方 | `bouquet` の `back_up`: `compose exec db pg_dump ... --format=custom`、`pg_restore --list` で `TABLE DATA` の確認、`KEPT_BACKUPS` で古いものを消す | U8 の形（名前、一覧、確かめ、30 日）に替える。`KEPT_BACKUPS` は廃止（7.5、10.4） |
| 保存場所の使い手の作成 | `docker/db/01-create-app-user.sh` は、保存場所が空のときの最初の起動だけ動く。`REVOKE ALL ON DATABASE ... FROM PUBLIC` | `bouquet_backup` は、表の持ち主が動かす移行（V8）で作る（すでにある保存場所に追加できる。10.1） |
| 変更の後の処理 | `afterMigrate.sql`: `GRANT SELECT ON flyway_schema_history TO bouquet_app`（表の変更が終わるたびに動く） | `bouquet_backup` のパスワードの設定を、ここで行う（security-design.md の 7） |

## 2 求めの手順（`requestErasure`、`resumeErasureOfCustomer`、`resumeStalledRequests`。NFR7.41、NFR7.42、NFR7.43、NFR7.47）

### 2.1 呼び出しの構造と待ち（NFR7.43、NFR2.33）

`PrivacyProtection.requestErasure(actor, customerId, version)` の流れ。受け付ける側が、画面の確かめを信じずに行う。

1. `identifyStaff(actor)`（取引の前）。`ServiceFlag` が休止なら `service-suspended`（フィルターが先に断るので、通常は届かない）。形の確かめ（`ErasureRules`）。受注の件数が上限（1,000 件）を超えれば `invalid-input`（何も書かない）。
2. **待ちの予算 `WaitBudget`（5 秒）**を作る。同じ得意先の順番待ち（`ErasureQueue`。得意先の番号ごとの `ReentrantLock`。使い終わったら表から外す）と、違う得意先の同時数の門（`ErasureGate`。`ConcurrencyLimit(2)`）を、**続けて、1 つの 5 秒の予算の中で**待つ（`tryLock(remaining)`、`gate.run(remaining, ...)`）。2 つの待ちを別々に 5 秒ずつにすると、最悪 10 秒になる。要件の「待ちは 5 秒」を、合算で守るため。
3. 順番待ちで待ちきれなければ `in-progress`（「この得意先の消去が進んでいます。しばらくしてから確かめてください。」。BR46.5）。門で待ちきれなければ `lock-timeout`（原因 `gate`。再試行できる）。順番が来たとき、すでに終わっていれば（`completed`、または消去済み）、`already-erased` を返す。終わっていない求め（`checking`、`executing`）が残っていれば、新しく作らず、その求めを続きから進める（版は比べない。BR46.2 の手順 2）。
4. 2.2 の手順を、順番待ちと門の席を持ったまま行う。順番待ちは、手順の最後まで（待つ 10 秒を含めて）持つ。
5. 門と順番待ちの席は、`finally` で必ず返す。

`resumeErasureOfCustomer(actor, customerId)`（S9 の「もう一度行う」）は、1 の `identifyStaff` と形の確かめの後、版を比べず、2 の待ちを通って 2.2 の続きに入る。`resumeStalledRequests`（起動と 1 日 1 回の処理。画面から呼べない）は、終わっていない求めを古い順に 1 件ずつ、`ErasureQueue` と `ErasureGate` を通して続ける（待ちが 5 秒で切れたものは、飛ばして次の処理に残す）。

求めのファイルを得意先の番号で探す必要がある（手順 3 の「終わっていない求めがすでにあるか」）。ファイルの名前は求めの番号（`NFR2.31` のとおり）なので、`ErasureLedger` が、**起動のとき**に `ledger/erasure/` を 1 回走査して、得意先の番号から求めの番号への対応（メモリの中の表。1,000 ファイルまで 0.5 秒以内）を作り、求めを作るたびに足す。仕組み以外のプログラムが新しい求めを作ることはない（命令は、既存の求めの進み具合を進めるだけ。戻した後の消し直しは、仕組みを止めて行う）ので、表が食い違わない。

### 2.2 手順（BR46.2 から BR46.6、BR47.2、BR47.3）

| 段 | 内容 | 残るもの | 続き |
|---|---|---|---|
| 1 | 得意先を読む。なければ `not-found`。消去済みなら `already-erased`。`requestErasure` は版を比べる（違えば `changed-by-other`） | なし | — |
| 2 | 終わっていない求めがなければ、新しい求めを作り、ledger に `checking` を書く（3.2）。書けなければ、何も行わず、**`ledger-unavailable`**（状態番号 503。「求めを記録できないため、何も行っていません。」）。U8 が足す拒みの名前は、これ 1 つ（traceability.json の deviations の `NFR7.45`。置き場所は拒みの一覧で、ErasureOutcome の `result` には足さない） | 求めのファイル（`checking`） | **P1**: 得意先は使える。続きは、段 3 から |
| 3 | `suspendCustomer`（K9。1 つの取引。得意先を使えない状態にし、ログインの状態を終え、確定の途中の注文があれば終わりを待つ）。待ちは 10 秒まで: **取引を 2 回まで行い、1 回ごとに `lock_timeout` 5 秒**（確定の途中の注文が、得意先の行の押さえを持つ。U5 の BR 31.2）。接続は、取引の間だけ持ち、2 回の間で返す。10 秒で待ちきれなければ、**得意先は使える状態のまま**（停止の取引が戻っている）で、`declined`（理由 `suspend-timeout`）を ledger に書いて求めを終わらせ、操作の記録 `customer.erasure-declined`（「得意先の確定の途中のため、消さなかった」）を足し、画面は「得意先の注文の確定が進んでいるため、消していません。しばらくしてから、もう一度お試しください。」と示す。要件（NFR7.43）の「求めを始めず、得意先を戻し、所定の断り」と合わせる。**機能設計の BR46.2 は、同じ場合を「`checking` のまま `interrupted`」としているが、そうすると、断られたはずの求めが、後で起動か 1 日 1 回の処理の続きで勝手に実行される**。そのため要件に従う（traceability.json の deviations の `BR46.2`。`declined` の意味は「消さなかった」に広げ、理由 `suspend-timeout` を足す） | 得意先は使えない | **P2**: 得意先は使えない。続きは、段 4 から（確かめ直す） |
| 4 | `listUnshippedOfCustomer`（K8）。1 件でもあれば段 5 へ、なければ段 6 へ。**同じ段で、受注の件数ももう一度数え**（得意先を止めた後なので、これ以上増えない）、上限（1,000 件）を超えていれば、段 5 と同じ形で `declined`（理由 `too-many-orders`）にして得意先を戻す | なし | — |
| 5 | `declined`（理由 `unshipped`）を ledger に書く（**得意先を戻す前に**。D8）。続けて、1 つの取引で `resumeCustomer`（`isActive` を戻し、版を 1 進める）と `customer.erasure-declined` の追記。結果に、出荷前の受注の注文番号と状態を入れる（BR46.6） | 求め `declined`、得意先は戻る | **P6**: `declined` を書いた後、得意先を戻す前に止まる。得意先は使えない。続き（起動、1 日 1 回、「もう一度行う」）は、終わった求めの `declined` で得意先が使えない（`isActive` が「いいえ」で、消去済みでなく、終わっていない求めがない）ものを、`resumeCustomer` で戻す（BR47.3） |
| 6 | `executing` を ledger に書く。書けなければ `interrupted`（求めは `checking`、得意先は使えない。続きが段 3 から） | 求め `executing` | **P3**: 得意先は使えない。続きは、段 7 から（**出荷前の確かめはやり直さない**。D7） |
| 7 | 消す取引（2.3）。失敗したら全部戻り、`interrupted` | 成功なら、情報は消えている | **P4**: 取引の中で止まると、何も消えていない。続きは、段 7 から |
| 8 | `completed`（`finishedAt` つき）を ledger に書く。書けなければ `interrupted` | 求め `completed` | **P5**: 取引の確定の後、`completed` を書く前に止まると、情報は消えている。続きの取引は何も変えず（BR45.3）、`completed` を書いて終える |

止める場所 P1 から P6 は、要件（NFR7.42）の 6 つの場所と同じ。続きは、起動（`resumeStalledRequests`。画面を開く前に非同期で。6.4）、1 日 1 回の処理（resume-requests の段）、S9 の「もう一度行う」のどれからでも、止まった所から成功し、結果が同じになる。

**自動で続ける期限（P1 の `checking`。deviations の `BR47.3`）**: `checking` の求めを、起動、1 日 1 回、`resumeStalledRequests` が自動で段 3 から進めるのは、**最初の行を書いてから 24 時間以内**のものだけ。超えたものは、自動では進めず、S9 の止まっている求めの枠に出し、人の「もう一度行う」を待つ（得意先は使える状態のまま。得意先の状況が変わっているかもしれないため。人が押せば、版を比べずに段 3 から進む）。`executing` は、出荷前の確かめを終えて取引の直前なので、期限なしで自動で続ける（D7）。`status` の「止まっている求めがあります。」は、自動で進めない求めも数える。

**二重の続きと ledger の追記の冪等（P5 などの二重の完了）**: S9 の「もう一度行う」（勧告ロックを取らない）と `./bouquet daily`（2 分たった求めを続ける）が、同じ求めを同時に続ける窓は狭い。重なっても `completed` が 2 行にならないよう、`ErasureLedger.append` は、書く直前に最後の行を読み直し、**今の進み具合がすでに書こうとしている進み具合と同じ（または終わった状態）なら、書かずに成功として返す**（冪等。3.2 の手順 0）。取引の側も何度行っても結果が同じ（BR45.3）なので、二重の続きで害は出ない。

### 2.3 消す取引（BR46.3、NFR7.41）

1 つの取引（`runInOneTransaction`。共通の門は通らない）。取引の中で `SET LOCAL lock_timeout = '3s'`、`SET LOCAL statement_timeout = '4s'`。

```text
1. anonymizeCustomer(customerId)            -- 得意先の行を先に押さえて更新（氏名、メール、パスワードの情報、
                                              anonymized_at、isActive=false、版+1）、ログインの状態を削除
2. numbers = SELECT order_number FROM shop_order WHERE customer_id=? ORDER BY order_number FOR UPDATE
3. UPDATE shop_order SET 個人情報の5つ=NULL, anonymized_at=COALESCE(anonymized_at, now())
     WHERE order_number = ANY(numbers) AND anonymized_at IS NULL     -- 版は進めない（BR45.3）
4. UPDATE operation_entry SET personal_content=NULL, anonymized_at=now()
     WHERE personal_content IS NOT NULL AND (order_number = ANY(numbers) OR customer_id=?)
5. deleteDraftOfCustomer(customerId)
6. appendEntry(customer.erasure-completed, 担当者, 得意先の番号, 「個人情報を消した」)   -- 4 の後に足す
```

- **全部かゼロ**: どれかが失敗したら、取引ごと戻る。戻った後の求めは `executing` のまま（続きで成功する）。一部の受注だけが消えた状態、得意先だけ消えて受注が残る状態は、確定後に存在しない。
- 得意先の行の更新が先（U5 の BR 35.2 の順の先頭）、受注は注文番号の順。操作の記録の行は、**押さえた受注に属する行と、その得意先の番号の行だけ**を更新する（ほかの取引が更新する行と重ならない。2.4）。
- 二重に行っても結果は同じ（`COALESCE` と `anonymized_at IS NULL`。BR45.3）。
- 操作の記録の `appendEntry` が失敗したときも取引は戻る（記録だけが欠けた状態を作らない）。

### 2.4 押さえる順と待ちの上限（NFR7.47）

| 順 | 資源 | 待ちの上限 | 待ちきれたとき |
|---|---|---|---|
| 1 | 得意先の番号ごとの順番待ち（`ErasureQueue`）と `ErasureGate`（2 席）。**1 つの 5 秒の予算** | 合算 5 秒 | 順番待ちは `in-progress`、門は `lock-timeout`（原因 `gate`）。何も書かない（段 2 の前）。続きの途中なら、求めは残る |
| 2 | 停止の取引（段 3）の得意先の行 | 1 回 5 秒（`lock_timeout`）、2 回まで（10 秒） | 得意先は使える状態のまま `declined`（`suspend-timeout`） |
| 3 | 消す取引の得意先の行、続けて受注（注文番号の順）。操作の記録は、押さえた受注に属する行だけ | `lock_timeout` 3 秒、`statement_timeout` 4 秒 | 取引ごと戻り、`interrupted`（原因 `lock`、`connection`、`deadlock`）。求めは `executing` のまま、続きで成功する |

- **行き詰まりを作らない根拠**: U8 の取引は、得意先、受注（注文番号の順）の順に押さえ、単品、商品を押さえない。在庫予定の順（単品、商品、受注。U7 の結束は単品を先、受注を後）と、**受注の行の押さえ方が同じ（注文番号の順）**で、受注より前に取る資源が、U8（得意先）と U7（単品）で別なので、輪にならない。U5 の確定は、得意先を先、受注を後（U5 の BR 35.2）で、U8 と同じ順。U6 の変更と取り消しは受注だけ。期限の消去の区切り（5.1）は受注の行だけを注文番号の順に押さえる。操作の記録の行は、押さえた受注に属するものか、その得意先の番号のものだけで、2 つの取引が同じ操作の記録の行を更新することはない（期限の消去は、受注に属する行。得意先の求めは、同じ受注なら先に受注の行の押さえを取るので、直列になる）。
- 共通の門（`runChangingStock`）を通らない。接続の待ちは U1 のまま 5 秒（接続は 20 本の枠の中で、取引の間だけ持つ。9.1）。

### 2.5 失敗の差し込みと比べ方（NFR7.41、NFR7.42）

U7 の NFR 7.31 と同じ 4 つの差し込み方（(a) 保存の入口を包む失敗用の部品、(b) 制約違反、(c) 接続を切る `pg_terminate_backend`、(d) `lock_timeout` 超え）を、消す取引の中の 6 つの点（得意先の更新の後、受注の押さえの後、受注の更新の後、操作の記録の更新の後、下書きの削除の後、`appendEntry` の後。確定の前）に当てる。比べ方も同じ: 対象の表（`customer`、その得意先の `shop_order`、`operation_entry`、`order_draft`、`customer_session`）の全行を主キーの順に読み、取引の前後で完全に一致すること。失敗の後の再実行（`resumeErasureOfCustomer`）が成功すること。求めの止める場所 P1 から P6 は、**本物の保存場所と本物のファイル**で、プロセスを強制終了（`kill -9`）して確かめる（`docker/test/bouquet-test.sh` の U8 の節）。

### 2.6 同時の操作（NFR7.43）

| 場面 | 結果 |
|---|---|
| 同じ得意先に 2 人が同時に「消す」 | 順番待ちで 1 つだけが進む。後の人は `in-progress` か `already-erased` を示される（各 100 回のテスト） |
| 確定の途中の得意先に「消す」 | 段 3 が確定の終わりを待つ（10 秒まで）。待った後、確定は断られる（U5 の BR 31.2）。出荷前の受注の確かめに取りこぼしは出ない（確定が先なら見つかって行わない。後なら確定が断られる） |
| 消す取引と、同じ受注の届け日の変更、結束、出荷 | どちらも受注の行を注文番号の順に押さえて、直列になる。消す取引のほうが長い（最大 3 秒）が、操作の側の `lock_timeout` 5 秒より短い |
| 消す取引と期限の消去の区切り | 受注の行を注文番号の順に押さえるので、直列。同じ受注を先に消した側が優先で、後の側は `anonymized_at IS NULL` の条件で何も変えない |
| 違う得意先の求め | 同時に 2 件まで（`ErasureGate`）。3 件目以降は 5 秒まで待ち、待ちきれなければ `lock-timeout`（原因 `gate`）で断り、再試行できる |

## 3 求めの記録（`ledger/`。NFR7.45、NFR7.46、NFR9.20、NFR9.21、NFR2.31）

### 3.1 配置と形

| ファイル | 内容 | 書き方 |
|---|---|---|
| `ledger/erasure/<求めの番号>.jsonl` | 1 つの求め。JSON の 1 行が 1 回の進み具合。最大 4 行 | 追記（3.2）。1 つの求めの書き手は、同時に 1 つ（順番待ちと、仕組みの 1 つのプロセス） |
| `ledger/restore-marker.json` | 戻す途中の印（`RestoreMarker`）。0 件か 1 件 | 一時のファイルに書いて書き出し、同じ場所の中で名前を替える（3.2） |
| `ledger/daily-run.json` | 1 日 1 回の処理の記録（`DailyRunRecord`）。1 件（上書き） | 同上 |
| `ledger/.probe` | 起動のときの書き込みの確かめ。確かめたら消す | 3.4 |

求めの 1 行の形（氏名、メールアドレス、注文番号、担当者の名前を持たない。1 行 約 150 から 200 バイト）:

```json
{"v":1,"request":"3f9a...32桁","customer":"b71c...32桁","progress":"checking","on":"2026-12-26","at":"2026-12-26T02:00:01.123Z"}
{"v":1,"request":"3f9a...","customer":"b71c...","progress":"executing","on":"2026-12-26","at":"2026-12-26T02:00:01.250Z"}
{"v":1,"request":"3f9a...","customer":"b71c...","progress":"completed","on":"2026-12-26","at":"2026-12-26T02:00:01.700Z","finished":"2026-12-26T02:00:01.700Z"}
```

- `declined` の行は、`reason`（`unshipped` か `suspend-timeout`）を持つ（個人情報でない固定の値）と `finished` を持つ。`on` は求めを記録した日（日本時間）、`at` は書いた時刻（UTC）。
- 進み具合の移りは、`checking` から `declined` か `executing`、`executing` から `completed` だけ（`ErasureProgress.canMove`。`privacy/calculation`）。
- ファイル名は、無作為の 32 桁の 16 進数（`[0-9a-f]{32}`）。

### 3.2 書き方（NFR7.45）

```text
append(file, line):
  0. 末尾が改行で終わらないなら（前の書き込みが途中で止まった）、最後の改行まで切り詰める（3.3）。
     そのうえで、最後の行の進み具合が、書こうとする進み具合と同じか、すでに終わった状態なら、書かずに成功を返す（冪等。2.2）
  1. prev = file.size()                           -- 失敗したときに戻す長さ
  2. 新しいファイルなら CREATE_NEW、0600（rw-------）。あれば APPEND
  3. channel.write(line + "\n") を全部書く（1 回の write の繰り返し）
  4. channel.force(true)                          -- 書き出し（fsync）
  5. 新しいファイルなら、親ディレクトリを開いて force(true)
  6. prev の位置から読み戻して、書いた内容と同じか確かめる
  どれかが失敗: 可能なら prev まで切り詰め、LedgerWriteException（書いていないとして扱う）
```

- 書けなければ、**次の作業に進まない**。`checking` が書けなければ何もしない（`ledger-unavailable`）。`executing` が書けなければ、取引を行わず、`interrupted`（得意先は使えないまま。続きが行う）。`completed` が書けなければ `interrupted`（続きが取引をやり直さずに書く）。
- 印と 1 日 1 回の処理の記録（`atomicReplace`）: 同じディレクトリの `<名前>.tmp`（0600）に書き、`force(true)`、`Files.move(tmp, target, ATOMIC_MOVE, REPLACE_EXISTING)`、親ディレクトリの `force(true)`。途中の状態（書きかけの印）を残さない。起動のとき、`*.tmp` が残っていれば消す。
- ファイルの権限、`ledger/` の置き場所は security-design.md の 8。

### 3.3 読み方（NFR7.46）

`LedgerLines`（`privacy/calculation`。純粋。文字列の列から結果を返す）が、1 つの求めのファイルを読む。

| 状態 | 見つけ方 | 扱い |
|---|---|---|
| 正常 | すべての行が読めて、移りが決まりと合う | 最後の行が今の進み具合 |
| **最後の行の壊れ** | 最後の行だけが、改行で終わらない、または JSON として読めない | **捨て**、1 つ前の進み具合を今のものとする。次に書くとき、最後の改行まで切り詰める（`ledger.torn-tail-dropped` を残す） |
| **壊れている** | ファイルの**途中**の行が読めない。移りが決まりと合わない（`completed` の後に `executing` など）。知らない版（`v`）。得意先の番号が行ごとに違う | その求めを「壊れている」として、`status` と S9 に示し、**自動では進めない**（誤って消す、消し忘れるのを避ける）。得意先は、使えない状態のまま残る。`ledger.corrupt-request` を警告で残す |

- 壊れた求めが 1 つでもあるとき、**控えから戻す手順は、`--without-erasure-records` がない限り、戻さない**（BR49.3 の (2) と同じ扱い。8.3）。
- 止まった求めの一覧（`listStalledRequests`）、古い求めの消去の確かめ、控えを戻した後の全求めの消し直しは、`ledger/erasure/` の走査で行う（ファイルごとに末尾 512 バイトを読む。1,000 ファイルで 0.5 秒以内。scalability-design.md の 5）。取り置かない。

### 3.4 起動の確かめ

仕組みの起動のとき（`ServiceFlagInitializer` の後。画面を受け付ける前）、`ledger/.probe` に小さな内容を 3.2 の手順で書き、読み戻し、消す。できなければ、失敗として記録し（`ledger.probe-failed`。警告）、`status` に示す（「求めの記録を書けません。」）。**起動は止めない**。業務の操作は使え、求めの操作だけが `ledger-unavailable` で断られる。同じ確かめを、1 日 1 回の処理の最初と、`status` でも行う。

### 3.5 Docker Desktop の共有ディレクトリでの書き出しの測定（Code Generation の最初の測定。NFR7.45）

入れ物の中の `force(true)` が、PC のディスクまで届くとは限らない（設計者の仮置き）。次を測る。

1. 1 行の書き込み（3.2 の 1 回）の時間（新しいファイルと追記。各 100 回）。要件の 0.05 秒（95%）に対する値。
2. 書き込みの直後に、仕組みの入れ物だけを `kill -9`、入れ物ごと止める（`docker compose kill`、`stop`）の 2 通りで、書いた行がホストの側のファイルに残る。
3. 仕組みの入れ物を作り直し（`docker compose down` と `up`）、`down -v` しても、`ledger/`（PC のディレクトリ）が残る。
4. 入れ物の中の権限の報告が、ホストの側の実際の権限と合う（security-design.md の 8）。

結果で、(a) NFR1.48 の 0.05 秒を見直す（performance-design.md の 3.1）。(b) 届かないときに、名前付きの保存領域を採るなら、NFR9.21 の「PC のディレクトリに残る」の文面、`tech-stack-decisions.md` の置き場所の理由、領域が消えたこと（`down -v`、Docker Desktop の初期化）の検知を直す: `ledger/` が空で、求めの記録も 1 日 1 回の処理の記録もない状態を、`status` の警告と、戻す手順の (2) の断り（`--without-erasure-records`）と同じ扱いにする。

### 3.6 求めの記録の消去（BR47.4）

`LedgerCleanup`（1 日 1 回の処理の最後の段。ledger-cleanup）。**消す条件は、次の 2 つがどちらも成り立つときだけ**: (1) 今日（日本時間）が `finished` の日に 31 日を足した日以降、(2) `finished` より前に作った控えが 1 つも残っていない（`backups/` の一覧と、一覧のない控えの名前の日付を調べる）。`backups/` を読めないとき、(2) を確かめられないので消さない。`checking` と `executing` の求めは消さない。判定は `LedgerRetention`（`privacy/calculation`。純粋）。消せなかったファイルは残し、失敗として結果に残す（`ledger.cleanup-failed`）。

## 4 休止と印（NFR7.49、NFR1.56、NFR3.47、NFR3.54）

### 4.1 状態の組み合わせ

状態は、印（`ledger/restore-marker.json`。`stage`）と `service_state`（表）の 2 つ。**印を先に見る**（D11）。判定は `ServiceStateRules`（`privacy/calculation`。純粋）。

| 印 | 表（`service_state`） | 起動の動き | 旗 | 画面 |
|---|---|---|---|---|
| なし | 休止していない | ふだんの起動 | 休止なし | 使える |
| なし | 休止（`restore-redo`） | 休止のままにし、`status` に「印がないまま休止しています」を示す。**自動では終えない**（印だけ消えた、または手で書き換えた） | 休止 | 断る（503） |
| `restoring` | 何であっても読まない | **保存場所に書かず、消し直しも行わない**。画面は受け付けて、すべて断る | `restoring` | 断る。確かめの入口は、保存場所に触れず成功（`UP suspended`） |
| `redoing` | 休止していない | `suspendService(restore-redo)` を呼んで表に書き、`redoAfterRestore` を非同期に始める | `redoing` | 断る |
| `redoing` | 休止 | `redoAfterRestore` を非同期に始める | `redoing` | 断る |
| 読めない、壊れている | — | `restoring` の印があるものとして扱う（安全の側。BR48.2） | `restoring` | 断る |

### 4.2 旗

`ServiceFlag`（`shared`。インターフェースと、`AtomicReference` の値）。`休止か、理由（restoring、redoing、restore-redo、marker-missing）、始まりの時刻`。`ServiceStateFilter`（`web`）が読む。**起動のとき、`ServiceFlagInitializer`（`InitializingBean`。画面を受け付ける前に動く）が決める**。4.1 の表のとおり、先に印、次に表。保存場所が読めないとき、印がなければ、表を読めないので、旗を立てず（休止にしない）、起動の確かめ（`/health/ready`）が失敗として示す（これまでの動き）。

旗の書き換えは、**取引の確定の後**（確定前に旗を立てない）。休止を始める: `suspendService` の取引が確定した後に旗を立てる。休止を終える: 4.4 の順の最後。

### 4.3 起動のときの redoing

印が `redoing` のとき、仕組みは、画面を受け付けたまま（休止の画面を出す）、1 日 1 回の処理の単一のスレッドで `redoAfterRestore` を呼ぶ（呼び出しは 1 つの手順。命令と起動で別の実装を持たない。BR49.3 の (9)）。成功したら 4.4 の順で休止を終える。失敗したら、休止のまま、印を残し、`restore.failed` を警告で残す。動かす人が `./bouquet restore --continue` か、起動し直しで、もう一度行う（8.7）。

### 4.4 休止を終える順（deviations の `NFR7.49`）

`redoAfterRestore` が、確かめ (a) から (f) のすべてに成功した後、**次の順**で終える。

1. 1 つの取引で、`resumeService`（`service_state` を休止していないに）、K3 の `system.service-resumed`、`system.restored`（控えの名前、認めた指定の名前、全体の時間だけ。個人情報なし）を足す。**二重に入れない**: 印は戻す手順の最初（(5)）に、無作為の `restoreId`（32 桁の 16 進数）を持ち、2 つの K3 の記録の対象にその `restoreId` を入れる。取引の中で、同じ `restoreId` の `system.restored` がすでにあれば、2 つの記録を足さず、`resumeService` だけを行う（1 の後、2 の前に止まって `redoAfterRestore` をやり直したとき）。
2. 印を消す（`RestoreMarkerStore.clear()`。ファイルを消し、親ディレクトリを `force(true)`）。
3. 旗を休止なしにする（仕組みの中の旗。命令の形の JVM では、プロセスが終わるので不要）。

| 止まる場所 | 残る状態 | 起動のときの動き |
|---|---|---|
| 1 の前 | 印 `redoing`、表は休止 | 4.1 の表のとおり、`redoAfterRestore` をやり直す（何度行っても同じ） |
| 1 の後、2 の前 | 印 `redoing`、表は休止していない | 休止をもう一度始め（`suspendService`）、`redoAfterRestore` をやり直す（確かめは短い。個人情報の消し直しは 0 件） |
| 2 の後、3 の前 | 印なし、表は休止していない | ふだんの起動（旗は記憶の中だけなので、再起動で消える） |

機能設計の BR49.3 の (10) は、「印を消し、休止を終え」の順（印が先）だった。その順では、**印を消した後、表を休止していないに戻す前に止まる**と、印がないまま表が休止という、自動では終えない状態（4.1 の 2 行目）が残る。要件の NFR7.49 の (3) は、その状態を「休止のまま、`status` に示す」と置いたが、人の手が要る。順を替えて、その状態を作らない。印が先に消えるのは、表が休止していないと確定した後だけで、途中で止まっても、再起動で必ずふだんの状態に戻る。

### 4.5 休止の間にしないこと

休止の間（`restoring`、`redoing`、`restore-redo`）は、1 日 1 回の処理の追い付きと昼の時計の処理を行わない（`DailySchedule.shouldRun` が休止を見る）。休止を終えた後に追い付く（6.1）。S9 の「もう一度行う」と新しい求めは、休止のフィルターが先に断る。起動のときの止まった求めの続きは、休止の間は行わず、`redoAfterRestore` の (5) が行う。

**写真の掃除と、時計や起動で動く仕事（レビュー R-02）**: 旗が止めるのは要求の道だけでは足りない。実コードの `PhotoMaintenance`（`@Scheduled(initialDelay = PT1M, fixedRate = PT24H)`）は旗を見ず、`PhotoCleanup.run()` が保存場所の表を読み、写真のファイルを消す。印が `restoring` のまま起動すると、取り込みの途中の表（写真の情報がまだ戻っていない）を読み、31 日より古い写真のファイルを「情報がない」として消しかねない。写真は控えに入らない（NFR9.20）ので、消えたら戻せない。
- `PhotoMaintenance.cleanUp` の先頭で `ServiceFlag` を見て、休止（`restoring`、`redoing`、`restore-redo`）なら何もせず飛ばす（`photo.cleanup-skipped`、理由 `suspended`）。休止を終えた後の次の回（24 時間後）で行う。
- 要求のたびに動く掃除（`SweepThrottle` など）は、要求がフィルターで止まるので動かない。
- **時計と起動で動く仕事の一覧を、自動で数え上げるテスト**（`ArchitectureTest`）: `@Scheduled` と `ApplicationReadyEvent`（`@EventListener`、`SmartLifecycle` の `start` を含む）を持つメソッドを、クラスの走査で全部数え上げ、期待の一覧（`PhotoMaintenance.cleanUp`、`DailyRunner` の時計と起動、`ServiceFlagInitializer`、`SweepThrottle` の裏のスレッド）と一致することを確かめる。一覧にない仕事が足されたら落ちる。一覧の各仕事は、休止の間に保存場所へ触れない（旗を見て飛ばす）ことを、旗を休止にして各仕事を呼ぶテストで確かめる（`ServiceFlagInitializer` は例外で、印と表を読む）。

## 5 期限の消去（NFR7.44、NFR2.32、NFR1.50、NFR1.51）

### 5.1 区切りの取引

`PrivacyProtection.runRetention(today)`（専用。画面から呼べない）。今日（日本時間。`Clock`）を、1 回の処理の最初に 1 度だけ決める（処理の途中で 0 時をまたいでも、区切りどうしで期限が変わらない）。

```text
runRetention(today):
  after = null
  loop:
    chunk = runInOneTransaction {                     -- 1 区切り = 1 取引
      SET LOCAL lock_timeout='3s'; SET LOCAL statement_timeout='5s'
      r = Ordering.anonymizeOrders(expiredAsOf=today, limit=CHUNK, after)   -- K8。注文番号の順に押さえて更新
      OperationLog.anonymizeEntries(orderNumbers = r.orderNumbers)          -- K3。同じ取引。0 件なら呼ばない
      return r
    }
    record(retention.chunk-completed); sleep(100 ms); 接続の使用中が 18 本以上なら最大 30 秒譲る
    if chunk.next == null: break; after = chunk.next
```

- K8 の `anonymizeOrders` は、`limit` 件まで消し、上限まで消したときだけ最後の注文番号を `next` に入れる。出力は「今回消した注文番号」だけ（`functional-spec.md` の K8 の変更）。**期限の判定は、`RetentionCutoff`（`ordering/calculation`。暦の 1 年、2 月 29 日は翌年の 2 月 28 日）を使う K8 の中の 1 か所**で行う（D2）。
- 受注の更新は、個人情報の 5 つと `anonymized_at` だけ。**版は進めない**。商品、価格、材料、日付、状態は変えない（NFR7.44）。
- 期限が過ぎた出荷前の受注（受付済み、結束済み）も、届け日から 1 年と 1 日で消える（BR45.1）。

### 5.2 失敗と再試行

| 失敗 | 扱い |
|---|---|
| 区切りの取引の中の失敗（更新の途中、操作の記録の更新の途中、確定の直前） | その区切りは変わらない（取引ごと戻る）。確定した区切りは残る |
| `lock_timeout`（3 秒）の失敗（同じ受注を、操作の取引が押さえている） | 2 秒待って、**同じ範囲を選び直して**（`after` を進めない）最大 3 回やり直す。3 回で失敗なら、段を `failed`（理由の種類 `lock`）にして、ほかの段を続ける。続きは、次の 1 日 1 回の処理か追い付き。処理をまたぐ目印は持たない（選び出しが「まだ消していない受注」だから） |
| 接続の待ち（5 秒）の失敗 | 同じ扱い（原因 `connection`） |
| 途中で止まった（`kill -9`、停電） | 確定した区切りは残る。次の処理が、残りを選び出して続ける。36,500 件の 10 番目の区切りの中で止めても、続きが成功する（NFR2.32） |

### 5.3 冪等と境目

- すでに消した受注を渡しても壊れない。2 回続けて行っても結果が同じ。
- 境目のテスト（`RetentionCutoff` と K8）: 期限の日（読める）、翌日（消える）、2 月 29 日の出荷（翌年の 2 月 28 日が期限の日）、出荷できず（届け日から数える）、取り消し（届け日）、出荷前（届け日）、日本時間の 0 時のまたぎ（11）。
- 操作の記録の消し方は K3 のとおり（`personal_content` を空にし、`anonymized_at` を入れる。`content`、日時、担当者、種類、対象は変えない）。

## 6 1 日 1 回の処理（NFR7.48、NFR2.33）

### 6.1 時計と追い付き

| 項目 | 設計 |
|---|---|
| 置き場所 | `DailyRunner`（`privacy`。`@Component`、`@ConditionalOnWebApplication`。`PhotoMaintenance` と同じ。手元の命令では時計を動かさない） |
| 時計 | `@Scheduled(cron = "0 0 2 * * *", zone = "Asia/Tokyo")` と、時計の合間（寝ていた PC が起きたときなど）の追い付きの確かめ `@Scheduled(initialDelay = PT5M, fixedDelay = PT1H)`。**どちらも、仕事を専用の単一のスレッド（`daily`）に渡すだけで、Spring の既定の時計のスレッドを占有しない**（`PhotoMaintenance` を止めない） |
| 起動のとき | 画面を開いた後、`daily` のスレッドで順に: (1) 求めの記録の確かめ（3.4）、(2) 止まった求めの続き（`resumeStalledRequests`。勧告ロックを取れたときだけ。6.4）、(3) 追い付き（下） |
| 追い付き | `DailySchedule.shouldRun(now, lastStartedAt, suspended)`（`privacy/calculation`。純粋）: 休止でなく、`lastStartedAt` の日（日本時間）が今日でなく、今が 2:00 を過ぎていれば行う。「今日まだ一度も始めていない」ときだけ。失敗した段がある日は、始めてはいるので、同じ日の自動のやり直しはしない（次の日の処理が、失敗した段をもう一度行う。どの段も何度行っても同じ） |
| 休止の間 | 行わず、`daily.run-skipped`（理由 `suspended`）。`lastStartedAt` を更新しない（休止を終えた後に追い付く） |
| 同じ日の重なり | 動いているときに時刻が来たら、飛ばす（`daily.run-skipped`、`already-running`）。単一のスレッドと勧告ロック（6.2）の 2 重 |

### 6.2 勧告ロック（`pg_try_advisory_lock`。NFR7.48 の (2)、NFR2.33）

| 項目 | 設計 |
|---|---|
| 鍵 | 1 つの 64 ビットの定数（`DailyLock.KEY`。`bouquet.daily` の名前から決めた固定の値）。1 日 1 回の処理、控えの作成、止まった求めの起動時の続き、手で行う `./bouquet daily` と `./bouquet backup` が、すべて同じ鍵を使う |
| 取り方 | **枠の外の直接の接続 1 本**（`DriverManager`。`bouquet_app`。接続の名前 `bouquet-daily-lock`。自動の取引にしない。`autoCommit`）で `pg_try_advisory_lock(KEY)`。取れなければ飛ばす。接続は処理の間（最大 60 分）持ち、終わったら `pg_advisory_unlock` と接続を閉じる（`finally`） |
| 異常終了 | 接続が切れれば、保存場所がロックを自動で外す（セッションの終わり）。ロックが残らない。ファイルのロックは、入れ物の共有ディレクトリの上で確かでないので使わない |
| ロックを失った場合 | 段の間に、ロックの接続が生きているか（`isValid(2)`）を確かめる。切れていたら、次の段に進まず、`daily.run-skipped`（理由 `lock-lost`）で終える（別のプロセスが取れる状態なので、重ならないため） |
| 持ち主 | 控えの作成は、ロックを取ってから行う（`BackupService.create` は、`LockProof`（ロックを持っていることの証拠）を引数に受ける。1 日 1 回の処理の中では、すでに持っているものを渡す）。手で行う `./bouquet backup`、`upgrade` の写し、戻す前の写しも、取ってから作る。取れなければ、「ほかの処理が動いています。しばらくしてからもう一度行ってください。」と示して終わる（終了番号 1） |

### 6.3 6 つの段（BR50.1、D19）

段は独立。1 つが失敗しても、ほかを行う。順は、控えの中の個人情報を減らすため、期限の消去と掃除の後に控えを作り、求めの記録を消す段を、古い控えを消す段の後に置く（BR47.4 の (2) が、古い控えの消去の後で正しく判定できる）。

| 段 | 名前 | 内容 | 使う接続 | 失敗の扱い |
|---|---|---|---|---|
| 1 | resume-requests | `resumeStalledRequests`（2.1。古い順。1 件ずつ） | `ErasureGate` の席（2 席の中） | 失敗した求めは残して続ける。段は `failed`（件数つき） |
| 2 | retention | `runRetention`（5.1） | 枠の中の 1 本（区切りごとに取る） | 段は `failed`（理由の種類） |
| 3 | purge | `purgeExpiredDrafts()`（100 件ずつ、返る件数が 100 未満になるまで。最大 1,000 回）、`purgeExpiredSessions(100)`、`purgeExpiredAttempts(100)`。社内のログインの状態の掃除と写真の掃除は呼ばない（D22） | 枠の中の 1 本 | 同上 |
| 4 | backup | `BackupService.create(DAILY)`（7）。同じ日に daily があれば `skipped`（`backup.skipped`） | 枠の外の直接の接続 2 本（`bouquet_backup`） | `failed`。業務は止めない。次の日にまた作る |
| 5 | backup-cleanup | 30 日たった控えの消去（7.5） | なし（ファイル） | `failed`。消せなかったものは残して知らせる |
| 6 | ledger-cleanup | 古い求めの記録の消去（3.6） | なし（ファイル） | `failed` |

- 結果は、`ledger/daily-run.json`（段ごとの `outcome`（`succeeded`、`failed`、`skipped`）、件数、失敗の手がかり（個人情報なし）、時間）と、K3 の `system.daily-run`（段ごとの結果と件数を言葉で。個人情報と注文番号を入れない）に残す。始めたときに `lastStartedAt` を書き、段ごとに書き直す（3.2 の置き換え）。
- 段を、1 つの接続の取り合いにしない: 段 1 から 3 は、同時に動かさない（単一のスレッド）ので、1 日 1 回の処理が持つ枠の中の接続は、同時に 1 本。

### 6.4 プロセスをまたぐ排他（別のプログラムの起動）

仕組み（画面を動かす JVM）と、手元の命令（`./bouquet daily`、`backup`。別の JVM）が、同じ `ledger/` と `backups/` を使う。重ならないための取り決め:

| 動かすもの | 勧告ロック | 求めの記録の扱い |
|---|---|---|
| 仕組みの 1 日 1 回の処理（6.1） | 取る（処理の間） | 段 1 は、`ErasureQueue` を通して続ける（同じ JVM の S9 の求めと直列） |
| 仕組みの起動のときの続き | 取る（続きの間だけ。取れなければ飛ばす。1 日 1 回の処理か `./bouquet daily` が行うので） | 同上 |
| 手で行う `./bouquet daily`（別の JVM） | 取る。取れなければ「ほかの処理が動いています」で終わる | 段 1 は、**最後に書いてから 2 分以上たった求めだけ**を続ける（`staleAfter`）。画面から動いている求め（最大でも約 25 秒）と、別の JVM で重ねて書かない |
| 手で行う `./bouquet backup`、`upgrade` の写し、戻す前の写し | 取る | 触らない |
| S9 の「もう一度行う」 | 取らない（人の操作） | `ErasureQueue` と `ErasureGate`。別の JVM の `./bouquet daily` と重なっても、`staleAfter` の 2 分の間は、命令の側が触らない |
| 戻す手順（`restore-import`、`restore-redo`） | `restore-import` は、仕組みが止まった後なので取らない。`restore-redo` は取る（仕組みが止まっているので、ほかにない） | 全部の求めを古い順に（`staleAfter` なし。仕組みが止まっている） |

## 7 控えの作成と消去（NFR9.14 から NFR9.17、NFR9.22）

### 7.1 手順（`BackupService.create(kind, credentials, lock)`）

| 段 | 内容 |
|---|---|
| 1 | 同じ日（日本時間）に種類 daily の控えがあれば、`skipped`（`--force` のときだけ作る）。名前を決める（`bouquet-<日付 8 桁>-<時刻 6 桁>`、日本時間。同じ秒の控えがあれば `-2`、`-3`）。`BackupNames` が形を持つ（security-design.md の 6） |
| 2 | **空きの確かめ**: `backups/` のあるディスクの空きが、直前の控えの 2 倍と 1 GB 以上（scalability-design.md の 4.1）。足りなければ、作らずに失敗（`no-space`） |
| 3 | **時点の印**: 読み取り専用の接続（直接。`REPEATABLE READ`、`READ ONLY`）を開き、`SELECT pg_export_snapshot()`。その取引を**保ったまま**、一覧の件数と本数（受注の件数、入荷分の件数と残りの本数の合計、発注の件数と本数の合計）と、`public` の表の名前の一覧を数える（NFR9.14） |
| 4 | **書き出し**: 空の `<名前>.dump.partial` を 0600 で作り、`nice -n 10 pg_dump --format=custom --compress=zstd:1 --snapshot=<印> --file=<partial>` を起動する（引数の並び。環境の値 `PGHOST`、`PGPORT`、`PGUSER`、`PGDATABASE`、`PGPASSWORD`。標準エラーは 4 KB だけ読んで種類に分ける）。10 分の上限。終了番号が 0 でなければ失敗（`pg_dump` が失敗した種類） |
| 5 | **読めることの確かめ**: `pg_restore --list <partial>` が成功し、3 の表の名前の**すべて**に `TABLE DATA public.<表>` の項目が 1 つ以上ある（今の `back_up` の確かめを、すべての表で行う）。足りなければ失敗（`unreadable`） |
| 6 | 検査用の値（SHA-256）を数える。3 の取引を閉じる（`pg_dump` の終了の後。取り終えるまで閉じない） |
| 7 | **一覧を先に書く**: `<名前>.json.tmp`（0600）に、`BackupManifest`（名前、種類、日時、版の名前、表の変更の番号 `schemaVersion`、一覧の件数と本数、検査用の値）を書き、`force`、`<名前>.json` に名前を替える |
| 8 | **控えを最後に確定する**: `<名前>.dump.partial` を `<名前>.dump` に名前を替える（`ATOMIC_MOVE`）。親ディレクトリの `force`。ここで初めて、控えは一覧にも戻す対象にも出る |
| 9 | `backup.completed` を記録し、`daily-run.json` の `lastBackupAt` を書く（日常の処理の中のとき） |

7 の後 8 の前に止まると、一覧だけが残る（対応する控えがない）。この「孤立した一覧」は、一覧にも戻す対象にも出さず、次の 1 日 1 回の処理で消す（7.4）。**書きかけ（`.partial`、`.tmp`）は、一覧にも戻す対象にも出ない**（NFR9.15）。

### 7.2 使い手（NFR3.51、NFR9.22）

| 種類 | 使い手 | 理由 |
|---|---|---|
| `daily`（仕組みの 1 日 1 回、手で行う `./bouquet daily`）、`manual`（`./bouquet backup`） | `bouquet_backup`（読み取りだけ） | 毎日動く仕組みに、表の持ち主の資格を持たせない（NFR3.51） |
| `upgrade`（`./bouquet upgrade` が表を変える前）、`before-restore`（戻す前） | `bouquet_owner`（持ち主。`ops` と `restore` の役目に `DB_OWNER_PASSWORD` を渡す。手元の命令だけが使う） | **`bouquet_backup` は V8 で作られる**ので、V8 を上げる**前**の写しと、保存場所の状態が壊れているときの戻す前の写しには、まだないか、使えないことがある。`upgrade` の最初の U8 への引き上げで、`bouquet_backup` がなくて写しを取れずに止まる行き詰まりを作らない（deviations の `NFR9.22`）。ほかの形（名前、一覧、確かめ、権限）は、同じ道具が同じに作る |

### 7.3 名前、一覧、種類（NFR9.22）

- 4 つの種類（`daily`、`upgrade`、`manual`、`before-restore`）は、同じプログラム（`BackupService`）が、同じ形（名前、一覧、確かめ、権限）で作る。`upgrade` と `before-restore` の違いは、使い手と一覧の `kind` だけ。
- 一覧（`BackupManifest`）の項目: `v`、`name`、`kind`、`createdAt`（UTC）、`createdOn`（日本時間の日）、`appVersion`、`schemaVersion`、`orderCount`、`stockLotCount`、`stockRemainingTotal`、`purchaseOrderCount`、`purchaseQuantityTotal`、`checksum`（`sha256:` と 64 文字）、`sizeBytes`。個人情報を持たない。
- 一覧のない古い `.dump`（`bouquet-20261225-110642.dump` と同じ形）は、**名前の日付で 30 日の判定に入り**、戻せるが、件数の確かめを省いて警告する（D21。`BackupCatalog` が `LEGACY` として返す）。

### 7.4 失敗と後始末（NFR9.16）

| 失敗の原因 | `backup.failed` の理由 | 後始末 |
|---|---|---|
| 空きが足りない | `no-space` | 何も作らない |
| 保存場所に接続できない | `db-unreachable` | 何も作らない |
| 目次が読めない、表のデータの項目が足りない | `unreadable` | `.partial` を消す |
| 10 分の上限を超えた | `timeout` | `pg_dump` を止め（`destroyForcibly`）、`.partial` と一覧を消す |
| 一覧を書けない | `manifest-failed` | `.partial`、一覧の書きかけを消す |
| `pg_dump` が失敗した、その他 | `dump-failed` | `.partial` を消す |

どの失敗でも、**業務は止めない**。動いているかの確かめは成功のまま（控えの失敗で、仕組みを「動いていない」とみなさない。NFR10.41）。失敗は、動作の記録（`backup.failed`）、`daily-run.json`、`status` に残る。2 日以上作れていないとき、`status` に「控えを 2 日以上作れていません。」と示す。**書きかけの片付け**: 控えを作る前に、`backups/` の `.partial`、`.tmp` で、1 時間以上前のもの（動いている処理のものでないもの）と、控えのない一覧を消す。

### 7.5 古い控えの消去（BR49.2、NFR9.17）

`BackupRetention`（`privacy/calculation`。純粋）が判定する: 今日（日本時間）が、作った日（一覧の `createdOn`。なければ名前の日付、それもなければファイルの更新日時）に 30 日を足した日以降なら消す。例: 12 月 1 日の控えは、12 月 31 日の処理で消え、12 月 30 日までは残る。**種類を問わない**。控えが 1 つも残らなくなるときも、30 日の決めを守る（控えがあることより、個人情報の保存期間を優先する。控えを作れていないことは、2 日以上の警告で気づく）。消す順は、控え（`.dump`）、一覧（`.json`）の順（控えを先に消せば、一覧だけが残る状態は、孤立した一覧として次に消される。逆は、控えだけが残り、一覧のない古い控えとして見えてしまう）。消せなかったファイルは残し、失敗として知らせる（`backup.cleanup-failed`、`status`）。`upgrade` の「5 個を残す」（`KEPT_BACKUPS`）は廃止し、30 日の決めを当てはめる。

## 8 戻す手順（NFR7.50、NFR7.51、NFR9.18、NFR9.19、NFR5.13）

### 8.1 構成

`./bouquet restore <控えの名前> [指定]` は、シェルが 3 つの jar の命令を順に行う。

```mermaid
flowchart TD
    A["restore (shell): 名前の形の確かめ"] --> B["compose stop app (4)"]
    B --> C["restore-import (owner) : (1)-(3), (5)-(8)"]
    C -->|"印 redoing, 件数 (a) を確かめ済み"| D["restore-redo (app) : (9)、確かめ (b)-(f)、(10) の前半"]
    D -->|"成功"| E["compose up app (画面を開く)"]
    C -->|"失敗: 印 restoring のまま"| X["同じ命令をもう一度"]
    D -->|"失敗: 印 redoing のまま、休止"| Y["restore --continue か起動し直し"]
```
<!-- Text fallback: シェルが名前の形を確かめ、仕組みを止める。restore-import（持ち主の使い手）が確かめ、印、戻す前の写し、取り込み、表の変更を行い、印を redoing にする。restore-redo（仕組みの使い手）が消し直しと確かめを行い、成功したら画面を開く。取り込みの失敗は印が restoring のまま、同じ命令をもう一度。消し直しの失敗は印が redoing のまま休止で、restore --continue か起動し直し。 -->

入れ物の役目（`compose.yaml`。`profiles: [ops]` で `up` では起動しない。security-design.md の 8）: `restore`（持ち主の使い手、`backups` と `ledger` を書ける）が `restore-import` を、`redo`（仕組みの使い手、`ledger` だけ）が `restore-redo` を行う。**新しい役目は、`up` の依存に入れない**。

### 8.2 手順と止まる場所（BR49.3、NFR7.50）

| 段 | 内容 | どこで | 止まったときの続き |
|---|---|---|---|
| (1) 確かめる | 控えがある、読める、検査用の値が一覧と合う。一覧がなければ名前の日付を控えを取った日とし、件数の確かめを省いて警告。表の変更の番号が今の版より新しければ断る | `restore-import` | 何も変えていない。もう一度 |
| (2) 求めの記録 | `ledger/erasure/` が読める、壊れた求めがない、ある（なければ断る。`--without-erasure-records`） | 同上 | 同上 |
| (3) 控えの古さ | 控えを取った日が、今日から 31 日より前なら断る（`--allow-old-backup`） | 同上 | 同上 |
| (4) 仕組みを止める | `compose stop app`（猶予 30 秒） | シェル | もう一度 |
| (5) 印 | `restore-marker.json` を作る（`stage = restoring`、無作為の `restoreId`（4.4）、戻す前の連番の値を `orderNumberFloor` に。読めなければ空） | `restore-import` | **P(5 の後)**: 起動しても休止の表示だけ。同じ命令をもう一度（印は作り直さない） |
| (6) 戻す前の写し | 種類 `before-restore`（7.2）。取れなければ、`--skip-safety-copy` がない限り、戻さない（印を消して終わる） | 同上 | **P(6 の後)**: 印に `safetyCopyName` を書く。同じ命令は、(6) を飛ばす（取り直さない） |
| (7) 取り込み | 8.4 | 同上 | **P(7 の途中)**: 印は `restoring` のまま。同じ命令をもう一度（取り込みからやり直す。`--clean` で入れ替わる） |
| (8) 表の変更 | Flyway の `migrate` を今の版まで。終わったら、取り込み直後の件数と本数が一覧と一致することを確かめ (a)、印を `redoing` にし、`importVerified` と一覧の値（`expectedCounts`）を書く | 同上 | **P(7 の後、8 の途中)**: 印は `restoring`。同じ命令をもう一度。**P(8 の後)**: 印は `redoing`。`restore --continue` |
| (9) 消し直し | `redoAfterRestore`（8.5） | `restore-redo` | **P(9 の中の各段)**: 印は `redoing`。`restore --continue` か起動し直し。同じ入口から、はじめから行う（何度行っても同じ） |
| (10) | 4.4 の順で、休止を終える（取引、印を消す）。命令は画面を開く（`compose up app`） | `restore-redo`、シェル | **P(10 の前)**: 休止のまま。同じ |

続きで、**戻す前の写し（`safetyCopyName`）を取り直さない**（取り込み後の状態を「戻す前」にしない。BR49.6）。続きの最中に、動かす人が別の控えを選び直したいときは、印を消す前に、同じ命令を別の控えの名前で行える（印の `safetyCopyName` は最初のものを残す）。

### 8.3 戻す前の断り（`RestoreGuards`。`privacy/calculation`。純粋。NFR9.19）

次を断る（既定）。断ったときは、何も変えず、終了番号が 0 でなく、次に行うことを示す。

| 断り | 指定で通す |
|---|---|
| 控えがない、読めない、検査用の値が一覧と合わない | なし |
| 控えの表の変更の番号が、今の版より新しい | なし |
| 求めの記録の保管場所が読めない、または壊れた求めがある | なし（壊れた求めは、手で直す。D16 の `--without-erasure-records` は、**保管場所がない**ときだけ） |
| 求めの記録がない（新しい PC に控えだけを持ってきた） | `--without-erasure-records` |
| 控えを取った日が、31 日より前 | `--allow-old-backup` |
| 戻す前の写し（`before-restore`）を取れない | `--skip-safety-copy` |

### 8.4 取り込み（NFR1.55、NFR9.18）

- 持ち主の使い手（`bouquet_owner`）で、`restore` の役目から、入れ物どうしのネットワークで `db` へつなぐ。取り込む前に、ほかの接続を切る（`SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = 'bouquet' AND pid <> pg_backend_pid()`。仕組みが止まっているので、残っているのは確かめ専用などの接続）。
- `pg_restore --clean --if-exists --exit-on-error -j 2 --dbname=bouquet <控え>`（引数の並び。`docs/operations.md` の今の手順と同じ形に、`-j 2` を足す）。環境の値 `PGOPTIONS='-c maintenance_work_mem=128MB -c synchronous_commit=off'`（取り込みの接続だけ）。`-j` の数と圧縮の強さは、測ってから決める（performance-design.md の 6）。失敗は、標準エラーを記録に出さず、種類（`restore-failed`）と終了番号だけを残す。
- 控えは、業務データの保存場所だけを写している（写真、`ledger/` を入れない。NFR9.20）。戻した後も、`ledger/` の求めの記録は、戻す前のまま残る（戻す命令は、`ledger/` を、印、求めの進み具合、1 日 1 回の処理の記録以外は書き換えない）。

### 8.5 消し直しと確かめ（`redoAfterRestore`。BR49.4、NFR5.13）

`PrivacyProtection.redoAfterRestore()`（専用。画面から呼べない。何度呼んでも同じ）。

| 順 | 内容 |
|---|---|
| 1 | `suspendService(restore-redo)`（すでに休止ならそのまま） |
| 2 | `endAllSessions`（社内と得意先のログインの状態をすべて終える。NFR5.13。件数を記録） |
| 3 | 注文番号の連番を進める（8.6） |
| 4 | 期限の消去（5.1 と同じ。今日を渡す）。受注の版は進めない |
| 5 | 求めの記録のすべての求めを、古い順に、もう一度行う。`completed` と `executing`: 2.3 の取引から（出荷前の確かめはやり直さない。控えの時点で出荷前だった受注があっても、求めを果たす。D7）。`checking`: 2.2 の段 3 から（確かめ直す）。`declined`: 得意先が使える状態であることだけを確かめる。消し直した得意先のうち、控えの時点ですでに消去済みだったものは、何も変わらない |
| 6 | 入力の途中の内容、ログインの状態、ログインの試行の期限切れを消す（BR50.2） |

確かめ (a) から (f)（**すべて成功しなければ、休止を終えない**）:

| 確かめ | 内容 | どこで |
|---|---|---|
| (a) | 取り込み直後（消し直しの前）の件数と本数が一覧と一致（一覧がない控えは省き、警告） | `restore-import` の最後。結果を印の `importVerified` に書く |
| (b) | 消し直しの後の件数と本数が (a) と同じ（`expectedCounts` と比べる） | `restore-redo` |
| (c) | `check-orders` がずれ 0（U7 の結束の整合を含む。NFR 7.37） | 同上 |
| (d) | 期限が過ぎた受注の個人情報が 1 つも残らない。`completed` と `executing` の得意先の、受注の個人情報、下書き、操作の記録の個人情報が 1 つも残らない | 同上 |
| (e) | 求めの `checking` が 1 つも残らない（終わった状態になっている） | 同上 |
| (f) | 写真の不足の件数を警告に示す（止めない。U2 の決め） | 同上 |

1 つでも失敗すれば、休止のまま、印は `redoing` のまま、失敗した確かめと手がかりを示す（`restore.failed`）。確かめの失敗の差し込みテスト: 1 つずつ失敗させて、休止が終わらず、終了番号が 0 でないこと。

### 8.6 注文番号（NFR7.51、D17）

戻す手順の最初（5）に、戻す前の連番の値を `orderNumberFloor` に残す（保存場所が読めないときは空）。戻した後（`redoAfterRestore` の 3）、`Ordering.advanceOrderNumberTo(atLeast = orderNumberFloor)` が、連番を、**今の値、戻した後の表の最大の番号、`orderNumberFloor` の最も大きいもの**に進める（`setval`。戻すだけで、下げない）。何も渡さない呼び方は、U5 のまま。**保存場所が読めない故障から、別の控えで戻すときは、控えの時点より後の番号が再び使われ得る**（残る限り。確認の問い 2 の暫定。logical-components.md の 7）。`docs/operations.md` に書く。

### 8.7 続き（BR49.6）

- `./bouquet restore --continue`: 印が `redoing` のとき、`restore-redo` から続ける（取り込み直さない。取り込み直すと、消し直しの途中で消した分が戻って無駄になる）。印が `restoring` なら、「取り込みが終わっていません。`./bouquet restore <控えの名前>` をもう一度行ってください」と示す。印がなければ、「戻す途中ではありません」と示して終わる。
- 起動し直し（`./bouquet start` か仕組みの再起動）: 印が `redoing` のとき、4.3 のとおり、仕組みが同じ入口を呼ぶ。`restoring` のときは、休止の表示だけ。

## 9 接続と門（NFR2.30、NFR1.52、NFR7.43、NFR7.47）

### 9.1 接続の数え方（U7 から写した内訳に U8 を足す。未測定の見積もり）

| 区分 | 最大 | 出どころ |
|---|---|---|
| 書き込み（共通の門。確定専用の 6 席を含む） | 8 | U5 から U7 の設計 |
| 暦（`CalendarGate`） | 6 | 同上 |
| 掃除（U5 の `SweepThrottle`。U2 の写真の掃除は、休止の間だけ飛ばす以外は今の動きのまま。4.5） | 1 | 同上。U8 は掃除の間引きを変えない |
| 担当者のログインの確かめ | 2 | 同上 |
| **U7 までの最悪** | **17** | 20 本のうち 3 本が残る |
| **U8: 1 日 1 回の処理の短い取引**（期限の消去、掃除。枠の中。同時に 1 本） | **+1 → 18** | 要件の最悪 18 本。`MaintenanceGate` は置かず、**単一のスレッド**が同時に 1 つを守る。U5 の掃除とは別に数える（`SweepThrottle` は 30 秒に 1 回で、ログイン、保存、確定のたびに動く別の取引） |
| **残り** | **2** | U5 の履歴、下書き、S6、S9、U6、U7 の `StaffReadGate`（最大 2）、**U8 の `requestErasure`（`ErasureGate` の 2 席。取引の間だけ）**を共有する |

**既存の命令の接続の集まり（レビュー R-06 (b)）**: 実コードの `DatabaseConfiguration` は、`checkSchema` が真なら `ConnectionPools.main`（20 本、最小待機 2）、偽なら `migration`（5 本）を作る。`check-orders`、`check-data`、`create-admin` ほか、`checkSchema` が真の命令は、今は命令の JVM でも 20 本の集まりを作る。U8 は、`CommandLine` の命令の表に集まりの種類を持たせ、次のとおりに選ぶ（`DatabaseConfiguration` の選び方を、`bouquet.database.pool` の設定値 `main`、`command`、`migration` で直す。画面の起動は `main`）。

| 命令 | 使い手 | 集まり |
|---|---|---|
| 画面を動かす仕組み | `app` | `main`（20 本） |
| `migrate`、`migrate --pending` | `owner` | `migration`（5 本。Flyway が同時に使う） |
| `check-orders`、`check-data`、`create-admin`、U1 から U7 の既存のそのほかの命令（`checkSchema` が真） | `app` または `owner` | `command`（3 本、最小待機 0、`main` と同じ時間の上限） |
| `daily`、`restore-redo`（中の `check-orders` と消し直しを含む。同じ JVM の集まりを使い回す） | `app` | `command` |
| `restore-import`、`backup`、`status` | `owner`、`bouquet_backup`、なし | 集まりを作らない（直接の接続）。`restore-import` の移行の段だけ `migration` |

`restore-redo` の消し直し（期限の消去と求めの続き）は、順に 1 つずつ動くので 3 本で足りる。これで、通常の最大の見積もり（29 本）が、命令の JVM が 20 本の集まりを作る場合の崩れ（20 + 20 = 40 本）を避けられる。試験: 命令を動かしながら `pg_stat_activity`（`application_name`）で、命令の JVM の接続が 3 本を超えないこと。

枠の外の直接の接続（`bouquet_app` と `bouquet_backup`。`pg_stat_activity` の `application_name` で区別する）:

| 区分 | 本数 | 持つ時間 |
|---|---|---|
| 動いているかの確かめ（`bouquet-health`） | 1 | 常時（U1） |
| 勧告ロック（`bouquet-daily-lock`） | 1 | 処理の間（最大 60 分） |
| 控えの作成（`bouquet-backup`。時点の印の保持と `pg_dump`） | 2（上限 3） | 作る間（約 1.5 から 3.5 分） |
| 手元の命令の JVM（`bouquet-command`） | 3 | 命令の間。**`ConnectionPools.command`（3 本）を足す**（枠 20 本の集まりを作らない。仕組みと命令の 2 つの JVM が 40 本を持つ危険を作らない） |
| 戻す手順の `pg_restore -j 2`（`bouquet-restore`） | 3 | 仕組みを止めている間だけ |

保存場所の `max_connections`（50）に対して、**通常の最大**: 枠 20 + 動いているかの確かめ 1 + 勧告ロック 1 + 控えの作成 2 + `./bouquet daily` の JVM 3 + その勧告ロック 1 + `status` 1 = 29（余裕 21。`superuser_reserved_connections` の 3 を引いても収まる）。戻す手順の間は仕組みが止まっている（枠 20 本がない）ので、さらに余裕がある。

**社内 10 人と得意先 50 人の通しの負荷での最悪の重なり**: U7 の最悪 17 本の上に、昼の追い付きの 1 日 1 回の処理の 1 本（18）と、`requestErasure` の 2 本が重なると、20 本を使い切る。実際には、これらが同時に起きる見込みは小さい（1 日 1 回の処理は 2:00。昼の追い付きは、起動のときの 1 回。`requestErasure` は年 100 件、1 件 0.5 秒。残りの 2 本の占有の期待値は、U7 の読み取りの 0.03 席、U5 の履歴などを合わせて 0.2 席未満の見積もり）。重なっても、**接続の待ち 5 秒（`lock-timeout`、原因 `connection`）で断られるだけで、何も壊れない**。確かめは、接続待ちの 95% が 0.5 秒以内（NFR 1.46 と同じ基準）を通しの負荷で測り、使用中の最大が 18 本を超えないことを `pg_stat_activity` と接続の集まりの計測で記録する（NFR1.52）。

### 9.2 門（`ErasureGate`）

| 入口 | 通る門 | 備考 |
|---|---|---|
| `requestErasure`、`resumeErasureOfCustomer` | `ErasureQueue`（得意先ごと）→ `ErasureGate`（`ConcurrencyLimit(2)`。**待ちは呼ぶ側が渡す残りの時間**） | 共通の門（`runChangingStock`）と `StaffReadGate`、`CalendarGate` は通らない。取引の間だけ接続を 1 本（残りの 2 本の側）持つ。**席を取ってから接続を取る**（接続を持ちながら席を待たない。U7 と同じ） |
| `resumeStalledRequests`（起動、1 日 1 回） | 同じ | 待ちきれたものは飛ばす |
| 期限の消去、掃除（1 日 1 回） | 門を通らず、単一のスレッドが同時に 1 つ | 枠の中の 1 本 |
| 控えの作成、戻す手順 | 勧告ロックと、枠の外の直接の接続 | |

`ConcurrencyLimit` に、`run(Duration wait, Supplier<T> work)` を足す（`run(Supplier)` は、既定の待ちでこれを呼ぶ。既存の動きは変えない）。`WaitBudget` は、`deadline = now + 5 秒` を持ち、`remaining()` を返す小さな値。

### 9.3 退き道（足りないとき。この順）

(a) 期限の消去の区切りの間に、接続の使用中が 18 本以上のとき、1 秒ずつ最大 30 秒まで譲って待つ（2:00 のため通常は起きない。30 秒で進むので、処理は止まらない）。(b) 区切りの件数を下げる（NFR1.50。1,000 → 500 → 250）。(c) 枠を 22 本にする（`max_connections` に収まる。U5 の接続の設計を NFR Design に戻して直す）。(d) `ErasureGate` の席を 2 から 1 にする（求めの同時の数を 1 件に。待ちは 5 秒のまま）。(e) 本人に相談する（基準の見直し）。

### 9.4 待ちの一覧

| 待ち | 上限 | 出どころ |
|---|---|---|
| 同じ得意先の順番待ちと門（合算） | 5 秒 | NFR7.43 |
| 確定の途中の得意先の停止 | 10 秒（5 秒 × 2） | NFR7.43 |
| 受注の行のロック（消す取引、操作の取引） | 3 秒（`lock_timeout`。取引の中で短くする）、U1 の接続の初期値は 5 秒 | NFR7.47 |
| 取引の中の文 | 4 秒（消す取引）、5 秒（区切りの取引）、U1 の初期値は 10 秒 | NFR1.49、NFR1.50 |
| 接続の待ち | 5 秒（U1 のまま） | NFR7.47 |
| 控えの作成 | 10 分 | NFR1.53 |
| 勧告ロックの接続 | 処理の間（最大 60 分で警告） | NFR1.57 |

## 10 表の変更 V8 と戻し、導入（NFR14.11、NFR14.12、NFR14.15）

### 10.1 V8 の内容

U1 から U7 の表と列は変えない。**何度行っても同じ結果の形**で、次を作る（`V8__privacy_and_backup.sql`）。

```sql
-- 仕組み全体の状態（1 行）。休止中かと理由。
CREATE TABLE IF NOT EXISTS service_state (
  service_state_id text PRIMARY KEY CHECK (service_state_id = 'service'),
  is_suspended     boolean     NOT NULL DEFAULT false,
  reason           text CHECK (reason IN ('restore-redo')),
  changed_at       timestamptz NOT NULL DEFAULT now(),
  CHECK (is_suspended = (reason IS NOT NULL)));
INSERT INTO service_state (service_state_id) VALUES ('service')
  ON CONFLICT (service_state_id) DO NOTHING;   -- 休止の行が残っていても書き換えない
GRANT SELECT, UPDATE ON service_state TO bouquet_app;
-- 操作の記録は、個人情報の列だけを更新できる（追記だけを保つ。BR 7.2）。
GRANT UPDATE (personal_content, anonymized_at) ON operation_entry TO bouquet_app;
```

- 部分索引 4 つは、すべて `CREATE INDEX IF NOT EXISTS`（scalability-design.md の 3）: `shop_order_unerased_shipped_idx`、`shop_order_unerased_other_idx`、`operation_entry_personal_order_idx`、`operation_entry_personal_customer_idx`。
- `bouquet_backup`: `DO` のブロックで、存在しなければ作る（`CREATE ROLE bouquet_backup LOGIN CONNECTION LIMIT 3 NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION`）。`GRANT pg_read_all_data TO bouquet_backup`、`GRANT CONNECT ON DATABASE bouquet TO bouquet_backup`（保存場所の名前は `current_database()` で引く。固定の文字列を書かない）。`ALTER ROLE bouquet_backup SET idle_in_transaction_session_timeout = '900s'`（時点の印を持つ取引が、15 分を超えて残らないようにする安全の策）。**パスワードは移行のファイルに書かない**。`afterMigrate.sql` が、Flyway の置き換えの値（環境の `DB_BACKUP_PASSWORD`）で、毎回 `ALTER ROLE ... PASSWORD` を行う（security-design.md の 7）。
- `HealthProbe` の読み取りの一覧に `service_state` を足す（表を足すので。U5 が `shop_order` を足したのと同じ）。確かめ専用の 1 本の、1 つの文にまとめる（文の時間切れ 1 秒は変えない）。

**なぜ何度行っても同じ形が要るか**: `pg_restore --clean` が落とすのは控えに入っている物だけ。U8 より前の控え（`upgrade` の写し、一覧のない古い控え）を戻すと、`service_state`、部分索引、`bouquet_backup` は残ったまま、`flyway_schema_history` だけが 7 に戻り、V8 がもう一度動く。素の `CREATE TABLE` では、ここで移行が失敗する。

### 10.2 索引の作成の費用と、上げる間の前提

受注と操作の記録（約 300,000 行）への部分索引の作成は、作る間、その表への書き込みを待たせる。ローカル 1 台で数秒から十数秒の見積もり（未測定。U7 の V7 と同じ前提）。**アプリを止めてから上げる**（`./bouquet upgrade` は、表の変更の前に仕組みを止める。U7 の NFR 14.10 と同じ運用）。`CREATE INDEX CONCURRENTLY` は、Flyway の取引の中で使えないので使わない。

### 10.3 戻しと上げ直し（NFR14.11、NFR14.12）

| 場面 | 設計 |
|---|---|
| U7 の版へ戻す（`./bouquet rollback`） | 索引と `service_state` は、U7 の版が使わないので、そのまま残してよい（落としても動く）。個人情報を消した結果（空の列）は、戻しても元に戻らない（元の値は失われている）。`docs/operations.md` に書く |
| **戻す前の確かめ（NFR14.12）** | `rollback` は、**今の版（U8）の命令** `rollback-check`（`StatusMain` の軽い起動。印と `ledger/erasure/` だけを読む）を先に行い、(1) 戻す途中の印がある、(2) 終わっていない求め（`checking`、`executing`）か、得意先が使えないまま止まった求め（`declined` で得意先が使えない）がある、のどちらかなら、**戻さずに、先に済ませる手順（`./bouquet restore --continue`、S9 の「もう一度行う」、`./bouquet daily`）を示して終わる**（U7 の版は、止まった求めの続きを知らず、得意先が使えないまま残るため）。指定 `--force-rollback`（名前は仮）があるときだけ、戻し、その旨を `daily-run.json` ではなく動作の記録（`rollback.forced`）に残す |
| U7 の版が、空の氏名と住所で動く | U5 から U7 の画面は、消去済みの値（空の氏名、住所）で例外を出さない（NFR 14.8 から NFR 14.10 と合わせて確かめる。U8 の版で C4、S6、S7、S11 が示す表示は、U7 の版でも壊れない） |
| **U8 より前の控えを戻した後に V8 が再び動く** | `EighthMigrationTest` に、「U7 の版の控え（V7 まで）を `pg_restore --clean` で戻してから、U8 の移行を行う」を足す（V8 の物が残ったまま `flyway_schema_history` が 7 に戻る状態）。移行が失敗せず、`service_state` の行（休止の行が残っていた場合は、その値のまま）、部分索引、`bouquet_backup`、権限が揃うこと。休止の行が残ったときの動きは、4.1 の「印なし、表が休止」（休止のまま `status` に示す）になることも確かめる |
| 完全に戻す（V8 の物を落とす） | 手順書の手順（`DROP INDEX`、`DROP TABLE service_state`、`REVOKE UPDATE (...)`、`DROP ROLE bouquet_backup`、`flyway_schema_history` の 8 の行を消す）。`docker/test/bouquet-test.sh` で、上げる、戻す、完全に戻す、上げ直す、移行を 2 回行うを通す（`EighthMigrationTest`）。使い手の作成が 2 回目の移行で重ならないこと |

### 10.4 入れ物と上げる流れ（NFR14.14、NFR14.15）

- **`Dockerfile`**: 土台の入れ物の最後の段に、PostgreSQL の公式の配布元（PGDG。`apt.postgresql.org`）の署名の鍵を `signed-by` で固定して追加し、`postgresql-client-18` を入れる（版は 18 に固定。入れた後、`pg_dump --version` が 18 であることを確かめる行を `RUN` に足す）。`USER 10001` の前に行う（`apt` は管理者）。入れた道具は `pg_dump`、`pg_restore`、`nice`（土台に既にある）。大きさは約 30 MB から 50 MB 増える（未測定）。
- **取りに行けないとき**（インターネットにつながらない、配布元が応答しない）: `./bouquet upgrade` は、入れ物の作成で失敗し、「版は上げていません。」と示して終わり、前の版のまま動く（前の版の入れ物はそのまま使える）。道具の版は固定し、保存場所の版を上げるとき（`postgres:18.7` の大きな版）の見直しを `docs/operations.md` に書く。
- **`./bouquet upgrade` の流れ**: (1) `.env` に `DB_BACKUP_PASSWORD` がなければ足す（0600 のまま）。(2) 新しい版の入れ物を作る（取れないときは、ここで止まる）。(3) 表の変更があるときだけ、`ops` の役目（持ち主の使い手）で `backup --kind upgrade` を行う。取れなければ、上げない（今のとおり）。(4) 仕組みを止めて、表を変え、起動する。`KEPT_BACKUPS` と、シェルの `back_up`（`compose exec db pg_dump`）は廃止する。
- **既存の `backups/` の写し**（一覧のない `.dump`）: 名前の日付で 30 日の判定に入り、戻せるが、件数の確かめを省いて警告する（D21）。
- **`./bouquet setup`**: `DB_BACKUP_PASSWORD` も作る。`backups/`、`ledger/`、`ledger/erasure/` を `umask 077` で作る。

## 11 日本時間と時計（NFR15.9）

| 項目 | 設計 |
|---|---|
| 時計 | 差し替えられる `Clock`（`SharedConfiguration`）。「今日」は `LocalDate.now(clock.withZone(ZoneId.of("Asia/Tokyo")))`（`BusinessCalendar`。U5 から使っている）。保存場所は UTC のまま（`compose.yaml` の `timezone=UTC`、接続の `SET TIME ZONE 'UTC'`）。入れ物の時刻帯に頼らない |
| 日本時間で決めるもの | 期限の日（`RetentionCutoff`）、控えの名前の日付と時刻、同じ日の daily の判定、控えを消す日数（作った日に 30 日）、求めの記録を消す日数（終えた日に 31 日）、1 日 1 回の処理の時刻（2:00）と追い付き（`lastStartedAt` の日）。求めの `on` の日付も日本時間（`at` は UTC の時刻） |
| 境目のテスト（時計を差し替える） | UTC の 14:59:59 と 15:00:00（日本時間の 23:59:59 と 0:00:00）、期限の日と翌日、うるう日（2 月 29 日）、1 年の日、30 日と 31 日、2:00 の前後、処理の途中で 0 時をまたぐ（処理の最初に今日を決めるので、区切りどうしで期限が変わらない）。入れ物の時刻帯を UTC と日本時間の両方にして、結果が同じであること |
| 0 時またぎの画面 | 消去済みの判定は、列の値（`anonymized_at`）で行い、時刻に頼らない。古い画面から、期限の消去を前提にした表示の食い違いが出ない |

## 12 二重の更新と版（NFR8.10）

- 「消す」は、画面が見せた得意先の版を付けて送り、順番待ちの後に、今の版と比べる。違えば `changed-by-other`（画面を最新に直す）。得意先の版は、停止、解除、消去のたびに 1 進める（U5 の BR 29.7）。
- **受注の版は、期限の消去でも、求めの消去でも進めない**（BR45.3）。開いている受注の画面は、個人情報が消えた後も、版が同じなので、保存の確かめは通る。消えた項目は元に戻らない（個人情報の項目を入れる操作はない）。
- テスト: 古い版で「消す」を押して断られる。期限の消去の後に、同じ受注の届け日の変更（開いていた画面の版）が成功し、個人情報が復活しない。

## 13 テスト（NFR13.10）

| 項目 | 設計 |
|---|---|
| 進め方 | TDD（`team.md`）。振る舞いごとに、失敗するテストを先に書き、通すコードを書き、整える。コードの行の 80% 以上。push の前に全部のテストが手元で通り、push の後に GitHub で同じ確認が動く |
| 純粋な部分（`privacy/calculation`、`ordering/calculation`。`calculationCoverage` の規則に入れて 95% 以上） | `ErasureProgress`（移れる先）、`ErasureRules`（形、件数の上限）、`LedgerLines`（行の読み取り、壊れの分類）、`LedgerRetention`（31 日と控えの比べ）、`ServiceStateRules`（印と表の組み合わせ。4.1）、`DailySchedule`（追い付き）、`BackupNames`、`BackupRetention`（30 日）、`RestoreGuards`（8.3）、`StatusRules`（警告の閾値。observability-design.md の 4）、`RetentionCutoff`（`ordering/calculation`） |
| 失敗の差し込み | テスト用の部品: (a) 保存の入口を包む失敗用の部品（`FailingStore`）、(b) ファイルの書き込みを失敗させる（`LedgerFaults`。権限、満杯、`force` の失敗）、(c) 止める点（`KillPoint`。P1 から P6 と、取引の中の点で、`Error` を投げて、処理を途中で捨てる。プロセスが死んだものとして扱う）、(d) 本物のプロセスの強制終了（`docker/test/bouquet-test.sh` から `docker compose kill -s KILL app`）。本物の保存場所（Testcontainers）と、本物のファイルを使う |
| `docker/test/bouquet-test.sh` の U8 の節 | 上げる、戻す、完全に戻す、上げ直す、移行を 2 回、控えを作って戻す、止める場所ごとの強制終了（取り込み、消し直し）、確かめの失敗の差し込み、休止の間の全入口（503）、1 日 1 回の処理の 2 つ同時、`rollback` の 3 つの場合（印あり、止まった求めあり、どちらもなし）、所要時間の測定（`ScaleData`）。U7 までの節を引き継ぐ |
| NFR と確かめの対応 | NFR7.41 は 2.3 と 2.5、NFR7.42 は 2.2 の P1 から P6、NFR7.43 と NFR7.47 は 2.4 と 2.6、NFR7.44 は 5、NFR7.45 と NFR7.46 は 3、NFR7.48 は 6、NFR7.49 は 4、NFR7.50 は 8、NFR7.51 は 8.6、NFR8.10 は 12、NFR9.14 から NFR9.17 と NFR9.22 は 7、NFR9.18 と NFR9.19 は 8、NFR9.20 と NFR9.21 は 3 と 8.4、NFR14.11 と NFR14.12 は 10.1 と 10.3、NFR14.14 と NFR14.15 は 10.4 |
