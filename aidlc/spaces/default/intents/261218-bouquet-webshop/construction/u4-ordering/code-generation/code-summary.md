# コード生成の要約（u4-ordering：注文と受注）

## 作ったもの、変えたもの

一覧は `source-manifest.json` にあります。主なものは次のとおりです。

- データベース：`V6__ordering_revision.sql`（取消の 3 項目、提出キーの一意制約、索引 4 つ、整合の制約）
- 受注の部品：`OrderInputCheck`、`OrderReads`、`OrderWrites`、`OrderQueries`、`OrderPlacement`、`OrderCancellation`、`OrderListing`、`OrderingPartsService`、`OrderingParts`、`OutboundDay`、`shared/DeliveryWindow`
- 画面：得意先の注文の入力（届け日の範囲、項目ごとの誤り）と完了（取り消し済みの表示）。スタッフの受注の一覧、詳細、取り消しの確認、取り消し（ダイアログとスクリプトなしの両方）
- 運用：`OrderingRepair`、`OrderingRepairCommand`、`OrderingTables`、Gradle の `findDuplicateSubmissions`、`reissueSubmissionKey`、`MigrationFailureAnalyzer` の件数の案内
- 手順書：`docs/operation/bouquet/` の 2 ファイル

## 主な判断

- 受注の確定は 1 つの保存のまとまりで書き、同じ提出キーの再送は最初の注文番号を返す（NFR8.25、NFR1.23）。
- 取り消しは 1 回の更新で状態と 3 項目を書き、0 行のときは読み直して理由を決める（NFR8.26）。
- 取り消しの競合は 409 と文言で返し、出荷日の前日を過ぎたら `CANCEL_TOO_LATE`。
- 重なった提出キーの付け替えは `reissued-<n>` の形。V6 適用済みの表では断る。実際の手元のデータベースには動かしていない。
- 出庫予定の集計は 90 日で 95 番目 135〜303 ms だったため、`item_id` の索引（V7）は足していない（Step 22）。

## テストの数とカバレッジ（すべて確かめる、何もない状態から）

- 単体と結合のテスト：813 件、失敗 0、スキップ 0
- E2E テスト：79 件、失敗 0、スキップ 0
- 行カバレッジ：97.6%（2,912 / 2,985 行）。ordering 全体は 95.9%
- Checkstyle、Spotless、`-Xlint:all -Werror`、ESLint：警告 0 件。複雑度の検査も合格
- かかった時間：「すべて確かめる」13 分 36 秒。「速さを測る」全体は 33 分 20 秒

## 速さ（95 番目、9,000 件の受注、1 割が取消）

| 操作 | 95 番目 | 上限 |
| :--- | ---: | ---: |
| S-03 一覧（条件なし） | 114 ms | 1 秒 |
| S-03 一覧（絞り込み） | 104 ms | 1 秒 |
| S-03 一覧（最後のページ） | 204 ms | 1 秒 |
| S-11 詳細 | 133 ms | 1 秒 |
| 受注を取り消す | 186 ms | 1 秒 |
| S-02a 注文の入力 | 154 ms | 1 秒 |
| 注文を確定する | 387 ms | 1 秒 |
| 確定の再送 | 183 ms | 1 秒 |
| 確定の断り（範囲の外） | 198 ms | 1 秒 |
| 確定の断り（販売停止） | 243 ms | 1 秒 |
| 出庫予定の集計（90 日） | 135 ms | 0.5 秒 |

別の画面では、得意先の確定（全体の流れ）が 95 番目 833 ms でした。上限の 1 秒以内ですが、余裕は小さいです。個々の最大値には 2〜4 秒のものがあります（1 回きりの外れ値で、基準は 95 番目）。

## 動かさなかったもの、確かめきれていないもの

