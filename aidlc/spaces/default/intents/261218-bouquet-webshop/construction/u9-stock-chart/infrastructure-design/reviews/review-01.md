## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-26
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/infrastructure-design/cicd-pipeline.md > 内訳 B ② | 「グラフ用の値の作成が失敗しても表は出る」を、「U1 の、決まった呼び出しだけを失敗させる道具で起こす」とあるが、U1 の道具は `apps/bouquet/src/test/java/com/bouquet/testing/BrokenInsert.java` で、データベースの表への追加をトリガーで失敗させるものだけである。グラフ用の値の作成（`ChartScale`、`StockChart`、`ChartSummary`）は Spring もデータベースにも頼らない計算で、`ProjectionController.open` の try-catch の中で動く。表への追加を失敗させても、ここは失敗しない。NFR8.71 の確かめが、実装する人には起こし方が分からない | 失敗を起こす方法を決めて書く。例：グラフ用の値を作る部分を差し替えられる形にして、テストだけ例外を投げるものに替える（Spring のテスト用の差し替え）。そのために本番のコードに足す継ぎ目があれば、コードの報告に書く。「U1 の道具で起こす」の文は直す | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/infrastructure-design/cicd-pipeline.md > 段階と、足すもの（ビルド、検査）、および traceability.json | 「V8 のファイルがないこと」を CI の失敗の条件にしているが、内訳 A、B、C のどこにもなく、`build.gradle.kts` にも既存の検査がない（`db/migration` は V1〜V7）。「Spring Modulith の既存の検査」は境目だけを指し、V8 の検査は含まない。U8 は内訳 A ⑩で確かめていた | 内訳 B に「V8 がない（`db/migration` が V1〜V7 のまま）」を足すか、段階の表から外して、コードの報告での目視にする。どちらかに決める | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/infrastructure-design/infrastructure-specification.md > 速さの測り方 | `measureSpeed` は `SpeedTest`（`@Tag("speed")`、e2eTest 内）を動かす。S-07 の測定は 2 つの `@Tag("u6")` のテストで、ブラウザーから開く全体の時間を測る。「グラフ用の値を作る時間」と「テンプレートが SVG を書き出す時間」は、ブラウザーの測定では分けられない。C6 の測定のように画面の外で測る形（`measure` を使い、コントローラーの部品とテンプレートエンジンを直接呼ぶ）になるが、どのテストに足すか、テンプレートの書き出しをどう呼ぶかが書かれていない。また `measureSpeed` は `-Punit` の絞り込みが効かず（名前が `measureSpeed` のときは `speed` の印だけ）、全部を動かす約 35 分になる | 新しい測定を `SpeedTest` の中の新しいテスト（`@Tag("speed")`）として、画面の外で測る形で置くと書く。U6 の 2 つの測定は、グラフを足した状態で、そのまま再実行する。所要時間は全体で 35 分前後になることを手順書に書く | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/infrastructure-design/cicd-pipeline.md > 段階と、足すもの（部品とデータベースのテスト）、末尾の `@Tag` の段落 | 表の行は「`-Punit=u6` ... 失敗にする条件：1 つでも失敗する」と CI の条件のように書くが、CI は `bouquet-ci.yml` で `verifyAll`（`-Punit` なし）を動かすだけである。末尾の段落で手元の確かめと書いているので内容は正しいが、表の書き方が U8 の前回の指摘と同じ誤読を招く。動かすタスクも書かれていない。確認したこと：`-Punit=u6` は `test` と `e2eTest` の両方に効き、S-07 のテスト（`ProjectionOpenTest`、`ProjectionBothMarksTest`、`ProjectionAddressTest`、`StockCalculationTest`、`ProjectionInputTest`、`ProjectionScreenTest`、`InventoryPartsTest` の一部）に `@Tag("u6")` が付いていて、動く | 表の行を「CI は `verifyAll` が全部を動かすことで覆う。`-Punit=u6` は手元の確かめ」に直し、コマンドを `test e2eTest -Punit=u6` のようにタスクまで書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/infrastructure-design/cicd-pipeline.md > 内訳 B ②、および monitoring-design.md > Logs & Tracing | 「グラフの値、日付、単品の名前は出さない」（NFR10.24）という決まりを確かめるテストがない。内訳 B ② は想定外のエラーが記録されることだけで、記録の中身に値が入らないことは含まれていない | 内訳 B ② に「記録に、日付、数値、単品の名前が入らない」を足す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/infrastructure-design/infrastructure-specification.md > 手順書 | 追記先は「速さを測る手順書」と `index.md` の `measureSpeed` の行としか書かれていない。実在するのは `docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md` の「テストと速さの測定」（S-07 の測定の説明は 117〜118 行目）と `index.md` の 31 行目で、追記先として正しいが、ファイル名と節が書かれていない | 追記先を、セットアップ手順書の「テストと速さの測定」と `index.md` の `measureSpeed` の行（31 行目）と、名前で書く。所要時間の約 35 分の見直しも 1 行足す | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 検証ツール | この段の定義に挙がっていないため、実行していない | `build.gradle.kts`、`bouquet-ci.yml`、`SpeedTest`、`BrokenInsert`、`@Tag("u6")` の付き方、手順書を、手で突き合わせた |
| NFR との対応 | 合格（Major 1 件を除く） | NFR 要件の 13 件（NFR1.44〜1.46、NFR2.29〜2.32、NFR3.9、NFR5.49、NFR5.50、NFR8.71、NFR11.25、NFR11.26）はすべて `traceability.json` に載り、本文に対応がある。NFR8.71 は対応先があるが、確かめ方が実行できない（Major） |
| CI の内訳 A、B、C | ほぼ合格 | 計算、部品とデータベース、画面の通し、axe、CSP、JavaScript なし、幅 1280 px を覆う。抜けは、記録の中身（NFR10.24）、V8 の検査 |
| `-Punit=u6` と U6 の S-07 のテスト | 合格 | `test` と `e2eTest` の両方に効き、S-07 の部品、計算、画面のテストに `@Tag("u6")` がある。ただし CI の条件ではなく手元の確かめ |
| 速さの測定の置き場 | 一部合格 | `measureSpeed` は `speed` の印の `SpeedTest` を動かす。S-07 の測定の続きとして行は足せるが、画面の外で測る形にする必要がある |
| 手順書の追記先 | 合格 | セットアップ手順書の「テストと速さの測定」と `index.md` の `measureSpeed` の行は実在する |
| V8 なしとの整合 | 矛盾なし | 表を足さず V1〜V7 のまま、設計の中で矛盾はない。ただし V8 がないことを確かめる場所がない |
| 戻し方 | 合格 | グラフの部品とテンプレートを外すと U6 の版に戻り、データに影響しない。外した状態で S-07 の表が出ることを 1 回見る、とも書かれている |

### Summary

表も環境も足さず、CI の設定を変えない設計は、U6 から U8 と同じ形で実装できる。NFR の対応もほぼ揃っている。Major は 1 件で、NFR8.71（グラフの作成の失敗でも表は出る）の確かめを、U1 の `BrokenInsert` で起こすと書いているが、これは表への追加を失敗させるもので、データベースに触れないグラフの計算は失敗させられない。実装の前に、失敗の起こし方を決めることを勧める。READY とする。
