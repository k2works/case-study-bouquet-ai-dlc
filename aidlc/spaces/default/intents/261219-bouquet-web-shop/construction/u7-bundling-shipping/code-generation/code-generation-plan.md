# U7 コード生成の計画（結束と出荷）

## Summary

- Builds: 出荷日の受付済みの受注の結束指示、結束（入荷分を減らす）、出荷、出荷できず、出荷できずの月ごとの件数、S2 の知らせ 2 つ（S7 の画面、`Ordering` の入口 8 つ、`StockPlanning` の入口 2 つ、結束の列と社内の読み取りの門、V7 の索引 2 つ、`LotAllocator` などの計算 4 クラス、結束の整合の確認）。
- Touches: `ordering`（`Ordering`、新しい `Bundling`、`Shipping`、`CouldNotShipping`、`BundlingReader`、`StaffReadGate`、`BundlingLane`、`calculation` の 3 クラス）、`stockplanning`（`StockPlanning`、`calculation/LotAllocator`）、`operationlog`（操作の種類 3 つ）、`staffweb`（新しい `BundlingController`、`ShipmentNotices`、`FailureController`）、`web.SafeLocation`、`cli/CheckOrders`、`ScaleData`、`build.gradle.kts`（`calculationClasses`）、`docker/test/bouquet-test.sh`、`docs/operations.md`、既存の表の変更のテスト 5 つの期待値、新しい移行 `V7__bundling_shipping_indexes.sql`。`customerweb` は変えない。`HealthProbe` は変えない（決め）。
- Tests: 小さなテスト（計算 4 クラス、`SafeLocation`、ArchUnit）、つないだテスト（`SeventhMigrationTest`、結束と出荷と出荷できずの取引、全部かゼロの差し込み、同時実行、門と接続、S2 の並列の読み取り、`CheckOrders`）、ブラウザのテスト（S7 の通し）、速さの測定（`-Punit=u7`、各 3 回以上）、入れ物での 10 手順。
- Adds: 0（新しい表も列もない。索引 2 つは NFR2.24 と NFR2.25 が求める）。設計書の仮置きと測っていない見積もりは `## Assumptions` に列挙している。

もと: `functional-design/`（BR40.1 から BR44.3、`functional-spec.md`）、`nfr-requirements/`（NFR1.38 から NFR15.8 の 47 件）、`nfr-design/`（`logical-components.md` 5 の実装順、レビューで確定した直しを含む）、`infrastructure-design/`（`infrastructure-specification.md`、`monitoring-design.md`、`cicd-pipeline.md`、レビューで確定した直しを含む）。U5 と U6 の同じ形の計画（`u6-delivery-change/code-generation/code-generation-plan.md`）と、実コード（`Ordering`、`StockPlanning`、`Transactions`、`CalendarGate`、`DeliveryChanges`、`TodayWork`、`CheckOrders`、`ScaleData`、`docker/test/bouquet-test.sh`）を確かめて書いた。この計画は、承認されるまでコードを書かない。

表記について: U5 と U6 の NFR と BR を引くときは、「NFR 7.30」のように空白を入れる（U7 自身の ID（BR40.1 から BR44.3、NFR1.38 から NFR15.8、AC7.x.x）と区別するため。U6 と同じ形式）。

## 承認すると、この PC に入るもの

- 新しい依存はない。`gradle.lockfile` は変わらない。新しい入れ物、命令、口、秘密の値、表、列もない。`bouquet` の命令は変えない。
- データベースには、索引が 2 つ増える（`shop_order_could_not_ship_idx`、`stock_change_order_idx`。`./bouquet upgrade` を本人が動かしたときだけ。アプリを止めて上げる。この計画の作業中は、動いている仕組みとそのデータに触らない）。
- `docker/test/bouquet-test.sh` は、U6 のコミット `c5589d8` を `git archive` で取り出し、捨てる場所で動かす。U6 の節も、U6 のコードに固定する（手順 1）。この PC で動いている仕組みには触らない。
- `ScaleData`（測定のたびに作って捨てる規模のデータ）は、使用予定の削除（109,500 行から 27,300 行）と、受付済みの追加（100 件）、結束の行 約 25 万行を足す。U3 から U6 の測定の入力が変わる（手順 29、36 で比べる）。

## 前の段階の指摘を、ここで解決する

| 指摘 | 決めたこと | 手順 |
|---|---|---|
| インフラ設計 R-01: U6 の節が `copy_sources` のままで、V7 を足すと「完全に戻す」で崩れる | 最初の手順で、U6 の節を `copy_sources_of "$UNIT6"` に切り替え、`UNIT6=c5589d8` を足す | 1 |
| インフラ設計 R-02: `ScaleData` の結束の行の数え方 | 単品 100 種 × 4 入荷分（`LOAD-B-`）、材料 1 行を 3 入荷分に分けて約 25 万行、`LOAD-T-` は 100 種 × 3。1 受注 約 10 行の式を正とする。件数の表は `order_number IS NOT NULL` で数える | 29 |
| インフラ設計 R-03: 不変条件の `received` と `initial` | 「残り = 入荷した本数 + 在庫の増減の合計（`received` と `initial` を除く）」に統一する | 3、12、29、30、31 |
| インフラ設計 R-04: `calculationClasses` の足す順序 | クラスを作る変更と同じ手順で、その名前を足す（まとめて先に足さない） | 4、5、6 |
| インフラ設計 R-05: `ScaleData` の退き道 | 追加 100 件だけを測定のテストへ移す。使用予定の削除は残す | 29、36 |
| インフラ設計 R-06: `check-orders` の (3)(4) と 400 日の限り | `shop_order` と結合し `CHECK-` を除く。400 日に限る場合は (4) を限らない | 28 |
| インフラ設計 R-07: `HealthProbe` の理由 (3) は未確認 | `HealthProbe` は変えない。権限は Code Generation で確かめて `code-summary.md` に残す | 12（確かめ）、30、38 |
| NFR 設計 R-01: S2 の読み取りが並列で 1.5 秒の打ち切り | `readShipmentSummary` を 1 回の席と接続にまとめ、`SingleFlight` で 2 秒共有する。S2 の失敗は `todo.source-failed`（`cause = timeout`） | 11、18、24、26 |
| NFR 設計 R-03: 順のテストは初回の押さえだけ | `first = true` の印で、初回の押さえだけを数える（`removePlannedUses` の再押さえは数えない） | 17、27 |
| NFR 設計 R-04: 日付が過ぎた、まだ来ていない | `date-passed` と `not-yet` で文言を分ける | 5、12、23 |
| NFR 設計 R-05: 結束の最悪の待ち 約 15 秒 | 列 5 秒 + 共通の門 5 秒 + 単品 5 秒。画面は、どの待ちでも「混み合っています」を返す | 13、18、33 |
| NFR 設計 R-06: 日付の境目で受付済みが増える | 再試行できる拒み（`changed-by-other`）にする。内部の失敗にしない | 13 |
| NFR 設計: `StaffReadGate` は要件の 3 席でなく 2 席 | 2 席。待ち 3 秒 | 10、18 |

## 作り方の決まり

