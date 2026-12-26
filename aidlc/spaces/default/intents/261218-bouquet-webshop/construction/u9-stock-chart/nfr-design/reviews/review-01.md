## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-26
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-design/traceability.json > upstream_ids と coverage | NFR8.71、NFR11.25、NFR11.26 は logical-components.md が扱っているのに、traceability.json の upstream_ids と coverage にない。logical-components.md を対象にした行が 1 つもない | NFR8.71、NFR11.25、NFR11.26 を upstream_ids と coverage に足し、target を logical-components.md にする | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-design/security-design.md > 許す属性 と nfr-requirements/security-requirements.md > NFR5.50 | 設計は許す属性に `text-anchor`、`aria-hidden`、`focusable` を足した。要件の NFR5.50 は「位置と大きさ、`class`、`role`、`aria-label`、`viewBox` 程度」のままで、確かめの一覧が 2 つになる。`aria-hidden` を付ける要素と、`title` 要素に何を入れるかも書かれていない。`text-anchor` は属性なので現在の CSP（`default-src 'self'` で `style-src` なし）では止まらない（問題なし） | NFR5.50 の許す属性の一覧を設計と同じに揃え、画面テストが使う一覧を 1 つにする。`aria-hidden` を付ける要素（棒の数値や日付）と `title` の使い道を決めて書く。使わないなら `title` と `focusable` を一覧から外す | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-design/logical-components.md > 受け持ちと依存の向き（境目の検査）、確かめと計測 | 既存の境目の検査（`ModuleBoundaryTest`）は Spring Modulith のまとまり単位だけを見る。`projection.internal` への依存は Modulith が内部のパッケージとして既に止めるので、「足す」検査は新しくならない。一方「`ChartScale` などが Spring やデータベースを import しない」は、現在どの検査にも入っていない。ArchUnit はビルドに明示されておらず、足すなら新しいライブラリの承認が要る | 何で確かめるかを決めて書く。例：Modulith の既存の検査で足りることを明記し、クラス単位の import の制限は、ArchUnit を足す承認を取るか、単体テストでクラスの import を読む形にする | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-design/logical-components.md > 失敗のときの動き（NFR8.71） | 現在の `ProjectionController` は `pages.open` の中で `showOr` の関数の中でモデルを作るので、そこで try-catch して `EventLog.fault(操作名, 例外)` を呼び、グラフ用の値だけを足さない形は実現できる（読み取りの失敗は既存の `Result.Failed` の分岐のまま）。ただし、操作名、モデルに入れる名前、グラフ用の値がないときのテンプレートの分岐（`th:if`）、グラフの部品を作るのは `NORMAL` のときだけであること（`NOT_COUNTED` と `NO_ITEMS` では `view` が null か空）が設計にない | 操作名（例：`staff.projection.chart`）、モデルの名前、テンプレートで値がないときにグラフの部分を出さないこと、`NORMAL` のときだけ作ることを書く。グラフがないときに表の近くへ一言添えるかも決める | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-design/performance-design.md > 1 秒の使い道 と nfr-requirements/performance-requirements.md > NFR1.45 | NFR1.45 は「グラフの値の計算と SVG の書き出しの時間」を別に報告するとしているが、設計は「14 個の値の計算」だけを測るとしていて、Thymeleaf の書き出しの分が含まれない。`measureSpeed` は画面からの通しのテストで動くので、計算だけを取り出す方法も書かれていない | 測る範囲（計算だけか、書き出しを含むか）を要件と揃える。測る方法（部品を直接呼んで測る、応答の時間との差を出す、など）を決めて書く | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-design/performance-design.md > グラフの作り方（描く） | SVG の位置の属性は `th:x` のような標準の書き方がなく、`th:attr="x=${bar.x},y=${bar.y},..."` と `viewBox` を使う。`th:each` で `rect`、`line`、`text` を出すこと自体は、Thymeleaf の HTML モードでできる（現在のテンプレートも `th:each` を使っている）。しかし、これを設計は書いておらず、実装者が迷う。数値は整数なので桁区切りは付かないが、マイナスの数値の文字（U+2212）は部品が文字列で渡す必要がある | `th:attr` で出す属性の一覧と、数値は部品が作った整数または文字列をそのまま出すこと（`#numbers` を使わない）を書く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 現在のコードの確認（`ResponseHeaders`） | CSP は `default-src 'self'` で `style-src` なし | `style` 属性と `<style>` は止まる。SVG の表現属性（`text-anchor` など）と `class` は止まらない。設計の CSP の記述は正しい |
| 現在のコードの確認（`ProjectionController`、`StaffPages`、`EventLog`） | `pages.open` と `showOr` の関数の中で try-catch でき、`EventLog.fault` が使える | NFR8.71 は現在の構造で実現できる（上の Minor の補足は必要） |
| 現在のコードの確認（`ModuleBoundaryTest`） | Spring Modulith のまとまり単位の検査だけ | クラス単位の import の検査はない（上の Minor） |
| U6 の記載との突き合わせ | NFR1.33、NFR1.34、NFR10.24 は U6 の記載と矛盾しない | U6 と矛盾はない |

### Summary

Critical と Major はなく、設計から実装できます。Thymeleaf で SVG を出す方法、CSP との相性、ProjectionController の失敗の扱いは、現在のコードで成り立ちます。直すべきは、許す属性の一覧が設計と要件で食い違っていること、境目の検査と NFR1.45 の測る範囲が曖昧なこと、traceability.json の漏れで、すべて Minor です。
