# U8 の論理部品

もと: `performance-requirements.md`、`security-requirements.md`、`scalability-requirements.md`、`reliability-requirements.md`、`observability-requirements.md`、`tech-stack-decisions.md`（TD-10 と確認の問い 4 件）、`functional-spec.md`、`contract-summary.md`（K2、K3、K8、K9、K11）、U7 の `nfr-design/logical-components.md`、同じ nfr-design の 5 つの設計（performance-design.md、security-design.md、scalability-design.md、reliability-design.md、observability-design.md）、U1 から U7 の実コード。

表記について: U1 から U7 の NFR と BR を引くときは、「NFR 7.36」のように空白を入れる（U8 自身の ID と区別し、センサーが上流の引用を孤立 ID と判定しないため。U7 と同じ形式）。

## 1 全体

U8 は、新しい業務の入口を 1 つ（S9 の「個人情報を消す」）と、画面の外の仕組み（1 日 1 回の処理、控えの作成、戻す手順、求めの記録、休止の旗）を足す。業務の部品は `privacy`（新しい）に置き、`accounts`、`ordering`、`operationlog` は K8、K9、K3 の契約の入口だけを足す。

```mermaid
flowchart TD
    subgraph 画面["社内の画面 (staffweb)"]
        EC["ErasureController\nGET/POST /customers/{id}/erasure\nPOST .../erasure/resume"]
    end
    subgraph 前段["web"]
        SF["ServiceStateFilter (順序 -200)"]
    end
    subgraph privacy["privacy (新しい)"]
        PP["PrivacyProtection (4 つの公開の入口)"]
        ES["ErasureService / ErasureQueue / ErasureGate / WaitBudget"]
        LG["ErasureLedger / LedgerFiles / RestoreMarkerStore / DailyRunStore"]
        RT["Retention / DailyRunner / AdvisoryLock"]
        BK["BackupService / BackupCatalog / BackupManifest"]
        RS["RestoreImport / RestoreRedo"]
        CALC["calculation: ErasureProgress ほか (純粋)"]
    end
    subgraph 契約["契約の入口 (足すだけ)"]
        ACC["accounts: suspendCustomer / anonymizeCustomer / suspendService / endAllSessions"]
        ORD["ordering: anonymizeOrders / advanceOrderNumberTo / RetentionCutoff"]
        OPL["operationlog: anonymizeEntries / 種類の登録"]
    end
    subgraph 手元["cli (画面なし)"]
        CMD["backup / daily / restore-import / restore-redo / status"]
    end
    SF --> EC
    EC --> PP
    PP --> ES
    ES --> LG
    ES --> ACC
    ES --> ORD
    ES --> OPL
    RT --> ES
    RT --> BK
    CMD --> RT
    CMD --> RS
    CMD --> BK
    RS --> ACC
    RS --> ORD
    PP --> CALC
```
<!-- テキストの代わり: 画面（ErasureController）は休止のフィルターを通り、PrivacyProtection の 4 つの入口だけを呼ぶ。privacy の中に、求め、求めの記録、期限の消去と 1 日 1 回の処理、控え、戻す手順、純粋な計算がある。K8、K9、K3 の契約の入口を呼ぶのは privacy だけ。手元の命令（cli）は画面を開かず、privacy の専用の入口を呼ぶ。 -->

## 2 部品の足しと受け持ち

