# Unit をまたぐ追跡の確かめ：mvp（U1〜U9）

## 判定

**不合格（fail）**。`aidlc engine sensor-traceability --stage build-and-test` を 2026-12-25 に統合先 `claude/windows-aidlc-run`（`c9b8f7e`）で動かし、その出力（`"pass": false`、`"uncovered": ["NFR9"]`）から書きました。verify と perf を流し直したあと（2026-12-25T04:31Z ごろ）にもう一度動かし、同じ出力でした。

| 種類 | 数 | 作られている（covered） | 作られていない（uncovered） |
| :--- | ---: | ---: | ---: |
| 機能の要件（FR） | 55 | 55 | 0 |
| 非機能の要件（NFR1〜NFR14） | 14 | 13 | 1（NFR9） |
| 受入条件（AC） | 101 | 101 | 0 |
| 合計 | 170 | 169 | 1 |

出力に `handed_off`（別の Unit に渡したまま、どの Unit も作っていないもの）はありません。

## 作られていないもの（承認の場で示す指摘）

| ID | 理由（出力のまま） | 持ち主 | 対象のファイル | 次にすること |
| :--- | :--- | :--- | :--- | :--- |
| NFR9 | `not_built`：`u5-order-desk: NFR9.20`。U5 の code-generation の traceability で `Deferred`（人の確認待ち。`OrderDeskUsabilityIT` が `target/u5-screens/` に残す写真 26 枚と画面を、依頼者が確認の表で確かめるまで済んでいない） | U5（code-generation）、人の確かめ | `inception/refined-mockups/accessibility-checklist.md` の確認の表 | 依頼者が確認の表で S2 の U5 の状態を確かめ、不合格 0 件を記録する |

あわせて、NFR9 の中で `not_applicable` になっているものがあります。

- `u4-web-order: NFR9.16`：「人が最後の承認で確かめる。画面の写真 28 枚を `apps/bouquet/target/u4-stage5/` に置いた」。どの Unit の試験も作っていない人の確かめで、`handed_off` ではありませんが、人が確かめるまでは済んでいません（`build-and-test-summary.md` で Unverified）

## 非機能の要件（Unit ごとの細目）

| ID | 判定 | 細目を持つ Unit | `not_applicable`（出力のまま、要約） |
| :--- | :--- | :--- | :--- |
| NFR1 | covered | U1〜U9 | U8 の NFR1.1、1.2、1.13、1.16、1.12（U1、U3、U4 の要件への参照） |
| NFR2 | covered | U1〜U9 | U4 の NFR2.11、U8 の NFR2.19（参照） |
| NFR3 | covered | U1〜U9 | U4 の NFR3.1、3.4（参照） |
| NFR4 | covered | U1、U2、U3、U9 | なし |
| NFR5 | covered | U1、U7 | なし |
| NFR6 | covered | U1、U7、U8、U9 | U8 の NFR6.1（参照） |
| NFR7 | covered | U1〜U9 | U4 の NFR7.4、7.2（参照） |
| NFR8 | covered | U1、U3〜U9 | U4 の NFR8.1、8.3、8.2（参照） |
| NFR9 | **uncovered** | U1〜U9 | U4 の NFR9.16（人の確かめ）。`not_built`：U5 の NFR9.20 |
| NFR10 | covered | U1〜U9 | なし |
| NFR11 | covered | U2〜U5、U8、U9 | なし |
| NFR12 | covered | U1〜U9 | なし |
| NFR13 | covered | U1〜U9 | なし |
| NFR14 | covered | U1〜U9 | U4 の NFR14.1（参照） |

`not_applicable` の「参照」は、ほかの Unit の細目をそのまま使い、その Unit では続きの細目で確かめるという意味で、どれも参照先の Unit が作っています。

NFR11 の行に U1、U6、U7 が出ないのは、U1 の NFR11.1〜11.4、U6 の NFR11.10、11.11、U7 の NFR11.25〜11.27 などが、code-generation の traceability.json に載っていないためです。試験はあります（`EntryTest`、`CatalogScreensTest`、`OrderScreensTest`、`ProjectionScreenTest`、`StaffAccessLogTest`、`StaffCommandsTest`。`build-and-test-summary.md` の行を参照）。追跡の記録に載せ漏れがあるという指摘で、作られていないものではありません。

