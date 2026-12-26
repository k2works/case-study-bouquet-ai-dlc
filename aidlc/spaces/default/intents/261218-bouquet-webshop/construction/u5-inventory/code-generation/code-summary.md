# コードの報告 - U5 在庫と入荷予定の入力

計画の 22 ステップをすべて終えました。コミットは手元の作業ブランチだけです（push、Pull Request、マージはしていません）。

## 作ったもの、変えたもの

| まとまり | 内容 |
| :--- | :--- |
| データベース | `V7__inventory.sql`：`inventory.item_stock`、`stock_lot`、`expected_arrival` と、`(item_id, arrives_on)` の索引。今ある表には触れない |
| inventory（新規） | `internal`：入力の検査（`StockInputCheck`）、保存の順番（`StockSaving`）、書き込み（`StockWrites`）、読み取り（`StockQueries`、`StockReads`）、画面用の部品（`InventoryScreenService`）、C6（`InventoryPartsService`）ほか。`screen`：S-06 の形。`parts`：C6 の形（数えた日、入荷日ごとの在庫、入荷予定） |
| shared | `Limits`（行 50、入荷予定 50）、`EventLog`（保存、先に更新された断り）、`InputCheck.errorCount()` |
| staffconsole | `InventoryController`（S-06）、`StockEntry`、`StockErrors`、`StockField`、`PlainText`、`StaffMenu`（仕入スタッフだけ。順序 55） |
| 画面 | `templates/staff/inventory.html`、`app.js`（使える最後の日のその場の表示、保存していない変更の確かめ、行の足し外し）、`app.css` |
| 手順書 | `docs/operation/bouquet/` の手順書とコマンド一覧に、V7 の節を足す（止まる条件がないこと） |
| 設計の文書 | `interaction-spec.md` に、S-06 の誤りの文章（行 50 行、同じ入荷日の重なりなど）を足した |

## 決めたこと

- 版の比べは、軽い読み取りで先に ALREADY_UPDATED を返し、書き込みは `update … where version=?`（初めては `insert … on conflict do nothing`）。0 行なら取り消して、読み直して断る。
- 保存の成功は PRG（`?saved=1`）。先に更新された画面の「最新の内容を見る」は `POST …/latest` で、入力は読み取り専用の参考として残す。
- 行と入荷予定の書き込みは、1 つの命令にまとめた（行ごとの往復だと保存の 95 番目が 1.8 秒だったため）。
- BR24.1 の解釈：数えた日が不正なときは、それに頼る検査だけを飛ばす。51 行目の上限の誤りは 51 行目に付ける。入荷予定が 50 件を超えるときは、数えた日の欄（OUT_OF_RANGE、詳細 50）に付ける。

## 計画からのずれ

| ずれ | 理由 |
| :--- | :--- |
| V7 に `catalog.item` への外部キーを付けていない | `SourceRulesTest` と `MigrationTest` が、ほかのまとまりの表を指すことを禁じている。単品の存在は、入口で C3 を使って確かめる（NOT_FOUND） |
| 単品の一覧は 1 つの結合した問い合わせではない | `InventoryScreen.counts` と `CatalogScreen.items` を、staffconsole で合わせた。問い合わせの回数は単品の数によらず一定（NFR1.28 のテストで確認） |
| メニューの順序を 55（最後）にした | モックアップは S-04 の前だったが、仕入スタッフの最初の画面を S-04 のままにするため。メニューのテストの期待値を直した |

## テスト

- 追加：部品とデータベースのテスト 13 クラスと、画面からの通しのテスト 7 本（`StockEntryTest`）。既存では `MigrationTest`、`ModuleBoundaryTest`、`PermissionTableTest`、`RoleScreenTest`、`ScreenExpiryTest`、`SourceRulesTest`、`DatabaseTest`、e2e の `RoleMenuTest`、`SpeedTest` に U5 の行を足した。
- 「すべて確かめる」（開発者の最後の実行）：単体と結合 936 件、画面からの通し 86 件、失敗 0。行カバレッジ 97%、inventory の決まり 98%（目標 90%）。警告 0。複雑度 10 以下。
- 速さ（U5 の分、手元で測定）：S-06 を開く 95 番目 137 ms、単品を選ぶ 314 ms、保存 330 ms（古い入荷予定 1,000 件でも 373 ms）、先に更新された断り 327 ms、C6 は 15 ms と 21 ms。NFR1.25、NFR1.26、NFR1.29 を満たす。
- 受入条件、決まり、条件と、コードやテストの対応は `traceability-table.md` と `traceability.json`。
- U4 の版を V7 の後のデータベースで動かした（Step 21）：U4 のコミットを取り出して V7 を足し、使い捨てのデータベースで 189 件が通った。

## 実行しなかったテスト

| テスト | 理由 |
| :--- | :--- |
| 全体の `measureSpeed`（U1〜U4 を含む） | U5 の分だけ動かした。保存の書き方を変えたので、全体は Build and Test で動かす |
| 20 人、90 日分の負荷テスト、Safari と Edge での確認 | この Bolt の範囲外（Build and Test） |
| Step 21 の U4 版での `MigrationTest`、`SourceRulesTest`、画面からの通しのテスト | V7 の数が合わないなどのため、動かしていない |
| 最後の `verifyAll` の「何もない状態から」の通し直し | 開発者の 3 回目は、直したのが画面からのテストだけだったので、単体と結合の結果を再利用した。Unit の確認で、全部を通し直す |

## 気をつける点

- 開発者の報告では、前半の作業で、`sed -i` と python で一部のテストファイルを書き換え、何も書かない読み取りの確認を数回、シェルで動かした。成果物の内容には影響しないが、規律からは外れている。
- `aidlc/` に、U3、U4 などの、コミットされていない変更が残っている。

## レビューで残った点（U6 へ持ち越す）

| 点 | 内容 |
| :--- | :--- |
| C6 の「同じ時点」の保証（Major、READY の範囲外） | `InventoryPartsService` の `repeatable read` と読み取り専用の指定は、呼ぶ側がすでに取引の中にいると、黙って無視される。U6 が `Entrance.run` の中から C6 を呼ぶと、NFR8.47 の保証が崩れるおそれがある。U6 の構築のはじめに、伝播を新しい取引にするか、外側の取引の中から呼ぶテストを足す |
| 入荷予定の修正と削除（Minor） | 件ごとに命令を送る（最大 50 件）。今の保存は 330 ms で目標内。Build and Test の全体の `measureSpeed` で確かめて、必要なら 1 つの命令にまとめる |
| `traceability-table.md`（Minor） | BR24.4、BR25.3 の名前が `rules.md` と合わない。`traceability.json` の対応を正とする |

## Sources

- `code-generation-plan.md`、`unit-test-instructions.md`、`traceability-table.md`
- 開発者の最後の報告