| 部品 | 置き場所 | 受け持ち | 関わる設計 |
|---|---|---|---|
| `PrivacyProtection` | `privacy` | 公開の 4 つの入口（`previewErasure`、`requestErasure`、`listStalledRequests`、`resumeErasureOfCustomer`）と、専用の入口（`resumeStalledRequests`、`runDaily`、`runRetention`、`redoAfterRestore`。呼び元を制限）。担当者の確かめ | security-design.md の 1 |
| `ErasureService` / `ErasureQueue` / `ErasureGate` / `WaitBudget` | `privacy` | 求めの手順（2.2）、得意先ごとの順番待ち、同時 2 件の門、5 秒の待ちの予算 | reliability-design.md の 2 と 9 |
| `ErasureLedger` / `LedgerFiles` | `privacy` | 求めの記録の追記、読み方、得意先から求めへの対応表。ファイルの書き方（`force`、読み戻し、切り詰め） | reliability-design.md の 3 |
| `RestoreMarkerStore` / `DailyRunStore` | `privacy` | 印と 1 日 1 回の処理の記録（一時のファイルから名前の替え） | reliability-design.md の 3.2 と 4 |
| `Retention` | `privacy` | 期限の消去の区切りの取引（K8 と K3 を同じ取引で呼ぶ）、再試行 | reliability-design.md の 5 |
| `DailyRunner` / `AdvisoryLock` | `privacy` | 時計、追い付き、専用の単一スレッド、6 つの段、勧告ロックの直接の接続 | reliability-design.md の 6 |
| `BackupService` / `BackupCatalog` / `BackupManifest` / `BackupProcess` | `privacy.backup` | 控えの作成（時点の印、`pg_dump`、確かめ、一覧、名前の替え）、一覧の読み取り、30 日の消去、外の命令の起動 | reliability-design.md の 7 |
| `RestoreImport` / `RestoreRedo` | `privacy.restore` | 戻す手順（確かめ、印、戻す前の写し、取り込み、移行、消し直し、確かめ (a) から (f)） | reliability-design.md の 8 |
| `ServiceFlag` / `ServiceFlagInitializer` | `shared`（`ServiceStatus` の窓口）と `privacy` | 休止の旗（記憶の中）と、起動のときの決め方（印を先に、次に表） | reliability-design.md の 4 |
| `ServiceStateFilter` / `SuspendedPage` | `web` | 休止の共通の入口の守りと、休止中の画面（503） | security-design.md の 4、performance-design.md の 7 |
| `ErasureController` | `staffweb` | 確かめの画面、消す、もう一度行う（既存の `Confirmation` と `dialog.js` の作り） | security-design.md の 1、observability-design.md の 5 |
| `calculation` の純粋な部品 | `privacy/calculation`、`ordering/calculation` | `ErasureProgress`、`ErasureRules`、`LedgerLines`、`LedgerRetention`、`ServiceStateRules`、`DailySchedule`、`BackupNames`、`BackupRetention`、`RestoreGuards`、`StatusRules`、`RetentionCutoff` | reliability-design.md の 13 |
| `cli` の命令 | `cli` | `backup`、`daily`、`restore-import`、`restore-redo`（Spring の文脈を作る場合と軽い起動）、`status`（軽い主クラス `StatusMain`）、`ConnectionPools.command`（3 本） | performance-design.md の 9、reliability-design.md の 9.1 |
| `accounts` の足し | `accounts` | `suspendCustomer`、`resumeCustomer`、`anonymizeCustomer`（K9）、`suspendService`、`resumeService`、`endAllSessions`、`ServiceStatus` の実装。`service_state` の読み書き | contract-summary.md の K9 |
| `ordering` の足し | `ordering` | `listUnshippedOfCustomer`、`anonymizeOrders`（K8）、`advanceOrderNumberTo` | contract-summary.md の K8 |
| `operationlog` の足し | `operationlog` | `anonymizeEntries`（K3）、種類の登録（K11） | observability-design.md の 3 |
| V8 | `db/migration` | `service_state`、部分索引 4 つ、`bouquet_backup`、列の権限、`afterMigrate.sql` の足し | reliability-design.md の 10.1 |
| 入れ物と手順 | `Dockerfile`、`compose.yaml`、`bouquet` | `postgresql-client-18`、`app` の `backups` と `ledger`、役目 `ops`、`restore`、`redo`、`DB_BACKUP_PASSWORD`、`umask 077`、命令 3 つ以内の手順 | reliability-design.md の 10.4、security-design.md の 8 |

**手順の命令の数（NFR14.13）**: 動かす人が打つ命令は、控え `./bouquet backup`、戻す `./bouquet restore <控え>`（途中からは `--continue`）、状態 `./bouquet status` の **3 つ**。内部の段（`restore-import`、`restore-redo`）は `./bouquet restore` が順に動かす。

## 3 失敗の範囲と共有する資源

| 資源 | 共有する相手 | 失敗の範囲 |
|---|---|---|
| 枠 20 本の接続 | U1 から U7 | 最悪 18 本（reliability-design.md の 9）。足りなければ待ち 5 秒で `lock-timeout`。業務の操作を壊さない |
| `ledger/` と `backups/` | 仕組みと手元の命令 | 書けないときは、求めを始めず（`ledger-unavailable`）、控えは失敗として記録。業務は止めない |
| 勧告ロック | 1 日 1 回の処理、控え、起動の続き、手元の命令 | 取れなければ飛ばす。接続が切れれば自動で外れる |
| 休止の旗 | すべての入口 | 休止の間は、動いているかの確かめと静的な資源以外を 503。旗の誤りは安全の側（休止） |
| `bouquet_backup` | 控えの作成だけ | 読み取りだけ。失敗は控えの失敗にとどまる |
| 外の命令（`pg_dump`、`pg_restore`） | 控え、戻す手順 | 10 分、または失敗で止め、書きかけを消す。標準エラーは種類だけ記録 |

## 4 ArchUnit の規則と順のテスト

`ArchitectureTest` に足す（security-design.md の 1.1 を写す）。

1. `privacy` の外へ公開する型と入口は、`PrivacyProtection` の 4 つの入口と結果の型だけ。
2. 専用の入口は、`privacy`、`cli`、起動の追い付きからだけ呼べる。`staffweb`、`customerweb`、`web` は呼ばない。
3. `Accounts.suspendService`、`resumeService`、`endAllSessions`、K8 の `anonymizeOrders`、K3 の `anonymizeEntries`、K9 の `anonymizeCustomer`、`suspendCustomer`、`resumeCustomer`、`RestoreMarkerStore.clear` の呼び元は `privacy` だけ。
4. 要求の道の一覧を自動で作り、専用の入口の名前も同じ働きの道もないことを確かめる。休止の判定が、すべての入口の前の 1 か所にあることを、全入口を呼ぶテストで確かめる。
5. U8 の命令が `WebApplicationType.NONE` で動くこと。外の命令の起動が、引数の並びで、シェルを通さないこと。
6. 順のテスト: 得意先、受注（注文番号の順）の押さえの順（reliability-design.md の 2.4）。U5、U6、U7 の順と輪にならないこと。