- U1 から U6 のテストは、通ったまま保つ。直した既存のテストは、理由とともに `tdd-evidence.md` に残す。**既存の期待値を弱めて通さない**（直すのは、番号 7 を足したことで増える件数だけ。手順 3）。
- 手順ごとに、失敗するテストを先に書き、失敗した出力を `tdd-evidence.md` に保存する（赤）。次に通すだけのコードを書き、結果を保存する（緑）。最後に整える（整え）。
- 計算の部分（`bouquet.stockplanning.calculation`、`bouquet.ordering.calculation`）は、保存、画面、時計を知らない。時計は渡す。結果の型は内部型にせず、同じパッケージの独立した型にする。
- 層の規則（ArchUnit）は、U6 のものを保ち、U7 の規則を足す（手順 27）。
- 接続の設定、共通の門の値（8 席、待ち 5 秒）、暦の門（6 席、3 秒）、確定専用の門（6 席）、接続（20 本、待ち 5 秒）、`lock_timeout` 5 秒、`statement_timeout` 10 秒は変えない。U7 が足す値は、結束の列（1 席、5 秒）、`StaffReadGate`（2 席、3 秒）、結束の件数の上限（測るまで 100。1 か所の定数）、S2 の読み取りの取り置き（2 秒）だけ。
- 公開前の見直し（HTTPS、回数の制限、`Sec-Fetch-Site` の確かめ、署名、保存時の暗号化）は作らない。
- **測定のきまり（手順 32 から 36）**: 各測定は **3 回以上**動かし、各回の値と**平均**を `tdd-evidence.md` に残す。負荷（通しの負荷、共通の門の測定）は、各回の値と平均を残す。目標は 3 回すべてで満たしたときだけ `[x]` にする。1 回でも満たせなければ `[ ]` のまま、未達の値と回ごとの値を `tdd-evidence.md` と `code-summary.md` に記録し、直して測り直すか、本人に相談する。基準を変えて通さない。測っていない見積もりが外れたときは、外れた値と直した内容を残す。
- 手順の書き方: 赤（先に書くテスト）、緑（通すコード）、整え、対象（ファイル）、完了条件、追跡（BR、AC、NFR の番号）。
- コミットと push はしない（本人の指示まで。`pure-aidlc` だけ）。`audit/` と `aidlc-state.md` は触らない。手順の箱を `[x]` にするのは、完了条件を確かめた後だけ。

## 手順

### 土台

- [x] Step 1: U6 の節を U6 のコードに固定し、基準線を取る
  - 赤: `docker/test/bouquet-test.sh` に `readonly UNIT6=c5589d8`（直前に「# Unit ⑥ を終えたときのコード。」）を足す。U6 の節（「Unit ⑤ の版から Unit ⑥ に上げる」。1057 行付近）の `copy_sources` を `copy_sources_of "$UNIT6"` に切り替える（直前に「# Unit ⑥ の源で上げる。今の源では、番号 7 の表の変更も当たり、番号 6 だけを完全に戻す確かめが成り立たない。」の 1 行。U4 と U5 の節と同じ形）。切り替え前に、現在のコードで `docker/test/bouquet-test.sh` を一度動かし、通った数と走った時間を基準線として記録する（`container` の時間の元。未測定を埋める）。
  - 緑: 切り替え後に、もう一度動かし、U6 の節の確かめ（版の数 3、写しの数、履歴の件数）が基準線と同じ結果になることを確かめる。`./gradlew test`、`integrationTest`、`e2eTest` の通ったテストの数を基準線として記録する（`tdd-evidence.md`）。
  - 整え: コメントの言い回しを U4 と U5 の節にそろえる。
  - 対象: `docker/test/bouquet-test.sh`、`tdd-evidence.md`。
  - 完了条件: 切り替え後も U6 の節までが通る。基準線の数が記録される。
  - 追跡: NFR14.10（上げる、戻す、完全に戻すの確かめの前提）、NFR 14.9。
- [x] Step 2: 契約の足し、`u7` の印、操作の種類 3 つ
  - 赤: 操作の種類の一覧に `order.bundled`、`order.shipped`、`order.could-not-ship` がないことで落ちるテスト（`OrderChangeOperationKindTest` と同じ形の `BundlingOperationKindTest`。`@Tag("u7")`。これが最初の `u7` のテストで、`./gradlew test -Punit=u7` が動くようになる）。内容に注文番号と結果の言葉だけが入り、氏名、届け先、メッセージが入らないこと（NFR4.14、NFR10.33）。
  - 緑: 契約の要約（`contract-summary.md`）の K8 に、U7 の入口 8 つ（`getBundlingInstruction`、`bundleOrders`、`shipOrders`、`markCouldNotShip`、`countCouldNotShipByMonth`、追加の `listBundledOrders`、`readShipmentSummary`、`bundlingGaps`）を `added_by: U7` で、各入口の拒み（`lock-timeout`、`invalid-input`、`materials-not-available` など）つきで書き足す。K5 に `planLotAllocation`、`consumeLotsForBundling` を足す。K3 に操作の種類 3 つを足す。K10 の失敗の種類 `shipment-unrecorded`、`shipping-count` を書く。`StaffWebConfiguration` の `registerOperationKind` に 3 つを足す。
  - 整え: 契約の要約の用語を、既存の書き方にそろえる。
  - 対象: 契約の要約、`operationlog` の登録、`StaffWebConfiguration`、`src/test/...`。
  - 完了条件: 追加したテストが通り、U1 から U6 のテストが通ったまま。
  - 追跡: BR40.4、BR44.1、NFR10.33、NFR4.14、NFR7.35。

### データ

- [x] Step 3: 移行 V7、`SeventhMigrationTest`、既存の表の変更のテストの期待値
  - 赤: `SeventhMigrationTest`（`@Tag("u7")`）。版 6 まで上げた状態から `migrate()` が 1、続けて 0。表の一覧（23 表）と列と `bouquet_app` の権限が変わらないこと。`shop_order_could_not_ship_idx`（`(could_not_ship_on, order_number) WHERE status = 'could-not-ship'`）と `stock_change_order_idx`（`(order_number) WHERE order_number IS NOT NULL`）が `pg_index` で有効（`indisvalid`）で、部分の条件が決めのとおり。V7 の後で U6 の版のテストが通ること。索引を落とした後で `check-orders` が正しい結果を返すこと（手順 28 で確認用が入った後に通る。ここでは落とした後も U6 の確認が通るところまで）。規模のデータ（手順 29 の後）で上げる時間を測って記録する。既存の `SecondMigrationTest` から `SixthMigrationTest` の `migration.migrate()` の戻りの件数の期待値（5、4、3、2、1）が、V7 を足すと 1 ずつ増えて落ちることを確かめる（赤）。
  - 緑: `V7__bundling_shipping_indexes.sql` を書く（索引 2 つだけ。表、列、権限は触らない。`CONCURRENTLY` は使わない）。既存の 5 つのテストの期待値を **6、5、4、3、2** に直す（`SecondMigrationTest` 5 から 6、`ThirdMigrationTest` 4 から 5、`FourthMigrationTest` 3 から 4、`FifthMigrationTest` 2 から 3、`SixthMigrationTest` 1 から 2）。理由を `tdd-evidence.md` に書く（番号 7 の追加で、版指定の後の `migrate()` が適用する件数が 1 増えるため）。`DatabaseSchemaTest` の表の一覧は変えない。
  - 整え: 他の移行の書き方（コメント、名前）にそろえる。
  - 対象: `src/main/resources/db/migration/V7__bundling_shipping_indexes.sql`、`src/integrationTest/.../SeventhMigrationTest.java`、既存の 5 つのテスト。
  - 完了条件: `SeventhMigrationTest` と U1 から U6 の移行のテストが通る。直したのは件数の期待値だけ（弱めていない）。
  - 追跡: NFR14.10、NFR2.24、NFR2.25。

### 計算

- [x] Step 4: `LotAllocator`（入荷分の割り当て）
  - 赤: 入荷日の古い順に割り当てる。受注を注文番号の順に 1 本の流れで処理し、**足りない受注は何も使わず飛ばす**。商品をまたぐ（同じ単品を使う受注の間で入荷分を取り合う）。複数の入荷分にまたがる分け方。期限が来た日の当日を使える分に含める（仮置き）。期限を過ぎた分を使わない。同じ入力で同じ結果。足りない単品と不足の本数を返す。受注 100 件 × 材料 5 行の入力で 0.02 秒以内（見積もり。測るのは手順 33）。
  - 緑: `bouquet.stockplanning.calculation` に `LotAllocator`（静的な関数。時計は渡す）と、独立した結果の型（`LotAllocation` と不足の型）を作る。`build.gradle.kts` の `calculationClasses` に `bouquet.stockplanning.calculation.LotAllocator` を**この手順で**足す（クラスと同じ変更。先に足さない）。
  - 整え: 結果の型は内部型にしない。`$*` の規則が内部型を見落とさないことを確かめる。
  - 対象: `src/main/java/bouquet/stockplanning/calculation/`、`src/test/.../LotAllocatorTest.java`、`build.gradle.kts`。
  - 完了条件: 通る。`LotAllocator` のクラス単位の行の通過が 95% 以上（`calculationCoverage`）。
  - 追跡: BR40.2、BR40.3、NFR7.39、NFR13.9、NFR1.39。
