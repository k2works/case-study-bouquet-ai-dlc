# U5 受入条件、決まり、条件と、コードやテストの対応

Step 22 の成果物です。コードは `apps/bouquet/src/main/java/com/bouquet/` から、テストは `apps/bouquet/src/test/java/com/bouquet/`（`e2eTest` は `src/e2eTest/java/com/bouquet/`）からの相対で書きます。

## 受入条件

| 受入条件 | コード | テスト |
| :--- | :--- | :--- |
| AC4.1.1 在庫を保存し、使える最後の日と更新者を出す | `inventory/internal/InventoryScreenService`、`StockSaving`、`StockReads`、`StockWrites`、`staffconsole/InventoryController`、`templates/staff/inventory.html` | `inventory/StockSaveTest`、`inventory/InventoryAddressTest`、e2e `StockEntryTest` |
| AC4.1.2 数え直すと置き換わる | `StockWrites.replaceLots`、`StockSaving` | `StockSaveTest`、`internal/StockWritesTest` |
| AC4.1.3 使える最後の日を過ぎた行は保存しない | `LotRows`（C3 の `CatalogParts.usableUntil` を使う） | `StockInputRulesTest`、e2e `StockEntryTest` |
| AC4.1.4 数量、数えた日、入荷日の誤り | `StockInputCheck`、`LotRows`、`staffconsole/StockField` | `StockInputRulesTest`、`StockBadInputTest` |
| AC4.1.5 誤りがあれば、在庫も入荷予定も保存しない | `Entrance` の保存のまとまりと断りの巻き戻し | `StockSaveTest`（`BrokenInsert`） |
| AC4.1.6 行が 1 つもなければ 0 本として保存 | `StockSaving`、`inventory.html`（案内の文章） | `StockSaveTest`、`InventoryAddressTest` |
| AC4.2.1 入荷予定を入れる | `ArrivalRows`、`StockWrites.addArrivals` | `StockSaveTest`、e2e `StockEntryTest` |
| AC4.2.2 数量の誤り | `ArrivalRows` | `StockInputRulesTest` |
| AC4.2.4 修正と削除 | `ArrivalRows`、`StockWrites.changeArrival`、`deleteArrivals` | `StockSaveTest`、e2e `StockEntryTest` |
| AC4.2.5 昨日以前の日付を断る、今日より前の件は直せない | `ArrivalRows`、`StockForm.Arrival.editable` | `StockInputRulesTest`、`StockSaveTest` |
| AC4.3.1 先に更新されたら保存せず、入力を残す | `StockWrites.saveStock`（版つきの更新）、`InventoryController.again` | `StockSimultaneousTest`、`InventoryAddressTest`、e2e `StockEntryTest` |
| AC4.3.2 最新の内容を見る | `InventoryController.latest`、`StockEntry.reference` | `InventoryAddressTest`、e2e `StockEntryTest` |
| AC1.2.2 使える最後の日（C3） | `StockReads`、`InventoryScreenService.usableUntil`、`app.js` | `StockSaveTest`、`InventoryAddressTest`、e2e `StockEntryTest` |
| AC5.2.2、AC5.2.3 役割ごとの画面 | `staffconsole/StaffMenu`（メニューは仕入スタッフだけ） | `PermissionTableTest`、`RoleScreenTest`、`InventoryAddressTest` |

## 決まり

| 決まり | コード | テスト |
| :--- | :--- | :--- |
| BR24.1、BR24.2 在庫の入力の検査 | `LotRows`、`StockInputCheck` | `StockInputRulesTest` |
| BR24.3 前の在庫を置き換える | `StockWrites.replaceLots` | `StockWritesTest`、`StockSaveTest` |
| BR24.4 数えた日の記録 | `StockWrites.saveStock`、V7 | `InventorySchemaTest`、`StockWritesTest` |
| BR24.5 今日は未入力の印 | `InventoryScreenService.counts`、`inventory.html` | `StockSaveTest`、`InventoryAddressTest` |
| BR24.6 使える最後の日は保存せず求める（ADR-005） | `StockReads`、`SourceRulesTest` が禁じる日数の足し算を持たない | `StockSaveTest` |
| BR25.1 入荷予定 50 件、BR25.2 修正と削除、BR25.3 並び | `ArrivalRows`、`StockQueries` | `StockInputRulesTest`、`StockQueriesTest` |
| BR26.1〜BR26.3 版による更新 | `StockWrites.saveStock` | `StockSimultaneousTest`、`StockWritesTest` |
| BR26.4 確かめる順番 | `StockSaving.save` | `StockSaveTest` |
| BR27.1 仕入スタッフだけ、BR27.2 ない単品は NOT_FOUND | `InventoryScreenService`、`StockReads` | `StockSaveTest`、`PermissionTableTest` |
| BR27.3 保存していない変更の確かめ | `app.js`（`setUpLeaveDialog`） | e2e `StockEntryTest` |

## 条件（非機能）

| 条件 | コード | テスト |
| :--- | :--- | :--- |
| NFR1.25、NFR1.26、NFR1.29 速さ | `StockQueries`（索引で古い件を読み飛ばす）、`InventoryPartsService` | e2e `SpeedTest.在庫と入荷予定の画面と操作`（`measureSpeed`） |
| NFR1.28 単品の一覧の問い合わせ回数 | `InventoryController.itemRows`（在庫 1 回、単品 1 回） | `StockSaveTest`（`QueryCounter`） |
| NFR5.30〜NFR5.34 許可、CSRF、no-store | `StaffMenu`、`StaffPages`、`PlainText` | `PermissionTableTest`、`InventoryAddressTest` |
| NFR6.14、NFR6.16 文字の扱い | `inventory.html`（`th:text`） | `InventoryAddressTest` |
| NFR8 保存の全か無か、故障 | `Entrance`、`StockSaving` | `StockSaveTest`、`InventoryOutageTest` |
| NFR9、NFR10 ログ | `shared/EventLog.stockSaved`、`stockConflicted` | `StockLogTest` |
| NFR2.17〜NFR2.21、NFR3.6 画面（axe、キーボード、JavaScript 停止、幅） | `inventory.html`、`app.css`、`app.js` | e2e `StockEntryTest` |
| NFR8.48 表の変更が止まらない | `db/migration/V7__inventory.sql` | `InventoryUpgradeTest`、`MigrationTest` |
| NFR11.13、NFR11.14 まとまりの境目 | `inventory/package-info`、`staffconsole/package-info` | `ModuleBoundaryTest`、`SourceRulesTest` |