## 5 実装の順（Code Generation への引き継ぎ。テストを先に書く）

1. **最初の測定**: Docker Desktop の共有ディレクトリでの `force` の時間と残り方、権限の報告（reliability-design.md の 3.5）。結果で `ledger/` の置き場所と NFR1.48 の基準を確定する。
2. 純粋な部品（`privacy/calculation`、`RetentionCutoff`）を、失敗するテストから。
3. V8（`EighthMigrationTest`。上げる、戻す、完全に戻す、上げ直す、2 回）。`ScaleData` の足しと実行の計画のテスト。
4. K8、K9、K3 の足し（呼び元の制限つき）。期限の消去の区切り（境目、冪等、失敗の差し込み）。
5. 求めの記録と求めの手順（P1 から P6、差し込み、同時の操作）。S9 の画面。
6. 休止の旗とフィルター、`HealthProbe`（`service_state`）。
7. 控えの作成と消去、`bouquet_backup`、`Dockerfile` の道具、`compose.yaml` の役目、`bouquet` の命令。
8. 戻す手順（取り込み、消し直し、確かめ、続き、`rollback-check`）。`docker/test/bouquet-test.sh` の U8 の節と所要時間の測定。
9. 1 日 1 回の処理（時計、追い付き、勧告ロック、6 つの段）。見守り（出来事、`status`）。
10. 画面と命令の出力の文言、アクセシビリティ（axe、Playwright）。`docs/operations.md`（個人情報が控えに残ること、番号の重なり、手順、受注が 1,000 件を超えた得意先を消す手順）。時計と起動で動く仕事を数え上げるテストと、`PhotoMaintenance` の休止中の飛ばし（reliability-design.md の 4.5）は、手順 6 の休止の旗と同じときに行う。

## 6 公開の前に見直すこと

security-design.md の 13 の一覧（控えの暗号化、保存先、役割、休止中の画面、求めの記録の置き場所、個人情報の閲覧の記録）を、U5 から U7 の一覧に足す。

## 7 確認の問い 4 件の扱い

`tech-stack-decisions.md` の表（調整役の暫定。最終の確認は事業責任者）に、設計での決めを足す。

| 問い | 設計での扱い | 設計に入れた箇所 | 残る限り |
|---|---|---|---|
| 1 期限の消去の遅れと処理の時刻 | 遅れを許し、2:00 のまま。通常の遅れは約 2 時間、1 日抜けると約 26 時間、PC の停止で次の起動まで。警告は 36 時間（`status`）。処理の後に、期限が過ぎて消していない受注が残っていれば警告 | reliability-design.md の 6.1、observability-design.md の 4 | 期限が過ぎた個人情報が、最長で次の起動まで読めることがある |
| 2 保存場所が読めない故障から別の控えで戻すときの注文番号の重なり | 読める場合は `orderNumberFloor` と表の最大の番号から連番を進めて防ぐ。読めない場合は重なり得ると `docs/operations.md` に書く | reliability-design.md の 8.6 | 控えの時点より後の番号が再び使われ得る |
| 3 消した個人情報が控えに 30 日残ること、控えの暗号化 | S9 には足さず、`docs/operations.md` に書く。暗号化せず、ディスク全体の暗号化（FileVault）を前提にする。`status` は権限の広がりを警告 | security-design.md の 10 | 30 日の間、持ち主の権限を持つ人は読める |
| 4 求めの記録の 1 求め 1 ファイル | 認める。ディレクトリ全体を 1 つの追記型の記録とみなす。1 ファイル 4 行以内、1 KB 以内。壊れの扱い（最後の行は捨て、途中は止める）を決めた | reliability-design.md の 3、scalability-design.md の 5 | 機能設計の「1 つの記録」の字面と違う（性質は同じ） |

人の判断が要る残りの点は、承認の場に残す（レポートにも挙げる）: (1) 1 人の得意先の受注 1,000 件の上限。上限は時間の見積もり（高い側 1.65 秒に対し 4 秒の上限）より保守的で、規模の目安（1 人最大 1,000 件）と同じ数。超えた得意先は、画面からも手元の命令からも消せない。**Code Generation の項目**: `docs/operations.md` に、超えた得意先のための手順（持ち主が手で行う手順）を足す。測って 4 秒に収まる件数が 1,000 より大きければ、上限を上げる。件数は求めの最初と、得意先を止めた後（`listUnshippedOfCustomer` と同じ段）の 2 回数える（reliability-design.md の 2.2 の段 4）、(2) `bouquet_app` への `operation_entry` の列の権限（要件の見落とし）、(3) `upgrade` と戻す前の写しを持ち主の使い手で作ること、(4) 戻す手順の終わりの順（表を先、印を後）、(5) 消す操作の役割（今は使える担当者のだれでも）。