- [x] Step 5: `BundlingRules`、`BundlingInstructionRules`、`MonthlyCounts`
  - 赤: `BundlingRules`: 対象の件数（1 件以上、**上限は 1 か所の定数。測るまで 100**）、形（注文番号と版）、重なり、月の範囲（`fromMonth` から `toMonth`、既定は過去 12 か月）、出荷できずの条件（状態が受付済み、出荷日が今日以前）、結束の条件（受付済み、出荷日が今日）、**出荷日が今日より前は `date-passed`、今日より後は `not-yet`**、拒みと結果の対応。`BundlingInstructionRules`: 商品ごとの作る数、単品ごとの合計、足りる受注と足りない受注の分け（割り当ての結果を受ける）、出荷日を過ぎた受付済みの案内。`MonthlyCounts`: 0 件の月の補い、月の並び。日付の境目（23:59 と 0:00）。時計は引数。
  - 緑: `bouquet.ordering.calculation` に 3 クラスと、独立した結果の型を作る。`calculationClasses` に `bouquet.ordering.calculation.BundlingRules`、`BundlingInstructionRules`、`MonthlyCounts` を、**各クラスを作る変更と同じ変更で**足す。
  - 整え: `DeliveryDates`、`OrderStates` の既存の定数と関数を使い、重ねて持たない（`OrderStates.canMove` の条件と同じ答え）。
  - 対象: `src/main/java/bouquet/ordering/calculation/`、`src/test/.../BundlingRulesTest.java`、`BundlingInstructionRulesTest.java`、`MonthlyCountsTest.java`、`build.gradle.kts`。
  - 完了条件: 通る。3 クラスそれぞれのクラス単位の行の通過が 95% 以上。
  - 追跡: BR40.1、BR40.3、BR40.5、BR42.1、BR42.3、BR43.1、BR43.2、NFR3.40、NFR7.38、NFR13.9、NFR15.8、AC7.1.1、AC7.1.3、AC7.1.4、AC7.2.3、AC7.4.2、AC7.4.3。
- [x] Step 6: クラス単位の行の割合の規則を確かめる
  - 赤: 4 つのクラスのそれぞれについて、テストを一時的に外すと `calculationCoverage` が失敗しクラス名が出ること。クラス名を一時的に綴り違いにすると `calculationTargetsExist` が失敗すること（実物は `calculationClasses` から対象を作る。コード変更は要らない）。
  - 緑: なし（確かめだけ。外したものを元に戻す）。
  - 整え: 外したテストと誤りを元に戻し、通ることを確かめる。
  - 対象: `build.gradle.kts`（変更なし）、`tdd-evidence.md`。
  - 完了条件: 外した状態で失敗し、元に戻すと通る。結果を `tdd-evidence.md` に残す。
  - 追跡: NFR13.9、NFR 13.7。

### 保存と取引

- [x] Step 7: `OrderStore` と `StockStore` の読み書きの足し
  - 赤: 出荷日が今日の受付済みの全受注と材料の写しを 1 文で読む（`shop_order_status_ship_idx`）。選んだ受注を注文番号の順に押さえる 1 文（`ORDER BY order_number FOR UPDATE`）。単品の集合の読み取り。受注番号つきの在庫の増減の挿入（種類 `bundled`、`quantity_after = quantity_before + quantity`、受注番号の制約）と、入荷分の残りの更新。出荷日が過ぎた受付済みと結束済みの一覧と総数（10 件）と、出荷日が今日の件数。出荷できずの月ごとの数えと月の一覧（`shop_order_could_not_ship_idx`）。結束済みの受注の届け先つきの読み取り。受注番号つきの結束の行の読み取り（`stock_change_order_idx`）。結束と出荷できずで使用予定が外れること。`bouquet_app` に UPDATE と DELETE の権限が足りない操作が出ないこと。
  - 緑: 内部のクラスに足す（`Order` に項目を足さない）。
  - 整え: 他の `Store` の書き方にそろえる。
  - 対象: `src/main/java/bouquet/ordering/`、`src/main/java/bouquet/stockplanning/`、`src/integrationTest/...`。
  - 完了条件: 通る。実行の計画のテスト（手順 29 の規模のデータの後）で索引が使われる。
  - 追跡: BR40.4、BR41.1、BR42.2、BR42.3、BR43.1、BR43.2、NFR2.24、NFR2.25、NFR2.27。
- [x] Step 8: `StockPlanning.planLotAllocation`（読み取り）
  - 赤: 受注ごとの材料と業務の日付から、使える入荷分（`stock_lot_remaining_idx`）を読み、`LotAllocator` を呼んで割り当てを返す。取引を使わない。入荷分が足りない受注は不足つきで返る。指示と確定で同じ入力から同じ割り当て。
  - 緑: `StockPlanning` に足す。
  - 整え: 既存の `judgeShipDates` などと用語をそろえる。
  - 対象: `StockPlanning`、`src/integrationTest/...`。
  - 完了条件: 通る。
  - 追跡: BR40.2、NFR7.39、NFR2.25。
- [x] Step 9: `StockPlanning.consumeLotsForBundling`（取引の中だけ）
  - 赤: 呼んだ取引の中で、割り当てのとおり入荷分の残りを減らし、種類 `bundled` の在庫の増減（受注番号つき）を入荷分ごとに挿入する。残りが負になる割り当ては断る（防御）。取引の外から呼べないこと。前後で `残り = 入荷した本数 + 在庫の増減の合計（received と initial を除く）` が成り立つこと。
  - 緑: `StockPlanning` に、パッケージの外から見えない作りで足す。
  - 整え: なし。
  - 対象: `StockPlanning`、`StockStore`、テスト。
  - 完了条件: 通る。
  - 追跡: BR40.4、NFR7.32、NFR7.31。
- [x] Step 10: `StaffReadGate`、`BundlingLane` と失敗の写像
  - 赤: `StaffReadGate`（`ConcurrencyLimit(2, 3 秒)`）と `BundlingLane`（`ConcurrencyLimit(1, 5 秒)`）。満席のときに待って、待ちきれたら `BusyException`。席を取ってから接続を取る。門の待ち、鍵の待ち（55P03）、行き詰まり（40P01）、接続の待ちが、`lock-timeout`（原因 `gate`、`lock`、`connection`、`deadlock`）になる表の確かめ。U5 と U6 の写像と同じ答え。
  - 緑: `ordering` に 2 つの部品を作る。写像は `BusyFailures` を使う（U6 と同じ。足りなければ最小に足す）。
  - 整え: 重複を消す。
  - 対象: `ordering`、テスト。
  - 完了条件: U5 と U6 のテストが通ったまま。
  - 追跡: NFR7.35、NFR7.36、NFR7.40、NFR1.38。
