# 結合テストの手順 - フレール・メモワール WEB ショップ（U1〜U9）

テストの水準は Standard です。ここでは、Unit のあいだの境目と、本物のデータベースとブラウザーを通すテストを、どのコマンドで動かし、何を確かめるかを書きます。性能と安全のための別の手順書は作りません（20 人の負荷は `LoadTest` で、安全の確かめは各 Unit の NFR5、NFR6 のテストで扱います）。

## 1. 準備と動かし方

準備は `build-instructions.md` の 1〜2 と同じです。テストは、Testcontainers の PostgreSQL 18 に、本物の接続で動きます。代わりのもの（モック）でデータベースを置き換えることはしません。

| すること | コマンド |
| :--- | :--- |
| 部品とデータベースのテストのすべて | `apps/bouquet/gradlew -p apps/bouquet test` |
| 画面からの通しのテスト（Chromium）のすべて | `apps/bouquet/gradlew -p apps/bouquet e2eTest` |
| すべて（ビルド、検査、カバレッジを含む） | `apps/bouquet/gradlew -p apps/bouquet verifyAll --no-build-cache --rerun-tasks` |
| 1 つの Unit だけ | `apps/bouquet/gradlew -p apps/bouquet test e2eTest -Punit=u4`（u1 から u9） |
| 1 つのクラスだけ | `apps/bouquet/gradlew -p apps/bouquet test --tests 'com.bouquet.projection.ProjectionOpenTest'` |

## 2. Unit のあいだの境目の確かめ

| 境目 | 確かめること | テスト | 本物のブラウザーか |
| :--- | :--- | :--- | :--- |
| U4 注文 → U6 在庫推移（契約 C5 の出庫予定） | 受注の追加と取り消し、入荷予定の修正の後に、開き直すと結果が最新になる。取り消した受注は出庫予定に入らない。花束の構成を変えた後も、受け付け済みの受注は受注の構成の写しで数える（AC4.4.3） | `ProjectionOpenTest`（`test`） | いいえ（部品とデータベース） |
| U5 在庫 → U6 在庫推移（契約 C6 の在庫と入荷予定） | 数えた日の在庫と入荷予定から 14 日分の表を作る。数えていない単品と、数えた日が今日でない単品の案内。20 人が同時に開いても、接続の待ちで失敗する人がいない | `ProjectionOpenTest`、`ProjectionAddressTest`、`ProjectionBothMarksTest`、`InventoryAddressTest` | いいえ |
| U6 在庫推移 → U9 グラフ | グラフの数値の文字が表の在庫予定数と一致する（AC4.8.1）。マイナスの棒、代わりの文章、CSP の違反が 0 件、スクリプトが止まっていても出る | `StockChartScreenTest`、`ProjectionChartTest` | はい。`StockChartScreenTest` は、本物の Chromium（Playwright）で動かす |
| U4 注文 → U5 → U6 → U9 を、画面から通す | 単品の登録から、花束、会員登録、注文、受注の確認までを、マウス、キーボードだけ、JavaScript なしで通す | `MainFlowTest`、`ProjectionScreenTest` | はい。本物の Chromium |
| U8 電話注文 ↔ U4 WEB の注文（共有する受注の表） | 電話注文は WEB の注文と同じ表に入り、受注一覧に電話の行として出る。出庫予定に WEB の注文と同じに入り、取り消すと外れる。同じ確定用の番号の再送は、最初の注文番号を返す | `PhoneOrderEffectsTest`、`PhoneOrderTest`、`PhoneReplayTest`、`PhoneOrderScreenTest`（`test`）、`PhoneOrderScreensTest`（`e2eTest`） | `PhoneOrderScreensTest` は、本物の Chromium |
| U7 消去の道具 → U8 で作った受注 | 個人情報の消去と、消し残しの確かめが、電話注文の入口で作った受注にも動き、注文した人と届け先が残らない | `PhoneOrderEffectsTest`、`ErasedCustomerOrderTest`、`CustomerErasureTest`、`OrderErasureTest`、`ToolOperationsTest` | いいえ |
| Unit の部品の境目 | 部品どうしの入口を、許した相手だけが呼ぶ。輪がない。画面の部品から部品の中身を呼ばない | `ModuleBoundaryTest`、`SourceRulesTest`、`PermissionTableTest`（許可の表のとおりに断る） | いいえ |
| 表の形の変更の積み重ね（V1〜V7） | 空のデータベースから同じ形が作れる。前の Unit の形のデータに、次の Unit の手順が動く | `MigrationTest`、`UpgradeTest`、`OrderingUpgradeTest`、`CatalogUpgradeTest`、`InventoryUpgradeTest` | いいえ |

## 3. 20 人が同時に使う負荷テスト（NFR1.20、NFR1.27、NFR1.33、NFR1.41、NFR1.46）

| 項目 | 内容 |
| :--- | :--- |
| テスト | `apps/bouquet/src/e2eTest/java/com/bouquet/LoadTest.java`。`@Tag("speed")` が付き、`measureSpeed` だけが動かす |
| コマンド | `apps/bouquet/gradlew -p apps/bouquet measureSpeed --tests 'com.bouquet.LoadTest.*'`（約 3 分） |
| データ | 受注 9,000 件（1 日 100 件を 90 日分。1 割は取消）、単品 200 件、花束 100 件、在庫を数えた単品 20 件（在庫の行 50 行、入荷予定 50 件）。名前、電話番号、住所は、すべて例用の値 |
| 20 人 | 得意先として 20 人、スタッフ（受注スタッフと仕入スタッフの役割）として 20 人が、本物の HTTP（アプリを本当に動かし、`HttpBrowser` で話す）で同時に操作する |
| 1 回の流れ | 注文（入力、確認、確定、完了）、在庫の入力の表示、単品の一覧、在庫の保存（50 行、50 件）、在庫推移（グラフ入り、画面に `<svg` が出ることを毎回確かめる）、電話注文（開く、登録）、受注一覧 |
| くり返し | 全員がいっせいに始め、1 人あたり 30 回の流れで温めてから、60 秒以上くり返す |
| 判定 | 全体と画面ごとに、小さい順で 95 番目が 2 秒（2,000 ms）以内であること。誤り（想定した答えでない応答や例外）が 0 件であること |
| 判定の式の確かめ | `判定の式は_95_番目が_2_秒を超えると失敗する`、`判定の式は_誤りがあると失敗する`、`わざと遅くした処理を測ると_判定が失敗する`。式をわざと壊して、3 つとも失敗することを先に確かめた |
| 測る時間 | アプリが応答を返し終えるまでの時間です。ブラウザーの描画の時間は含みません。クライアントと、アプリと、データベースは、同じ PC で動きます。値は、測った手元の PC での値です |

## 4. カバレッジの目標

| 対象 | 目標 | 確かめ方 |
| :--- | :--- | :--- |
| 全体の行カバレッジ | 80% 以上（必須） | `verifyAll` の `jacocoTestCoverageVerification` |
| 在庫推移などの業務ルールの部分 | 90% を目標（届かなくても止めない） | `jacocoTestReport.csv` のパッケージごとの値 |

## 5. 結果

動かした結果は `test-results.md` にあります。