## 機能の要件

どの FR も、受入条件を通して作られています。

| FR | 通る受入条件 |
| :--- | :--- |
| FR1.1、FR1.2 | AC1.1.1〜AC1.1.7 |
| FR1.3 | AC1.2.1〜AC1.2.8、AC1.3.1〜AC1.3.5 |
| FR1.4、FR1.5 | AC1.2.1〜AC1.2.8 |
| FR1.6 | AC1.1.1〜AC1.1.7、AC1.3.1〜AC1.3.5 |
| FR1.7 | AC1.3.1〜AC1.3.5、AC3.3.1〜AC3.3.3 |
| FR1.8、FR4.7、FR4.8、FR4.15 | AC4.5.1〜AC4.5.5 |
| FR2.1 | AC2.1.1〜AC2.1.3 |
| FR2.2、FR2.3、FR2.4、FR2.7、FR2.11、FR2.12 | AC2.2.1〜AC2.2.7 |
| FR2.5 | AC2.3.1〜AC2.3.3 |
| FR2.6、FR2.8、FR2.9、FR2.10 | AC2.4.1〜AC2.4.6 |
| FR3.1、FR3.2 | AC3.1.1〜AC3.1.4 |
| FR3.3 | AC3.2.1〜AC3.2.3 |
| FR3.4 | AC3.3.1〜AC3.3.3 |
| FR4.1、FR4.18 | AC4.1.1〜AC4.1.6 |
| FR4.2 | AC4.2.1〜AC4.2.4 |
| FR4.3、FR4.4、FR4.5 | AC4.3.1〜AC4.3.6 |
| FR4.6、FR4.9、FR4.10、FR4.13、FR4.14、FR4.17 | AC4.4.1〜AC4.4.6 |
| FR4.11 | AC4.4.1〜AC4.4.6、AC4.5.1〜AC4.5.5 |
| FR4.12 | AC4.6.1〜AC4.6.3 |
| FR4.16 | AC4.1.1〜AC4.1.6、AC4.2.1〜AC4.2.4 |
| FR5.1〜FR5.5、FR5.7 | AC5.1.1〜AC5.1.8 |
| FR5.6 | AC5.2.1〜AC5.2.5 |
| FR6.1、FR6.2 | AC6.1.1〜AC6.1.4 |
| FR7.1〜FR7.4 | AC7.1.1〜AC7.1.5 |

## 受入条件

パスは `apps/bouquet/src/<test|main>/java/com/example/bouquet/` から先です。どの受入条件の試験も、`npx gulp bouquet:verify`（2026-12-25、1,443 件と 246 件、失敗 0）で通りました。画面の試験（`*IT`）は Chrome と Edge（Playwright、本物のブラウザーのエンジン）で動きます。`OrderCancelFlowIT` と `PhoneOrderFlowIT` は Chrome だけです。