- [x] Step 11: `BundlingReader`（結束指示、出荷の区切り、月ごとの件数、S2 の読み取り）
  - 赤: 結束指示（今日）が `StaffReadGate`、`CalendarGate` の順で通り、読み取りの取引（`readWithin`）で 1 回の計算（取り置きなし）。今日以外は集計の 1 文だけで入荷分を読まず、`CalendarGate` を通さない。対象なしで空の指示（AC7.1.3）。100 件を超える日も日の全体で 1 回割り当て、区切りで表示する。出荷の区切り（`listBundledOrders`）と月ごとの件数は `StaffReadGate`。**`readShipmentSummary`**: 1 回の席、1 本の接続、1 つの取引で、出荷の記録がない受注（10 件まで）と総数と今日の件数を読む。`TodayWork` の並列の読み込みの中で呼んでも席を同時に 1 つしか取らない。2 つの登録が 2 秒の結果を共有する（`SingleFlight`。失敗は取り置かない）。取引を使わない（結束指示、`runChangingStock`、`runInOneTransaction` を呼ばない）。
  - 緑: `BundlingReader` を作る。`ShipmentNotices` が使う入口は手順 24。
  - 整え: 表示の部品を分ける。
  - 対象: `ordering`、`src/integrationTest/...`。
  - 完了条件: 通る。
  - 追跡: BR40.1、BR40.2、BR42.3、BR43.1、BR43.2、NFR1.38、NFR1.44、NFR1.45、AC7.1.1 から AC7.1.4。
- [x] Step 12: `Bundling`（結束の取引）の正常と断り
  - 赤: 正常（選んだ受注が結束済み、版 +1、入荷分の残りが減る、種類 `bundled` の在庫の増減、使用予定が消える、操作の記録 `order.bundled` が 1 件ずつ）。各断り（`transition-not-allowed`、`materials-not-available`（できない受注と不足の単品と本数）、`changed-by-other`、`invalid-input`、`lock-timeout`）。出荷日が今日でない受注は `date-passed`（過ぎた）と `not-yet`（まだ来ていない）で分ける。選ばなかった受注の分を採らない（指示の割り当てと、確定の割り当てが一致）。不変条件（`received` と `initial` を除く）が成り立つ。結束と、前後で受注の商品、価格、写した構成、届け日、出荷日、個人情報が変わらない。
  - 緑: `BundlingLane` → 共通の門（`runChangingStock`。`OrderGate` は通さない）の中で、① 出荷日が今日の受付済みの全受注の単品を和集合にして `Catalog.lockItems` で符号順に押さえる、② 選んだ受注を注文番号の順に押さえ、版、状態、出荷日（取引の中の日本時間の今日）を確かめる、③ 全受注と入荷分を取引の中で読み直し `LotAllocator` で割り当て直す、④ 選んだ受注ごとに、注文番号の順で `consumeLotsForBundling`、`removePlannedUses`、`changeStatus`、K3 `order.bundled`。
  - 整え: 取引の段の名前を、設計書の段にそろえる。
  - 対象: `src/main/java/bouquet/ordering/Bundling.java`、テスト。
  - 完了条件: 通る。`Bundling` が `OrderGate` と `runInOneTransaction` を使わない。
  - 追跡: BR40.2、BR40.3、BR40.4、BR40.5、AC7.2.1 から AC7.2.4、AC3.2.2、AC1.4.1、NFR7.31、NFR7.32、NFR7.34、NFR7.39、NFR8.9、NFR15.8。
- [x] Step 13: 結束の「全部かゼロ」と日付の境目
  - 赤: 取引の各段に失敗を差し込む（テストだけが使う差し込みの口。P1 から P12）。5 つの表（入荷分、在庫の増減、使用予定、受注、操作の記録）が全行の完全一致で前と同じ。同じ入力での再実行が成功する。**日付の境目で、取引の前に読んだ範囲より受付済みが増えた場合**は、取引を戻し、再試行できる拒み（`changed-by-other`。「受付済みの受注が増えました。指示を読み直して、もう一度お試しください。」）を返し、内部の失敗にしない。23:59 に指示を開き 0:00 に結束すると `date-passed`。結束の最悪の待ち（列 5 秒 + 共通の門 5 秒 + 単品 5 秒。約 15 秒）の各段が、待ちきれたときに `lock-timeout` を返し、選んだ内容と版を残す。
  - 緑: 差し込みの口と、集合が増えたときの拒みを足す。製品のコードには本物の経路だけを置く。
  - 整え: 差し込みの名前を P の番号にそろえる。
  - 対象: `Bundling`、`src/integrationTest/...`。
  - 完了条件: 通る。
  - 追跡: NFR7.31、NFR7.37、NFR7.39、NFR15.8、NFR1.38。
- [x] Step 14: `Shipping`（出荷の取引）
  - 赤: `StaffReadGate` を通り、選んだ受注を注文番号の順に押さえ、版と状態を確かめ、出荷済みにする（出荷済みにした日）。在庫と使用予定は変えない。共通の門も単品の押さえも使わない。受付済みは「先に結束してください」で断る。1 件でも断ると全部が元のまま。同じ版の 2 回目は `changed-by-other`。操作の記録 `order.shipped`。各段の失敗の差し込みで前後が完全に同じ。
  - 緑: `Shipping` を作る。
  - 整え: なし。
  - 対象: `src/main/java/bouquet/ordering/Shipping.java`、テスト。
  - 完了条件: 通る。`Shipping` が `runChangingStock` と `Catalog.lockItems` を使わない。
  - 追跡: BR41.1、BR41.2、AC7.3.1 から AC7.3.3、AC5.3.2、NFR7.33、NFR8.9。
- [x] Step 15: `CouldNotShipping`（出荷できずの取引）
  - 赤: 共通の門の中で（結束の列は通らない）、単品を押さえ、受注を押さえて版と状態と日付を確かめ、出荷できずにし（出荷できずにした日）、使用予定を外す。在庫の本数は変えない。結束済み、出荷日が明日以降、そのほかの状態は断る（`transition-not-allowed`）。材料が足りているかは確かめない。操作の記録 `order.could-not-ship`。各段の失敗の差し込み。
  - 緑: `CouldNotShipping` を作る。
  - 整え: なし。
  - 対象: `src/main/java/bouquet/ordering/CouldNotShipping.java`、テスト。
  - 完了条件: 通る。
  - 追跡: BR42.1、BR42.2、AC7.4.1、AC7.4.2、AC3.2.2、NFR7.33。
- [x] Step 16: `Ordering` の入口 8 つと `bundlingGaps`
  - 赤: 入口 8 つ（社内の入口 7 つは最初が `Accounts.identifyStaff(actor)` で、取引の前。`readShipmentSummary` と `bundlingGaps` は担当者を持たない）。得意先の ID では全部拒否されること。公開の型（`BundlingInstruction`、`BundlingTarget`、`CouldNotShipCount`、`UnrecordedShipment`、`BundlingGap`）。`bundlingGaps()` が 4 つの種類（`bundle-record-missing`、`bundle-quantity-mismatch`、`bundle-record-orphan`、`planned-use-left`）を、`CHECK-` を除いて返す（手順 28 で `CheckOrders` が呼ぶ）。
  - 緑: `Ordering` に足す。
  - 整え: 例外の種類を U5 と U6 にそろえる。
  - 対象: `Ordering`、公開の型、テスト。
  - 完了条件: 通る。
  - 追跡: BR44.1、BR44.3、NFR3.38、NFR7.37、NFR10.34。
- [ ] Step 17: 同時に動かすテストと押さえる順
  - 赤: 2 人が同じ受注を同時に結束して在庫は 1 回分（NFR7.32）。別の受注の結束が重なっても入荷分の連鎖が続く。結束と、結束、変更、取り消し、確定、出荷できず、U3 と U4 の変更、出荷、出荷と出荷を同時に動かして行き詰まり 0（NFR7.34）。結束と出荷できずが同じ受注に重なる。押さえる順の記録（単品がコードの順、受注が注文番号の順）は、**初回の押さえだけを数える**（`first = true` の印。`removePlannedUses` の再押さえは数えない）。通常の `lock-timeout` は 0 件。
  - 緑: 手順 12 から 15 の鍵の順を正す。
  - 整え: テストの名前を既存にそろえる。
  - 対象: `src/integrationTest/...`。
  - 完了条件: 繰り返しても通る。
  - 追跡: NFR7.32、NFR7.34、NFR7.35、BR40.5、AC7.2.5。
