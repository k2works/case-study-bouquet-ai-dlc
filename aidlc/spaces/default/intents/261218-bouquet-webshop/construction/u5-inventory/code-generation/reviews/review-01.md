## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | apps/bouquet/src/main/java/com/bouquet/inventory/internal/InventoryPartsService.java > コンストラクター（snapshot の TransactionTemplate） | C6 の「同じ時点」（NFR8.47）は、`repeatable read` の取引を自分で開けたときだけ守られます。すでに取引の中から呼ばれると（U6 が `Entrance.run` の中で呼ぶ形が自然です）、Spring は既定の伝播（REQUIRED）で外側の取引に加わり、`repeatable read` と `read only` は黙って無視されます。外側は既定の水準なので、記録、在庫の行、入荷予定の 3 回の読み取りが別々の時点を見るおそれがあります。`InventoryPartsTest` と `SpeedTest` は取引の外から直接呼ぶ形だけで、この場合を確かめていません | `snapshot` の伝播を REQUIRES_NEW にして、呼ぶ側の取引に関係なく C6 が自分の時点を持つようにします。または、外側の取引の中から呼んでも同じ時点を返すテストを足します（読み取りの間に保存を入れる既存のテストを、`Entrance.run` の中で動かす形）。どちらを採るかを U6 の設計に書きます | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u5-inventory/code-generation/traceability-table.md > 決まりの表（BR24.4、BR25.3 の行） | 決まりの名前が rules.md と合っていません。BR24.4 は「0 本の在庫を保存できる」ですが「数えた日の記録」と書かれています。BR25.3 は「数えた日より前の入荷予定は、計算に入れず、消さずに残す」ですが「並び」と書かれ、コードも `StockQueries` だけです。実際に確かめている `StockSaveTest`（数えた日を前の日に直す）、`StockInputRulesTest`、`InventoryPartsTest`、`ArrivalRows.checkLimit`、`InventoryPartsService` が載っていません | BR24.4 と BR25.3 の行を決まりの文言に直し、BR25.3 の対応先に `InventoryPartsService`、`StockReads`、`ArrivalRows`、上記のテストを足します | New |
| R-03 | Minor | apps/bouquet/src/main/java/com/bouquet/inventory/internal/StockWrites.java > changeArrival、deleteArrivals | 在庫の行と入荷予定の追加は 1 つの命令にまとめましたが（baf96b1。置き場所だけを文字列で作り、値は渡しているので、注入のおそれはありません）、修正と削除は件ごとに命令を送ります。最大 50 件の往復が残り、同じ理由で遅くなる余地があります。いまの測定（保存 330 ms）は目標内です | 今は直さなくても構いません。Build and Test の全体の `measureSpeed` で保存の 95 番目を確かめ、目標に近いときは修正と削除も `update ... from (values ...)` と `delete ... where arrival_id = any(?)` にまとめます | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 検証ツール（ステージ定義の一覧） | 実行していません。コードと設計の読み取りだけです | 開発者の報告にある、すべて確かめる 936 件と 86 件の通過、カバレッジ 97%（inventory の決まり 98%）、警告 0 は、こちらでは再実行していません。code-summary.md の記載を根拠にしており、Unit の確認での再実行に委ねます |

### Summary

設計とコードは合っています。V7 の 3 つの表、版の比べ（軽い読み取り、断り、検査、版つきの書き込み）、同時の初回の保存（`on conflict do nothing`）、数え直しの置き換え、BR25.3 の扱い、数量 0 の行、C3 だけで求める使える最後の日、まとまりの境目、仕入スタッフだけの入口、ログに氏名や単品の名前が出ないことを、コードとテストで確認しました。条件の値を弱めた形跡はなく、一括 insert の変更も意図どおりです。計画からの 2 つのずれ（外部キーなし、単品の一覧を結合しない）は、境目の規則と NFR1.28 のテストに裏づけられ、妥当です。残る懸念は、C6 の同じ時点が取引の中から呼ばれると崩れうること（Major 1 件）と、記録の細かな食い違い（Minor 2 件）で、READY の範囲です。
