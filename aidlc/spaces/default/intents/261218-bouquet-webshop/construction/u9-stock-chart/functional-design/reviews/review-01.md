## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/functional-design/functional-spec.md > 第 3 節 計算の例 の 3 行目（最大 4、最小 −6） | 例は「上端 5、下端 −10、間隔 5」ですが、第 3 節の決まりで計算すると合いません。0 を含めた範囲は −6〜4 です。間隔 2 なら下端 −6、上端 4 で 5 区間になり、「5 区間以下に分けられる最小の間隔」を満たします（間隔 1 は 10 区間で超えます）。つまり決まりどおりの答えは上端 4、下端 −6、間隔 2 です。例のとおりに実装すると決まりのテストが落ち、決まりのとおりに実装すると例のテストが落ちます。ほかの 4 行（35/0 は 40/0/10、40/−6 は 40/−10/10、すべて 0 は 5/0/5、すべてマイナスは 0/−30/10）は決まりと合っています。 | 3 行目を決まりに合わせて「上端 4、下端 −6、間隔 2」に直します。5 / −10 / 5 を意図していたのなら、決まりの文（最小の間隔、5 区間以下）のほうを直します。どちらにするかを書き、例の行をそのままテストの入力にできる状態にします。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/functional-design/functional-spec.md > 第 3 節 縦の幅 / 第 6 節 | 棒の上に数値を書くので、最大値がちょうど上端になる場合（例：最大 40、上端 40）や、最小値が下端になる場合（例：最小 −26 でなく −30 の目盛りまで伸びる場合の数値）に、数値が枠の外に出ます。上下の余白の決まりがありません。また、0 の棒は高さ 0 で見えず、数値「0」の置き場所（0 の線の上か下か）も決まっていません。 | 描く範囲の上下に数値の高さ分の余白を取ることと、高さ 0 の棒の数値の位置を 1 行ずつ決めます。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/functional-design/functional-spec.md > BR39.5 / 第 6 節、frontend-components.md > ChartSummary | 代わりの文章の細部が決まっていません。(1) 不足する日が複数あるとき、全部を並べるのか先頭だけか。(2) 不足の「数量」は、`balance` の絶対値（例：6）か「−6」か。U6 の `shortage` は BR39.1 で使わないと決めているので、絶対値は `balance` から出すことになります。(3) 14 日すべて 0 や、最大がマイナスのときの「最も多い日」の言い方。文章の組み立ては実装で迷う点です。 | 文章の型を、通常、不足が複数、すべて 0、最大がマイナスの 4 通りで 1 つずつ例示します。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/functional-design/frontend-components.md > 見た目の決まり（棒の色、枠） / functional-spec.md > 第 6 節 | (1) 赤は「design-system-mapping.md の赤」としか書いていません。同ファイルの `bad`（`#9b1c1c`、白との比 8.15）と名前で指すほうが迷いません。(2) 画面の幅が足りないとき枠の中で横スクロールすると書いていますが、一方でグラフを「キーボードの順番に入らない」としています。スクロールできる領域がキーボードで動かせないと、キーボードだけで使う人は隠れた日を読めません。(3) 画像の説明は「`aria-label`（または `title` と説明）」と 2 通りあり、どちらかが決まっていません。 | (1) `bad` と `green` の名前で書く。(2) 1280 px 以上では横スクロールが出ない最小幅を決める。スクロールを残すなら、その枠だけキーボードで動かせるようにし、第 6 節と矛盾しない書き方にする。(3) `role="img"` と `aria-label` に 1 つに決める。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/functional-design/functional-spec.md > 第 7 節、traceability.json > coverage | AC4.8.1（表と同じ値）をどう確かめるかが、機能の仕様には書かれていません（質問の確認文にだけ「テストで確かめる」とあります）。表のマイナス記号（U6 の表が U+2212「−」か、ハイフン「-」か）と SVG の数値の書き方がそろわないと、見た目は同じでも文字列の比較が合いません。 | 第 7 節に、AC4.8.1 を 14 日分の `balance` の表示文字列と SVG の数値文字列の一致で確かめることと、マイナス記号を表と同じ文字にすることを 1 行足します。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 計算の例の手計算（第 3 節の決まりに当てはめ） | 5 行中 4 行が一致、1 行（最大 4、最小 −6）が不一致 | 上の Major の根拠です。 |
| 受入条件の対応（stories.md US4.8、traceability.json） | AC4.8.1、AC4.8.2 ともに functional-spec.md に対応あり | 抜けはありません。FR9.1（グラフ）、FR9.6（文章と色）も、数値の記号と位置で満たしています。 |
| U6 の結果の形（ProjectionView、ProjectionPage） | `days` は 14 日分で `balance` と `date` を持ち、`view` は単品なしのとき null、`state` は NORMAL、NOT_COUNTED、NO_ITEMS | U9 が `balance` と日付だけを読む設計（BR39.1）と、BR39.2 の出さない条件は U6 の実際の形と食い違いません。計算し直さないので C7 とも一致します。 |
| 新しい要求の有無（ライブラリ、表、外部連携） | なし | SVG をサーバーが書き出し、ライブラリ、表、V8 を足しません（Q1 A、BR39.7）。 |

### Summary

受入条件、U6 との値の一致、色だけに頼らない表現、新しいライブラリや表を要求しない点は問題ありません。ただし、縦の幅の計算の例の 3 行目が、同じ節の決まりと合っておらず、そのまま実装するとテストの根拠が 2 つに割れます。これを直してから進めてください。残りは余白、代わりの文章の型、スクロール枠のキーボード操作などの細部で、実装前に決めておくと迷いません。