- [x] Step 18: 門と接続のテスト
  - 赤: 共通の門を 8 件の長い操作で埋めると結束と出荷できずが `lock-timeout`（原因 `gate`）、確定専用の門を 6 件で埋めても結束が通る、結束の列で待つ結束が共通の門の席を持たない（共通の門の使用中の数を数える）。結束の列を埋めると待った結束が 5 秒で `lock-timeout`。`StaffReadGate` を 2 席埋めると出荷、結束指示、月ごと、S2 の読み取りが 3 秒で `lock-timeout`。`CalendarGate` を 6 席埋めると結束指示（今日）が `lock-timeout`。`BusyException` が社内の「ただいま休止しています」の画面に流れず、社内の枠で入力を残して返る。**S2 の並列の読み取り**: `TodayWork` の 4 本のスレッドの中で `readShipmentSummary` を呼んでも `StaffReadGate` の使用中が 1 を超えない。1.5 秒の打ち切りで `todo.source-failed`（`cause = timeout`）になり、割り込みの後に使用中の数が 0 に戻る。担当者のログイン 2 件、確定 6 件、暦と結束指示 6 件、U7 の読み取りと出荷 2 件を同時に動かしても、接続待ち 5 秒以内に通り、接続が 20 本を超えない。
  - 緑: 必要なら手順 10 から 15 を直す。
  - 整え: なし。
  - 対象: `src/integrationTest/...`。
  - 完了条件: 通る。
  - 追跡: NFR7.35、NFR7.36、NFR7.40、NFR1.45、NFR1.46。

### 画面

- [x] Step 19: `SafeLocation` に U7 の名前
  - 赤: `shipDate`（実在する日付の厳密な形）、`fromMonth`、`toMonth`、`month`（`[0-9]{4}-[0-9]{2}`。月が 01 から 12 であることは読み取りのときに確かめる）、`bundledCount`、`shippedCount`、`couldNotShipped`（FLAG または数）を残し、`target` を残さない名前に足す。`@RequestParam` の機械の差分のテストに足す。
  - 緑: 追加する。範囲の判断は `SafeLocation` の外（`BundlingRules`）で行う。
  - 整え: 既存の並び。
  - 対象: `web.SafeLocation`、テスト。
  - 完了条件: 通る。
  - 追跡: NFR3.41。
- [x] Step 20: 結束指示の画面（`GET /bundling`）
  - 赤: 出荷日の選択（既定は今日）、商品ごとの作る数、単品ごとの合計、今日のとき使う入荷分と、足りる受注、足りない受注と不足、対象なしの文言（AC7.1.3）、今日以外は結束のボタンを出さない、出荷日を過ぎた受付済みに「出荷できずにする」と S6 のリンク。副作用は動作の記録だけ。入力の形が不正なら入力を残して再表示。`th:text` だけ、`no-store`、`no-referrer`。
  - 緑: 新しい `staffweb.BundlingController`。`customerweb` からは何も呼ばない。
  - 整え: 表示の部品を分ける。
  - 対象: `staffweb`、テンプレート、テスト。
  - 完了条件: 通る。
  - 追跡: AC7.1.1 から AC7.1.4、NFR3.39、NFR3.42、NFR11.15。
- [x] Step 21: 結束の確定（`POST /bundling/bundle`）
  - 赤: 項目（選んだ受注と版、`_csrf`）。確かめの画面（独立した画面。小窓ではない）を通り、成功は `?bundledCount=n` へ（PRG）。失敗は、できない受注と理由（足りない単品と本数、`date-passed` と `not-yet`、`changed-by-other`）を示し、足りない単品の横に <在庫数を直す>（S3-3 のリンク）。選んだ内容を残す。件数が上限を超える選択は確定を押せない。`lock-timeout` は「混み合っています。もう一度お試しください。」。二重の送信は版で止まる。`_csrf` なしは拒否。期限切れの POST はログインの画面へ（`next` を使わず選んだ内容を残さず、版を読み直す）。
  - 緑: `BundlingController` に足す。
  - 整え: 失敗の表示の文言を既存の書き方にそろえる。
  - 対象: `staffweb`、テンプレート、テスト。
  - 完了条件: 通る。
  - 追跡: AC7.2.1 から AC7.2.5、NFR3.39、NFR5.12、NFR8.9、NFR11.16、BR40.5。
- [x] Step 22: 出荷の画面（`GET /bundling/shipping`、`POST /bundling/ship`）
  - 赤: 選んだ出荷日の結束済みの受注を注文番号の順に、届け先の氏名、住所、電話番号、メッセージつきで示す。選んで「選んだ n 件を出荷済みにする」。受付済みを選ぶと「先に結束してください」。1 件でも断ると全部が元のまま。成功は `?shippedCount=n`。個人情報を持つ画面は `no-store`、`no-referrer`。二重の送信、合言葉なしの拒否。
  - 緑: `BundlingController` に足す。
  - 整え: なし。
  - 対象: `staffweb`、テンプレート、テスト。
  - 完了条件: 通る。
  - 追跡: AC7.3.1 から AC7.3.3、AC5.3.2、BR41.1、BR41.2、NFR3.42。
- [x] Step 23: 出荷できずの確かめの画面と確定
  - 赤: `GET /bundling/could-not-ship/{orderNumber}`（独立した画面。注文番号と届け先を示す。最初のフォーカスは「戻る」のリンク。Esc では閉じず、ブラウザの戻るで戻る。確定のボタンは Tab で 1 つ進んだところ）、`POST`（版、`_csrf`）。成功は `?couldNotShipped=true` と「得意先への連絡が必要です」の案内。結束済み、出荷日が明日以降は理由を示して断る（`date-passed`、`not-yet` の文言を分ける）。二重の送信。
  - 緑: `BundlingController` に足す。
  - 整え: 確かめの文言。
  - 対象: `staffweb`、テンプレート、テスト。
  - 完了条件: 通る。
  - 追跡: AC7.4.1、AC7.4.2、BR42.1、BR42.2、NFR11.16、NFR3.39。
- [x] Step 24: 出荷できずの月ごとの件数と、S2 の知らせ 2 つ
  - 赤: `GET /bundling/could-not-ship-counts`（0 件の月も含めて月ごと。既定は過去 12 か月）と `/{month}`（S6 の一覧へ）。`ShipmentNotices` が `registerNoticeSource`（種類 `shipment-unrecorded`。順は 50）と `registerTodayCount`（ラベル「結束と出荷」）を登録し、**2 つが同じ 1 回の読み取りを共有する**。S2 の「対応が必要」に出荷の記録がない受注（受付済みと結束済み。注文番号と出荷日、S6 へのリンク）、「今日の予定」に件数（リンクは今日を選んだ S7）。どちらかが失敗しても、ほかの知らせは出る。順 50 の同値（U5 の `shop-contact`）のとき、登録の順を保つこと（`TodayWork` の並べ替えのテスト）。
  - 緑: `BundlingController` と `ShipmentNotices`、`StaffWebConfiguration` の登録。
  - 整え: 欄名と文言を U5 の `OrderNotices` にそろえる。
  - 対象: `staffweb`、テンプレート、テスト。
  - 完了条件: 通る。
  - 追跡: AC7.4.3、AC3.4.4、AC3.4.5、BR42.3、BR43.1、BR43.2、FR16.1、NFR1.44、NFR1.45。
