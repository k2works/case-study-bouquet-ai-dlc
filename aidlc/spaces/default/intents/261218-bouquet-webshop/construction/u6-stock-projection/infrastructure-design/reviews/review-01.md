## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/infrastructure-design/traceability.json > upstream_ids / coverage | NFR 設計のトレーサビリティ（33 件）にある NFR8.47（U5 の条件。外側の取引の中でも守る）が、インフラ設計のトレーサビリティ（32 件）にない。実質は cicd-pipeline.md の内訳 B ②が確かめているが、対応の行がなく、追えない。 | upstream_ids と coverage に NFR8.47 を足し、対象を cicd-pipeline.md 内訳 B ②、infrastructure-specification.md 安全の確認（C6 の行）にする。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/infrastructure-design/cicd-pipeline.md > 内訳 B ②、infrastructure-specification.md > Deployment 大きさ | 外側の取引の中から C6 を呼ぶ 5 並列は、1 回に接続 2 本なので計 10 本で、上限 10 本とちょうど同じ。余裕がない。テストの準備や別の処理が接続を 1 本でも握ると、全員が 2 本目を待ち合い、3 秒で失敗する。「上限の半分以下」という文は成り立つが、テストが不安定になる。 | 5 並列のとき、ほかに接続を握る処理がないことを前提に書く。あるいはテスト用に上限を決めて測る。または並列数を 4 にして余裕を持たせる。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/infrastructure-design/cicd-pipeline.md > 内訳 B ③ | 「20 並列でも接続が尽きない」は、上限 10 本に対して 20 人なので、実際には短い間に尽きて待ち行列ができる。守るべき条件は、待ち 3 秒を超えず、誰も失敗しないこと。 | 期待値を「20 並列で、接続の待ちのタイムアウトが 1 件も出ない」に直す。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/infrastructure-design/cicd-pipeline.md > 速さを測るテストの段落、内訳 B ⑧ | 「すべて確かめるは U5 の後に測り直す」は、U6 のテストを足した後の所要時間を指すはずで、U5 のままだと古い。また B ⑧ の「10 秒以内」は秒数を CI の期待値に使っていて、「CI に秒数を含めない」という書き方と食い違って見える。 | 「U6 のテストを足した後に測り直し」に直す。B ⑧ は、失敗の注入で即座に決まった文章が出ること（NFR8.56 の上限は 10 秒の待ちで、CI の秒数の期待ではない）と書き分ける。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 索引の突き合わせ（V3、V6） | `customer_order_shipping_status_index (shipping_date, status)` が V6 にある。`customer_order_component` の主キーは `(order_number, line_no)` | 「今ある索引で足りる」「V8 を作らない」の前提と合う。構成の行に単品の索引はなく、判断（Q1 A）のとおり。NFR 設計の「両方の索引」は、結合の仕方で足りる見込みになり、測って確かめる条件が付いている |
| application.yml | `maximum-pool-size: 10`、`connection-timeout: 3000`。JPA は使わず Spring Data JDBC なので、取引の外で接続を握り続ける仕組み（open-in-view）はない | 1 回の操作 1 本まで、という前提と合う |
| build.gradle.kts | `speed` の目印のテストは通常の test と CI から除外。`measureSpeed` は別 | 速さの測定は CI に入らない、という決まりと合う |
| NFR トレーサビリティの集合比較 | NFR 設計 33 件、インフラ設計 32 件。差は NFR8.47 のみ | 上の 1 件目の指摘 |

### Summary

構造上の欠陥はなく、V8 を作らない判断は V3、V6 の実際の索引と合っています。接続の数の計算も（20 並列は 1 本ずつ、5 並列は 2 本ずつ）上限 10 本、待ち 3 秒と矛盾しません。ただし NFR8.47 の追跡漏れと、5 並列がちょうど上限になる点など、軽微な直しがあります。
