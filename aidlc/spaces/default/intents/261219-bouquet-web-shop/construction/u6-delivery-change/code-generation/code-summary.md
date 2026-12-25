# Unit ⑥ 届け日の変更と取り消し コード生成の要約

## Sources

- [scope] Workflow-selected scope: mvp
- 計画 `code-generation-plan.md`（35 手順）、`unit-test-instructions.md`、同じ単位の `functional-design/`、`nfr-requirements/`、`nfr-design/`、`infrastructure-design/`。

## 作ったもの

### 本体（src/main）

- `db/migration/V6__order_delivery_change.sql`: 表 `order_delivery_change`（受注の番号、変更の連番、変更前と後の届け日、担当者、時刻）。主キーは（受注の番号、連番）、新旧の日が同じなら拒む。`bouquet_app` には SELECT と INSERT だけ。
- `ordering/calculation/DeliveryChangeRules`、`DeliveryChangeOutcome`: 変更できるかの事前判定（受付済みか、同じ日か、範囲外か）、拒否への写像、近い 3 日の選び方、履歴の連なりの確かめ。
- `ordering/DeliveryChangeStore`、`DeliveryChangeReader`、`DeliveryChanges`、`BusyFailures` と値の記録（`OrderDeliveryChange`、`DeliveryChangeCheck`、`NearDate`、`DeliveryChangeGap`）。変更と取り消しは共通の門（`Transactions.runChangingStock`）で、品目（コード順）、受注の行の順に押さえる。押さえた品目の集合が使用予定の品目の集合と合わないときは IllegalStateException で全部を巻き戻す。
- `Ordering` に 5 つの入口（`checkDeliveryChange`、`suggestNearDates`、`listDeliveryChanges`、`changeDeliveryDate`、`cancelOrder`）と `deliveryChangeGaps`。
- `staffweb/OrderChangeController`、`OrderChangeView`、`templates/orders/order.html`（変更の欄、確かめの結果、近い日のボタン、取り消し、履歴の表）。
- 変更した既存の本体: `OrderStore.updateDelivery`、`StockPlanning.plannedItemsOf`、`DeliveryDates.rangeMessage`（`OrderConfirmation` から移した）、`OrderConfirmation`（`BusyFailures` を使う）、`HealthProbe`（履歴の表を読む）、`StaffWebConfiguration`（操作の種類 2 つ）、`OrderSearchController`、`SafeLocation`（`newDate`、`changed`、`cancelled`）、`cli/CheckOrders`（履歴のずれ）。

### テストと道具

- 単体: `DeliveryChangeRulesTest`、`BusyFailuresTest`、`SafeLocationDeliveryChangeTest`、`ArchitectureTest` の u6 の規則 3 つ。
- 結合: `SixthMigrationTest`、`DeliveryChangeHealthTest`、`OrderChangeOperationKindTest`、`DeliveryChangeTest`（16）、`DeliveryChangeConcurrencyTest`（9）、`DeliveryChangeLogTest`、`OrderChangeScreensTest`（3）、`CommandLineTest.checksDeliveryChangeHistory`。
- e2e: `OrderChangeScreenTest`（2 つ、2 つのブラウザ）。
- 速さ: `DeliveryChangePerformance`（`perfTest`）、`ScaleData` に履歴 11,150 件。
- `build.gradle.kts`: `calculationCoverage` に `DeliveryChangeRules` の行 95% の規則、`calculationTargetsExist` が内部クラスも見る。
- `docker/test/bouquet-test.sh`: U6 の区画（9 手順）、`docs/operations.md`、`contract-summary.md`（U6 が足した名前）。

## 変更した既存のテスト（期待値は弱めていない）

| ファイル | 変更 | 理由 |
|---|---|---|
| `DatabaseSchemaTest` | 表の数 22 から 23 | V6 が表を 1 つ足した |
| `CommandLineTest.migrates` | 移行の件数 5 から 6（`--pending` の出力、「表の変更を 6件」） | V6 が足された |
| `SecondMigrationTest` | 4 から 5 | V6 の分だけ移行の数が増えた |
| `ThirdMigrationTest` | 3 から 4 | 同上 |
| `FourthMigrationTest` | 2 から 3 | 同上 |
| `FifthMigrationTest` | 1 から 2 | 同上 |
| `Fixtures.clearBusinessData` | `DELETE FROM order_delivery_change` を足した | 履歴の外部キーが受注の削除を止めるため |
| `ArchitectureTest` | 層の規則で `ordering` から `operationlog` への依存を許した。規則 9、10 を `DeliveryChanges` だけ除いた形に狭めた。表示名を変えた | 操作の記録（K3）を `DeliveryChanges` だけが呼ぶため。他の経路には規則を保った。新しい規則 `historyStoreStaysInside` で履歴の表の使用者を限った |
| `ScaleData`（perfTest の資材） | 履歴の INSERT と件数 11,150 | 規模のデータの一部 |
| `SharedScreenTest.hasNoAccessibilityViolations`（e2e） | 画面ごとに、着いた画面の URL を待ってから題を読む確かめを足した。題が画面ごとに違う確かめは同じ | 荷が重いとき、遷移前の題を読んで落ちたため。確かめは強くなっている |
| `StaffAndLogScreenTest.registersMember`（e2e） | 戻る操作のあとの `page.content()` を、遷移の最中なら読み直す補助に通した。「パスワードが残らない」の確かめは同じ | 荷が重いとき遷移が長引き、「遷移の最中で読めない」で落ちたため |
| `DeliveryChangeLogTest`（U6 のテスト） | `waitMillis`、`txMillis`、`operation` の確かめを足した | 手順 22 の設計に合わせたため |
| `docker/test/bouquet-test.sh` の既存の U5 の区画 | 源を `copy_sources_of "$UNIT5"` にした | 今の源だと V6 が当たり、番号 5 だけを完全に戻す確かめが成り立たない |