- [x] Step 25: ブラウザのテスト
  - 赤: S7 の通し（指示を開く、足りる受注と足りない受注の表示、選んで確かめて結束する、出荷の区切りで出荷する、出荷できずの確かめの画面、月ごとの件数、S2 の知らせと件数）を Chromium と WebKit で。`data-testid`、axe（状態の文字と記号を含む違反 0 件）、幅 1,280、1,024、768（768 でも選ぶ、結束する、出荷するが使える）、キーボードだけの流れ。得意先の画面で、状態だけが見え在庫の情報が出ないこと。U1 から U6 の既存の画面のテストが通ること。
  - 緑: 画面を直す。
  - 整え: 色と表示の整理。
  - 対象: `src/e2eTest/...`。
  - 完了条件: 通る。
  - 追跡: AC7.1.1 から AC7.4.3、NFR11.15、NFR11.16、NFR12.8、NFR3.43。

### 記録と規則

- [x] Step 26: 開発者の記録の出来事
  - 赤: `order.bundle-completed`（`orderCount`、`allocatedOrderCount`、`lockedItemCount`、`laneWaitMillis`、`waitMillis`、`txMillis`、`millis`）、`order.ship-completed`、`order.could-not-ship-completed`、`order.bundling-instruction-read`、`order.could-not-ship-counted`、`order.bundle-rejected`（`operation`、`reason`、`cause`、`waitedMillis`、`detail`）が出ること。S2 の失敗は既存の `todo.source-failed`（種類 `shipment-unrecorded`、`shipping-count`）。記録に氏名、住所、電話番号、メッセージ、検索の語、単品の名前、入荷分の中身が出ない（印を付けた氏名での通し）。
  - 緑: 出来事を足す。
  - 整え: 欄名をそろえる。
  - 対象: `ordering`、`staffweb`、テスト。
  - 完了条件: 通る。
  - 追跡: NFR10.29、NFR10.30、NFR10.31、NFR10.32、NFR4.14、NFR1.45。
- [x] Step 27: ArchUnit の規則と順のテスト
  - 赤: `customerweb` が U7 の入口と `planLotAllocation`、`consumeLotsForBundling` を呼ばない。`Bundling` が `OrderGate` に頼らず `runInOneTransaction` を呼ばず `runChangingStock` から始め、`BundlingLane` が `runChangingStock` の外側で通る。`CouldNotShipping` が結束の列に頼らない。`Shipping` が `runChangingStock` と `Catalog.lockItems` を呼ばず `StaffReadGate` を通る。`BundlingReader` が `StaffReadGate`、`CalendarGate` の順で通り取引を呼ばない。`consumeLotsForBundling` が `Bundling` だけから呼ばれる。`Order` が U7 の型に頼らない。`ordering/calculation` と `stockplanning/calculation` が保存、画面、時計に頼らない。呼ぶ順（単品の初回の押さえ、受注の初回の押さえ。再押さえは数えない）。
  - 緑: 規則を足す。
  - 整え: 規則の名前。
  - 対象: ArchUnit のテスト。
  - 完了条件: 通る。
  - 追跡: NFR7.34、NFR7.35、NFR3.38、NFR3.43、NFR13.9。

### 運用

- [x] Step 28: `check-orders` に結束の 4 つの確認
  - 赤: 結束の行を消す（`bundle-record-missing`）、本数を変える（`bundle-quantity-mismatch`）、使用予定を出荷済みの受注に足す（`planned-use-left`）、結束の行の受注番号を受付済みの受注に変える（`bundle-record-orphan`）。それぞれ報告され、終了コード 1、`order.reconciliation-gap` の種類が出る。(3) と (4) も `shop_order` と結合し、確認用の番号（`CHECK-`）を除く（U5 までの節の受注にない使用予定 `CHECK-1`、`LOAD-J-1-1`、`O000007` を拾わない）。U5 と U6 の確認が引き続き通る。実行中の接続が 3 本以内。索引を落とした後も正しい結果を返す（遅い）。
  - 緑: `CheckOrders` が `Ordering.bundlingGaps()` を呼ぶ。400 日に限る案は、30 秒を超えたときだけ試す（その場合 (4) は限らない）。
  - 整え: 出力の形。件数の文言（入れ物の確かめが検索する文言）は変えない。
  - 対象: `cli/CheckOrders`、テスト。
  - 完了条件: 通る。
  - 追跡: BR44.3、NFR7.37、NFR10.34、NFR2.25。
- [x] Step 29: `ScaleData` の U7 のデータと実行の計画のテスト
  - 赤: 規模のデータで次を確かめる。(1) 出荷日が今日の受付済みが 200 件（既存の 100 件に `O041501` から `O041600` を足す）。(2) 単品 100 種（`LOAD-000` から `LOAD-099`。停止中の 10 種を含む）に、結束の連鎖用の入荷分 `LOAD-B-<単品>-1` から `-4`（400 本）と、結束に足りる入荷分 `LOAD-T-<単品>-<k>`（今日の 2 日前、1 日前、今日。300 本）。各入荷分は最初に `received` の行を持つ。(3) 結束済みと出荷済みの受注（過去の出荷済み 27,500 件と U5 の 4 状態のうち約 2,500 件）に、結束の行（受注番号つき）が約 25 万行（過去の受注は材料 3 行 × 3 入荷分で 9 行、U5 の 4 状態は 1 行）。入荷分ごとに受注番号の順の連鎖を 1 文（ウィンドウ関数）で書く。(4) 過去の受注（出荷済み、結束済み、出荷できず、取り消し）の使用予定を消す（109,500 行から 27,300 行）。(5) 出荷できずの受注が約 1,800 件で、出荷できずにした日が 12 か月に散る。(6) 件数の表（`COUNTS`）を更新（`stock_change WHERE order_number IS NOT NULL` は既存の受注番号なしの `bundled` の行と混ぜない）。(7) 作った直後に `check-orders` がずれ 0（`bundle-record-missing` 0、`bundle-quantity-mismatch` 0、`bundle-record-orphan` 0、`planned-use-left` 0）、不変条件が成り立つ、`CHECK-` の受注を使わない。(8) 実行の計画のテスト: 出荷できずの月ごとの数えと一覧が `shop_order_could_not_ship_idx`、1 受注の結束の行の読み取りと整合の確認が `stock_change_order_idx`、結束の取引の入荷分の読み取りが `stock_lot_remaining_idx`、S2 の読み取りが `shop_order_status_ship_idx`（1,000 件を足しても）を使う。索引を落とすと全件の読み取りになりテストが落ちる。(9) `SeventhMigrationTest` で規模のデータの上げる時間を記録する。
  - 緑: `ScaleData` と `COUNTS` を直す。乱数を使わず、番号から決める。
  - 整え: **影響の確かめ**（手順 36 の前後）。U7 の変更の前後で `perfTest` を `-Punit=u1` から `u7` まで全部動かし、前に記録した値と比べる。退き道（**決め**）: (a) 受付済み 100 件の追加だけを U7 の測定のテストの中で作って捨てる形に変える。(b) 使用予定の削除は残す（戻すと `planned-use-left` が出て「ずれ 0」と衝突する）。(c) 削除が理由で U3 などの測定が変わったときは、記録を取り直し、基準を満たさなければ本人に相談する（基準は弱めない）。
  - 対象: `src/perfTest/.../ScaleData.java`、実行の計画のテスト、`Fixtures`（削除の順は変えない。`stock_change` の削除が受注番号つきの行も消すことを確かめる）。
  - 完了条件: 通る。作った件数が `COUNTS` と一致し、`check-orders` がずれ 0。
  - 追跡: NFR2.23、NFR2.24、NFR2.25、NFR2.26、NFR2.27、NFR7.37。