| AC | 判定 | 作った Unit と対象のファイル |
| :--- | :--- | :--- |
| AC1.1.1 | covered | U1 `main:productcatalog/application/ProductCatalog.java`、U3 `test:productcatalog/application/ProductCatalogTest.java` |
| AC1.1.2 | covered | U3 `test:gateway/CatalogSavingTest.java` |
| AC1.1.3 | covered | U3 `test:productcatalog/domain/CatalogRulesTest.java` |
| AC1.1.4〜AC1.1.6 | covered | U3 `test:gateway/CatalogEditScreensTest.java` |
| AC1.1.7 | covered | U3 `test:gateway/CatalogRemovalTest.java` |
| AC1.2.1 | covered | U1 `main:productcatalog/application/ProductCatalog.java`、U3 `test:productcatalog/application/ProductCatalogTest.java` |
| AC1.2.2、AC1.2.3 | covered | U3 `test:productcatalog/domain/CatalogRulesTest.java` |
| AC1.2.4 | covered | U3 `test:gateway/CatalogSavingTest.java` |
| AC1.2.5 | covered | U3 `test:screen/CatalogEditScreenIT.java`（Chrome、Edge） |
| AC1.2.6 | covered | U3 `test:screen/CatalogAndStockScreenIT.java`（Chrome、Edge） |
| AC1.2.7、AC1.2.8 | covered | U3 `test:productcatalog/domain/PhotoCheckTest.java` |
| AC1.3.1、AC1.3.2 | covered | U3 `test:gateway/CatalogSavingTest.java` |
| AC1.3.3〜AC1.3.5 | covered | U3 `test:gateway/CatalogEditScreensTest.java` |
| AC2.1.1 | covered | U3 `test:gateway/CatalogEditScreensTest.java`、U4 `test:gateway/BouquetListTest.java` |
| AC2.1.2 | covered | U3 `test:screen/OrderScreenIT.java`（Chrome、Edge）、U4 `test:gateway/BouquetListTest.java` |
| AC2.1.3 | covered | U1 `main:storefrontui/BouquetListController.java`、U3 `test:gateway/OrderScreensTest.java`、U4 `test:gateway/BouquetListTest.java` |
| AC2.2.1 | covered | U1 `main:ordering/domain/DeliveryPeriod.java`、U4 `test:ordering/domain/OrderInputRulesTest.java` |
| AC2.2.2 | covered | U1 `main:ordering/application/Ordering.java`、U4 `test:ordering/domain/OrderInputRulesTest.java` |
| AC2.2.3 | covered | U1 `main:ordering/application/Ordering.java`、U4 `test:ordering/application/OrderInputExamplesTest.java` |
| AC2.2.4 | covered | U4 `test:gateway/EntryRulesTest.java` |
| AC2.2.5 | covered | U4 `test:ordering/domain/OrderTextTest.java` |
| AC2.2.6 | covered | U1 `main:storefrontui/OrderEntryController.java`、U4 `test:screen/EntryValidationScreenIT.java`（Chrome、Edge） |
| AC2.2.7 | covered | U4 `test:screen/EntryValidationScreenIT.java`（Chrome、Edge） |
| AC2.3.1 | covered | U1 `main:storefrontui/ConfirmationScreen.java`、U4 `test:gateway/OrderEditTest.java` |
| AC2.3.2 | covered | U4 `test:gateway/OrderEditTest.java` |
| AC2.3.3 | covered | U4 `test:gateway/OrderRoundTripTest.java` |
| AC2.4.1〜AC2.4.3 | covered | U1 `main:ordering/application/Ordering.java`、U4 `test:gateway/PlacementAnswersTest.java` |
| AC2.4.4、AC2.4.5 | covered | U4 `test:ordering/application/OrderingTest.java` |
| AC2.4.6 | covered | U4 `test:gateway/SlowPlacementScreenIT.java`（Chrome、Edge） |
| AC3.1.1、AC3.1.4 | covered | U1 `main:staffui/OrdersController.java`、U5 `test:gateway/OrderDeskScreenTest.java` |
| AC3.1.2 | covered | U1 `main:ordering/infrastructure/JdbcOrderRepository.java`、U5 `test:gateway/OrderDeskScreenTest.java` |
| AC3.1.3、AC3.2.1、AC3.2.3 | covered | U5 `test:ordering/infrastructure/OrderListQueriesTest.java` |
| AC3.2.2、AC3.3.1 | covered | U5 `test:gateway/OrderDeskScreenTest.java` |
| AC3.3.2 | covered | U5 `test:ordering/application/OrderingTest.java` |
| AC3.3.3 | covered | U5 `test:screen/OrderDeskScreenIT.java`（Chrome、Edge） |
| AC4.1.1、AC4.1.4、AC4.1.6 | covered | U1 `main:inventory/application/Inventory.java` |
| AC4.1.2 | covered | U1 `main:staffui/StockController.java` |
| AC4.1.3 | covered | U2 `test:gateway/ArrivalScreenTest.java` |
| AC4.1.5 | covered | U2 `test:gateway/StockScreenTest.java` |
| AC4.2.1 | covered | U6 `test:gateway/ProjectionScreenTest.java` |
| AC4.2.2 | covered | U2 `test:inventory/application/ArrivalPlanTest.java`、U6 `test:gateway/ProjectionScreenTest.java` |
| AC4.2.3 | covered | U2、U6 `test:gateway/ArrivalScreenTest.java` |
| AC4.2.4 | covered | U2 `test:screen/ArrivalPlanScreenIT.java`（Chrome、Edge）、U6 `test:inventory/application/ArrivalPlanTest.java` |
| AC4.3.1 | covered | U2 `test:inventory/application/ReceiveArrivalTest.java`、U6 `test:gateway/ReceiptScreenTest.java` |
| AC4.3.2、AC4.3.3、AC4.3.6 | covered | U6 `test:gateway/ProjectionScreenTest.java` |
| AC4.3.4 | covered | U6 `test:inventoryprojection/domain/MaterialForecastTest.java` |
| AC4.3.5 | covered | U6 `test:screen/ProjectionScreenIT.java`（Chrome、Edge） |
| AC4.4.1、AC4.4.3、AC4.4.5、AC4.4.6 | covered | U6 `test:gateway/ProjectionScreenTest.java` |
| AC4.4.2 | covered | U6 `test:screen/OrderToProjectionScreenIT.java`（Chrome、Edge） |
| AC4.4.4 | covered | U1 `main:inventoryprojection/application/InventoryProjection.java`、U6 `test:gateway/ProjectionScreenTest.java` |
| AC4.5.1〜AC4.5.5 | covered | U6 `test:inventoryprojection/domain/MaterialForecastTest.java` |
| AC4.6.1、AC4.6.3 | covered | U6 `test:gateway/ProjectionScreenTest.java` |
| AC4.6.2 | covered | U6 `test:inventoryprojection/domain/MaterialForecastTest.java` |
| AC5.1.1 | covered | U1 `main:gateway/StaffGateFilter.java`、U7 `test:staffaccess/application/StaffAccessTest.java` |
| AC5.1.2 | covered | U1 `main:gateway/StaffGateFilter.java`、U7 `test:gateway/SessionGateTest.java` |
| AC5.1.3 | covered | U1 `main:staffui/LoginController.java`、U7 `test:gateway/SessionExpiryTest.java` |
| AC5.1.4 | covered | U7 `test:staffaccess/domain/LoginFailureTest.java` |
| AC5.1.5 | covered | U7 `test:gateway/SessionTimeoutScreenIT.java`（Chrome、Edge） |
| AC5.1.6 | covered | U1 `main:staffaccess/application/StaffAccess.java`、U7 `test:gateway/SessionTimeoutScreenIT.java`（Chrome、Edge） |
| AC5.1.7、AC5.1.8 | covered | U7 `test:staffaccess/application/StaffAccessTest.java` |
| AC5.2.1 | covered | U1 `main:bootstrap/RegisterStaffCommand.java`、U7 `test:bootstrap/RegisterStaffCommandTest.java` |
| AC5.2.2 | covered | U7 `test:bootstrap/RegisterStaffCommandTest.java` |
| AC5.2.3、AC5.2.4 | covered | U7 `test:bootstrap/StaffCommandsTest.java` |
| AC5.2.5 | covered | U1 `main:staffaccess/infrastructure/Pbkdf2PasswordHasher.java`、U7 `test:bootstrap/StaffCommandsTest.java` |
| AC6.1.1、AC6.1.2 | covered | U8 `test:gateway/PhoneOrderFlowIT.java`（Chrome） |
| AC6.1.3 | covered | U8 `test:gateway/PhoneOrderCheckTest.java` |
| AC6.1.4 | covered | U8 `test:gateway/PhoneOrderRulesTest.java` |
| AC7.1.1 | covered | U9 `test:gateway/OrderCancelFlowIT.java`（Chrome） |
| AC7.1.2 | covered | U9 `test:gateway/OrderCancelNoticeTest.java` |
| AC7.1.3、AC7.1.4 | covered | U9 `test:gateway/OrderCancelDeskTest.java` |
| AC7.1.5 | covered | U9 `test:gateway/StorefrontCancelAbsenceTest.java` |

AC4.1.1、AC4.1.2、AC4.1.4、AC4.1.6 は、出力の対象がプロダクションのファイルだけで、試験のファイルが挙がっていません。在庫の入力の試験（`StockScreenTest`、`CatalogAndStockScreenIT` など）は verify で通っていますが、追跡の記録が試験を名指していない点を、指摘として残します。