## 結果（最後の確認）

- `./gradlew verify --rerun-tasks` が 1 回で通った（`logs/u6-verify4.txt`、20 分）: test 224/224、integrationTest 605/605、e2eTest 187/187。基準線は test 202、integrationTest 568 で、増えている（e2e の基準線は取れていない）。その前の 2 回（`logs/u6-verify2.txt`、`logs/u6-verify3.txt`）は、既存の WebKit の e2e が落ちた（原因は下の「e2e の揺れ」）。
- `docker/test/bouquet-test.sh`（`logs/u6-docker4.txt`）: 成功 333、失敗 0。
- 行の通過の全体: 93.81%（8,837 行が通過、583 行が未通過）。80% 以上。`calculationCoverage` は通った。`DeliveryChangeRules` は 100%（25 行すべて、95% の規則を満たす）。`DeliveryChanges` 97.2%。
- e2e の揺れ: 荷が重いとき、既存の 2 つの WebKit のテストが落ちた。(1) `StaffAndLogScreenTest` は、戻る操作の 300 ミリ秒後に `page.content()` を読み、遷移の最中で「Unable to retrieve content because the page is navigating」になった。遷移が落ち着くまで読み直すようにした（確かめる内容は同じ）。(2) `SharedScreenTest` は、画面の題を、遷移が終わる前に読み、9 画面の題が 2 種類になった。着いた画面の URL を待ってから読むようにした（確かめを足した）。どちらも荷が重いときだけ起き、直す前の再現はできていない。

## 開発者の記録の項目（手順 22）

設計に合わせた。`order.delivery-changed` と `order.cancel-completed` に `millis`、`waitMillis`（共通の門と接続の待ち）、`txMillis`（取引の中の時間）を足した。`order.change-rejected` に `operation`（`change` か `cancel`）を足し、待ちきれなかった失敗の `waited` を `waitedMillis` にした。`DeliveryChangeLogTest` が確かめる。`docs/operations.md` にも書いた。

## 速さ（perfTest -Punit=u6、各 3 回。負荷平均は始めに 15 から 29）

表は `tdd-evidence.md`。手順 28、29、30、31、33 は目標を満たした（`[x]`）。手順 32 は 3 回中 1 回しか通らず `[ ]` のまま。

- 手順 29（`txMillis`、`waitMillis`）: 変更の取引の中の平均 33 から 61 ms（95% は 42 から 90 ms）、取り消し 13 から 20 ms。`waitMillis` は平均 0.0 から 0.1 ms、95% は 0。見積もり（変更 0.05 から 0.09 秒、取り消し約 0.03 秒）より、変更は 3 回中 2 回が下、取り消しは 3 回とも下。
- 手順 31: テストが `StockPlanning` を包み、`judgeShipDate` と `judgeShipDates` を 2 秒遅らせた（指示の `judgeShipDates` だけでは、今の日が受けられる確かめの経路が遅れないため、2 つにした）。変更の取引の増えは 13 から 19 ms。本体のコードには何も足していない。
- 手順 32（`[ ]`）: 得意先 50 人と担当者 10 人。`lock-timeout` は 3 回とも 0。暦の門の待ちの最悪は 2,381、1,685、2,123 ms で、見積もり約 2.3 秒と合う（NFR1.31 の 2 秒を超えうる）。失敗の理由は、1 回目が変更 `txMillis` の 95% が 622 ms（500 ms 超）、3 回目が確かめの 95% が 2,579 ms（2 秒超）。他のプロジェクトも動く PC（負荷の平均 15 から 50）での値。
- 手順 33: 暦の門を埋めたとき、担当者の確かめの `millis` の 95% は 191 から 234 ms、`waitMillis` の 95% は 59 から 90 ms。確定の門を埋めたとき、変更と取り消しの共通の門の待ちは 95% が 19 から 43 ms（最大 227 ms）、`lock-timeout` は 0。

## 暫定の値と未確認

- 速さの値は共有の PC での値。静かな PC での再測定は未実施。特に手順 32 は、静かな PC で通るかが未確認（本人に相談する）。
- 得意先 50 人が同時にログインすると、パスワードの確かめの枠（U5）で 503 になることがあった。測定では、ログインを負荷の前に済ませた。
- 手順 34 の「最初の U6 の push で `container`（12 分）と `verify`（15 分）の時間を記録する」は、push の指示が無いため未測定。この PC の `verify` は 14 から 20 分かかった。
- 事業責任者への確認の状況、U7 と U8 への引き継ぎは、このステージでは確認していない。