- [x] Step 30: `docker/test/bouquet-test.sh`（U6 の版から U7 へ。10 手順）
  - 赤: U7 の節「Unit ⑥ の版から Unit ⑦ に上げる」を、U6 の節の後に書く。(1) `UNIT6=c5589d8` の版 `unit6base` を作り、受注 4 件（`O000001` から `O000003` は出荷日を今日に、`O000004` は 8 日後）と入荷分 `LOT1`（1,000 本。`received` の行つき）で `check-orders` が 0。(2) `BOUQUET_VERSION=unit7 ./bouquet upgrade`: 写しが 1、表の数と権限が変わらない、版 7 が成功、2 つの索引が有効で部分の条件が決めのとおり、`/health/ready` が 200。(3) 結束、出荷、出荷できずの流れ（読み取りで表が変わらない、`O000001` と `O000002` を結束して入荷分の残りと在庫の増減と使用予定と操作の記録、同じ POST の 2 回目が断られ在庫が変わらない、`O000001` を出荷、`O000003` を出荷できず、`O000004` の結束は断られる、月ごとの件数、得意先の画面に在庫の情報が出ない）。直後に `pg_dump --format=custom` で `backups/manual-trial.dump`。(4) ずれの確認（4 種類を順に作り、報告され、直して 0）。(5) 索引を落とした後の確認（`DROP INDEX` 2 つ。`check-orders` が正しい結果。`V7__bundling_shipping_indexes.sql` を流し直して索引を作り直す）。(6) `rollback unit6base`（U6 の版が起動し、結束済みなどを読め、`/bundling` は 404、U6 の `check-orders` が 0）。(7) 完全に戻す（索引を落とす、版 7 の行を消す、U6 を起動。データは残る）。(8) `BOUQUET_VERSION=unit7again ./bouquet upgrade`（索引が作り直され、`check-orders` が 0、`O000002` を出荷できる）。(9) 手順 3 の写しを `pg_restore --clean --create` で戻し、不変条件の 5 つ（`received` と `initial` を除く入荷分の不変条件、`bundled` の行の受注番号、材料と結束の行の一致、使用予定 0 行、`check-orders` 0）と操作の記録の件数。(10) 待ち受けが 127.0.0.1 だけ、版は `unit6base`、`unit7`、`unit7again`（3 つ以内）。パスワード、合言葉、Cookie の値を出力に出さない。
  - 緑: 動かして通す。
  - 整え: 共通の部分を整える。
  - 対象: `docker/test/bouquet-test.sh`。
  - 完了条件: 10 手順がすべて通り、U6 の節までも通ったまま。この PC で動いている仕組みとデータに触らない。`container` の走りの時間を記録する。
  - 追跡: NFR14.10、NFR9.13、NFR7.37、NFR6.7、NFR 14.9。
- [x] Step 31: `docs/operations.md`
  - 緑: S7 での結束、出荷、出荷できず、月ごとの件数の使い方（結束は出荷日の当日だけ。過ぎたものは出荷できずにするか、届け日を変えるか、取り消す）、上げている間は画面が使えないこと（アプリを止めて上げる。規模のデータで測った上げる時間を 1 行）、U6 の版に戻したときの表、索引を完全に戻す 5 手順と、落とした後の `check-orders` の遅さの限り、`check-orders` の結束の 4 つの確認と見方（直す前に写しを取る）、出来事の数え方（欄名は実際の出力の形を確かめてから書く）、入荷分の不変条件の SQL（`kind NOT IN ('received', 'initial')`）、索引の有無の SQL、控えから戻した後の確かめ 5 つ、結束の列、共通の門、`StaffReadGate` の待ちの見方（`monitoring-design.md`）を書く。
  - 対象: `docs/operations.md`。
  - 完了条件: 書いた手順と SQL が `bouquet-test.sh` と食い違わない（不変条件の SQL は入れ物の確かめで 0 行を返すことを確かめてから書く）。
  - 追跡: NFR14.10、NFR9.13、NFR10.29 から NFR10.34。

### 測定

- [ ] Step 32: 結束指示の速さと、暦の門を埋めている間の速さ（`perfTest -Punit=u7`）
  - 赤: 規模は手順 29 のデータ（今日の受付済み 200 件）。結束指示（今日）100 回以上で、答えまで 95% が 2 秒以内、席を持つ時間が平均 0.3 秒以内かつ 95% が 0.6 秒以内（NFR1.38）。**得意先 50 人が 45 種類の商品を取り置きなしで同時に開いて暦の門を埋めている間の**社内 10 人の結束指示の `millis` と `waitMillis` の 95%（見積もりでは約 2.3 秒の待ちで 2 秒を満たさない恐れ）。3 回以上。
  - 緑: 超えたら、読み取りの形と索引を直し、退き道（暦の席を 4 に下げる、`StaffReadGate` を 3 席に上げる、結束指示を暦の門から外す、本人に相談）を `nfr-design/reliability-design.md` の 5.4 の順で試す。目標は変えない。
  - 整え: 回ごとの値と平均を記録する。
  - 対象: `src/perfTest/java/`、結果のファイル。
  - 完了条件: **3 回すべてで目標を満たしたときだけ `[x]` にする。** 満たせないときは `[ ]` のまま、未達の値を記録して本人に相談する。
  - 追跡: NFR1.38、NFR7.36。
- [ ] Step 33: 結束の取引の速さと件数の上限
  - 赤: n = 1、20、100、200 件の結束の取引の中の時間（`txMillis`）と答えまで。見積もりは `T(n) = F + n × c`（F 0.1 から 0.3 秒、c 0.012 から 0.036 秒。n = 20 で 0.34 から 1.02 秒、100 で 1.3 から 3.9 秒、200 で 2.5 から 7.5 秒）。n = 20 で 95% が 1.5 秒以内（NFR1.39）。単品 1 種、10 種、100 種の受注での押さえる行の数と時間（NFR2.26）。結束の最悪の待ち（列 + 門 + 単品の約 15 秒）の `laneWaitMillis` と `waitMillis` の 95%。各 3 回以上。
  - 緑: 超えたら、件数の上限の定数（測るまで 100）を下げる、受注ごとの文をまとめ書きにする、の順で試す（`nfr-design/performance-design.md` の 3）。**上限の定数をここで決める**（95% が 1.5 秒以内に収まる最大の件数。定数の 1 か所を直す）。目標は変えない。
  - 整え: 回ごとの値と平均、決めた上限と理由を記録する。
  - 対象: `src/perfTest/java/`、`BundlingRules` の定数。
  - 完了条件: **3 回すべてで目標を満たしたときだけ `[x]` にする。** 決めた上限を `code-summary.md` に書く。
  - 追跡: NFR1.39、NFR1.40、NFR2.26、NFR7.38。
- [x] Step 34: 出荷、出荷できず、月ごとの件数、S2 の速さ
  - 赤: 出荷（n = 1、20、100）、出荷できず（1 件）、月ごとの件数と一覧（規模のデータの出荷できず 約 1,800 件。実行の計画で索引が使われる）、S2 の読み取り（出荷日が過ぎた受付済みと結束済みを 1,000 件足した状態で `readShipmentSummary` の `millis`。S2 の表示全体で `todo.source-failed` が出ない。1.5 秒以内）。各 3 回以上。
  - 緑: 超えたら、読み取りの形と索引を直す。目標は変えない。
  - 整え: 回ごとの値と平均を記録する。
  - 対象: `src/perfTest/java/`。
  - 完了条件: **3 回すべてで目標を満たしたときだけ `[x]` にする。**
  - 追跡: NFR1.42、NFR1.43、NFR1.44、NFR1.45、NFR2.27。
- [x] Step 35: 読み取りの遅れが結束を遅くしないこと、結束の最中の確定と変更
  - 赤: `planLotAllocation` を 2 秒遅らせたとき、結束の取引の中の時間とほかの変更の待ちが、遅れなしから 0.1 秒を超えて伸びない。結束 100 件の取引（`txMillis`）の間に、同じ単品を使う確定と変更の `waitMillis` を測り、結束の取引の残り + 自分の処理（95% で 1.8 秒、20 件で 1.4 秒）に収まる（NFR1.41）。3 回以上。
  - 緑: 超えたら、読み取りと取引を分ける、上限を下げる。目標は変えない。
  - 整え: 回ごとの値と平均を記録する。
  - 対象: `src/perfTest/java/`。
  - 完了条件: **3 回すべてで目標を満たしたときだけ `[x]` にする。**
  - 追跡: NFR1.41、NFR7.32。