- Step 24：U3 のコードそのものを取り出して V6 の後のデータベースで動かすことは、していません。代わりに `OrderingUpgradeTest` が、V5 までの手順だけを知る Flyway を V6 の後のデータベースで動かして止まらないこと、その後に受注を入れられることを確かめています。
- 手元の本物のデータベースに対する `findDuplicateSubmissions`、`reissueSubmissionKey` は動かしていません（使い捨てのデータベースの自動テストのみ）。
- 20 人の負荷テスト、Safari と Edge は計画の範囲外です。
- JavaScript なしの取り消し確認ページは、axe が JavaScript を必要とするため、自動のアクセシビリティ検査をしていません。

## 計画からのずれ

- 契約の足し：`FieldReason.TOO_EARLY`、`TOO_LATE`、`RefusalReason.CANCEL_TOO_LATE`、`OrderListRow.channel`。
- S-02b の「届け日を選び直す」リンクは、S-02a を入力のまま再表示し、項目の誤りを出す（422）形にした。
- 取り消しの成功は、リダイレクトせずに詳細を直接表示し、`role="status"` の知らせを出す。
- 注文の入力の誤りは、項目ごとの文言にしたため、全体の案内が「n か所を直してください。」に変わった。`ScreenTest`、`AccessibilityTest` を合わせた。
- 個人情報の消去の印は、保存された文字をそのまま表示するだけ（U7 が形を決める）。
- E2E テストは、画面の実装の後に書いた（HTTP の水準の Red は Step 12 で記録済み）。E2E 専用の Red はない。
- 一部のコミットで、構造の変更と動作の変更が同じ範囲に入っている（`ea2542c`、`704feee`、`fdd4706`、`f93aab5`。「構造の変更と動作の変更を別のコミットにする」決まりに反している。取り消して分け直すのは履歴を書き換えるので、していない）。
- 計画の「20 人の同時のテスト」（NFR1.20）に対し、実際の同時のテストは 6、10、20 件の組み合わせで、20 人が確定、取り消し、一覧を同時に使うテストそのものではない。
- Step 24（U3 の版を V6 の後のデータベースで動かす確認）は、計画のチェックを入れていない。`OrderingUpgradeTest` が代わりに確かめる範囲は上のとおりで、実施するか、行わないかはオーナーの判断に残している。
- 手作業の逸脱：途中、アプリのソースとテストの一部を、シェルのスクリプトで書き換えた箇所がある（`aidlc/` の下ではない）。
- トレーサビリティの対応先は、IDごとに分類して割り当てたもので、1 件ずつ本文の参照で検証したものではない。AC1.2.2 のうち在庫の推移は U5 と U6 の範囲。

## 受入条件と、コードやテストの対応

`traceability.json` に、すべての ID の対応先を書きました。ストーリーごとの主な対応は次のとおりです。

| ストーリー | 主なコード | 主なテスト |
| :--- | :--- | :--- |
| US1.2 届け日の計算 | `shared/DeliveryWindow` | `DeliveryWindowTest`、`OrderScreenTest` |
| US2.4 注文の入力 | `OrderInputCheck`、`OrderController`、`OrderField` | `OrderInputCheckTest`、`OrderScreenTest`、`OrderingScreensTest` |
| US2.5 注文の確定 | `OrderWrites`、`OrderPlacement` | `OrderWritesTest`、`StoppedBouquetOrderTest`、`OrderingOutageTest` |
| US3.1 受注の一覧 | `OrderQueries`、`OrderListing`、`OrdersController` | `OrderQueriesTest`、`OrderScreenTest`、`OrderingScreensTest` |
| US3.2 受注の詳細 | `OrderReads`、`order-detail.html` | `OrderScreenTest` |
| US3.3 受注の取り消し | `OrderCancellation`、`OrderWrites` | `OrderWritesTest`、`OrderScreenTest`、`OrderingScreensTest` |
| US5.2 役割の画面 | `StaffMenu` | `PermissionTableTest` |
| 運用（NFR8.35〜36） | `V6`、`OrderingRepair` | `OrderingUpgradeTest`、`OrderingRepairTest`、`MigrationFailureTest` |