- [ ] Step 36: 通しの負荷と共通の門の残り 2 席
  - 赤: 得意先 50 人（暦と確定）に社内 10 人（結束指示 30%、結束 5%、出荷 10%、出荷できず 2%、月ごとの件数 3%、S2 の表示 10%、U6 の可否の調べ、変更、取り消し 40%。1 人 10 から 20 秒に 1 回）を 5 分重ねる（NFR1.46）。接続の使用中の最大が 20 本以内、`StaffReadGate` の門の待ちの 95% が 0.5 秒以内（NFR7.36）。**NFR7.40**: 確定専用の門を埋めた状態で、社内 10 人が結束、出荷できず、U3、U4、U6 の変更を 5 分使い、共通の門の待ちと `lock-timeout` の件数（0 件。95% が 0.5 秒以内）を測る。結束の列の待ち（1 日 10 回前後で 5 秒を超えない。NFR7.35）。U3 から U6 の測定を `-Punit=u1` から `u7` まで全部動かし、ScaleData の変更前に記録した値と比べる（手順 29 の影響の確かめ）。各 3 回以上、負荷は各回の値と**平均**を記録する。
  - 緑: 超えたら、`nfr-design/reliability-design.md` の 5.4 と 6 の退き道の順（結束の件数の上限を下げる、確定専用の席を 6 から 5 に下げる、`StaffReadGate` を 3 席にする、列の待ちを延ばす、本人に相談）で直す。目標は変えない。`ScaleData` が理由で U3 から U6 の測定が変わったときは、手順 29 の退き道（a）から（c）の順。
  - 整え: 回ごとの値と平均を記録する。
  - 対象: `src/perfTest/java/`。
  - 完了条件: **3 回すべてで目標を満たしたときだけ `[x]` にする。** `lock-timeout` の件数、暦の門の待ちの最悪を `code-summary.md` に書く。
  - 追跡: NFR1.46、NFR7.35、NFR7.36、NFR7.40。

### 締め

- [x] Step 37: 全部を通す
  - 緑: `./gradlew verify --rerun-tasks` と `docker/test/bouquet-test.sh` を通す。通ったテストの数が基準線（手順 1）より増え、減っていないこと。全体の行の通過が 80% 以上、計算のパッケージごとに 95% 以上、U7 の 4 クラスのクラス単位の規則が 95% 以上。整形、検査、型の検査に未解決がない。最初の U7 の push で `container`（12 分）と `verify`（15 分）の時間を記録する（閾値は仮。push は本人の指示まで行わない。指示がなければ未測定と書く）。`HealthProbe` に関わる権限（`bouquet_app` が `flyway_schema_history` を読めるか）を確かめ、`code-summary.md` に残す。
  - 完了条件: どちらも通る。
  - 追跡: NFR13.9、NFR14.10、NFR 13.7。
- [ ] Step 38: 成果物
  - 緑: `tdd-evidence.md`（手順ごとの赤と緑、直した既存のテストと理由、測定の回ごとの値と平均）、`code-summary.md`（実物の確かめの結果、見積もりの当否、未測定のまま残るもの、決めた上限の件数、事業責任者への確認の状況、U8 への引き継ぎ）、`source-manifest.json`（`{"stage":"code-generation","unit":"u7-bundling-shipping","version":1,"writes":[{"path":"…"}]}`。作った、変えた、消したアプリのソースの全部）、`traceability.json` を作る。
  - 対象: この計画と同じ場所。
  - 完了条件: 全部の手順の `[x]` を確かめ、測定の手順（32 から 36）が目標内であること。目標を満たしていない測定が残れば、`[ ]` のまま、未達の値を記録する。
  - 追跡: NFR13.9。

## Assumptions

要件にない設計者の仮置きと、測っていない見積もりを列挙する。

- Step 5: 結束の 1 回の件数の上限は、**測るまで 100 件を既定**（1 か所の定数）で、Step 33 の測定で決める（NFR1.40）。
- Step 4: 期限が来た日の当日の入荷分を使える分に含める（`rules.md` の未決の問い。設計者の仮置き）。
- Step 11、24: S2 の 2 つの登録が、2 秒の結果を `SingleFlight` で共有する。知らせが 2 秒遅れても業務に害がないという設計者の判断。
- Step 29: `ScaleData` の `LOAD-B-` の連鎖用の入荷分（100 単品 × 4 本）、`LOAD-T-` の入荷分（100 単品 × 3 本）、1 受注 約 10 行の式（過去の受注は 9 行）、使用予定の削除（109,500 から 27,300 行）は、設計書の仮置き。結束の行 約 25 万行、出荷できずの受注 約 1,800 件は見積もり。実際の件数は `COUNTS` に固定する。
- Step 28: `bundlingGaps` の 4 つの種類は設計書で足した確かめで、要件にはない。400 日に限る案は、`check-orders` が 30 秒を超えたときだけ。
- Step 12: 結束の最悪の待ち 約 15 秒（列 5 + 共通の門 5 + 単品 5）は、まれな重なりの上限として受け入れる（設計書の決め）。
- Step 23: 出荷できずの確かめは、小窓でなく独立した画面（設計書で要件の「小窓」を読み替えた）。
- 測っていない見積もり（Step 32 から 36 で測る）: 結束指示の答え 約 0.2 から 0.25 秒（席を持つ時間 約 0.1 秒）、得意先が暦の門を埋めているときは最大 約 2.3 秒の待ち（2 秒を満たさない恐れ）、結束の取引 `T(n)`、出荷の取引 0.03 から 0.04 秒、出荷できずの取引 約 0.03 から 0.04 秒、月ごとの件数と S2 の読み取り 0.01 から 0.1 秒、共通の門の残り 2 席の占有 約 0.007 席、接続の最悪 17/20（残り 3 本のうち U7 は最大 2）、V7 の索引の作成の時間（数秒）、`check-orders` の時間（数秒）と接続数（3 本以内）、`container` 12 分と `verify` 15 分の閾値。
- 事業責任者に確かめる前の値: 在庫の増減の保存期間、結束と出荷の役割の限定、連絡の漏れを案内だけで済ませてよいか（Q2 の A）。仮の決め（制限しない、保存期間なし、案内だけ）で進め、結果を `code-summary.md` に残す。
- 公開前の見直し（`Sec-Fetch-Site` の確かめ、HTTPS、回数の制限）は作らない。

## 物語との対応

| 物語 | 手順 |
|---|---|
| US7.1（結束指示。AC7.1.1 から AC7.1.4） | 4、5、8、11、20、32 |
| US7.2（結束済みにする。AC7.2.1 から AC7.2.5） | 4、5、9、12、13、17、21、33、35 |
| US7.3（出荷を記録する。AC7.3.1 から AC7.3.3） | 14、22、34 |
| US7.4（出荷できず、月ごとの件数。AC7.4.1 から AC7.4.3） | 5、15、23、24、34 |
| US3.4（AC3.4.4、AC3.4.5。S2 の知らせ） | 11、24、26、34 |
| US3.2（AC3.2.2。使用予定の外し） | 12、15 |
| US1.4（AC1.4.1。停止した商品の受注も扱える） | 5、12、15 |
| US5.3（AC5.3.2。出荷済みが得意先の履歴に出る） | 14、22、25 |
| 結束の整合の確認（BR44.3）、索引（NFR2.24、NFR2.25） | 3、16、28、29、30 |

## この計画でしないこと

- 個人情報を消す操作と控えと戻しの命令（U8）。結束、出荷、出荷できずを直す操作、出荷の取り消し、出荷の通知、配送業者との連携。
- 公開前の見直し。U1 の接続の設定と共通の門の値の変更。`HealthProbe` に版 7 と索引の確かめを足すこと。
- 今この PC で動いている仕組みとそのデータを変えること。U7 を使い始めるときは、本人が `./bouquet upgrade` を動かす。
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
