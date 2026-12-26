## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/functional-design/functional-spec.md > 第 3 節 計算の例 の 3 行目（最大 4、最小 −6） | 例は「上端 5、下端 −10、間隔 5」ですが、第 3 節の決まりで計算すると合いません。0 を含めた範囲は −6〜4 です。間隔 2 なら下端 −6、上端 4 で 5 区間になり、「5 区間以下に分けられる最小の間隔」を満たします（間隔 1 は 10 区間で超えます）。つまり決まりどおりの答えは上端 4、下端 −6、間隔 2 です。例のとおりに実装すると決まりのテストが落ち、決まりのとおりに実装すると例のテストが落ちます。ほかの 4 行（35/0 は 40/0/10、40/−6 は 40/−10/10、すべて 0 は 5/0/5、すべてマイナスは 0/−30/10）は決まりと合っています。 | 3 行目を決まりに合わせて「上端 4、下端 −6、間隔 2」に直します。5 / −10 / 5 を意図していたのなら、決まりの文（最小の間隔、5 区間以下）のほうを直します。どちらにするかを書き、例の行をそのままテストの入力にできる状態にします。 | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/functional-design/functional-spec.md > 第 3 節 縦の幅 / 第 6 節 | 棒の上に数値を書くので、最大値がちょうど上端になる場合（例：最大 40、上端 40）や、最小値が下端になる場合（例：最小 −26 でなく −30 の目盛りまで伸びる場合の数値）に、数値が枠の外に出ます。上下の余白の決まりがありません。また、0 の棒は高さ 0 で見えず、数値「0」の置き場所（0 の線の上か下か）も決まっていません。 | 描く範囲の上下に数値の高さ分の余白を取ることと、高さ 0 の棒の数値の位置を 1 行ずつ決めます。 | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/functional-design/functional-spec.md > BR39.5 / 第 6 節、frontend-components.md > ChartSummary | 代わりの文章の細部が決まっていません。(1) 不足する日が複数あるとき、全部を並べるのか先頭だけか。(2) 不足の「数量」は、`balance` の絶対値（例：6）か「−6」か。U6 の `shortage` は BR39.1 で使わないと決めているので、絶対値は `balance` から出すことになります。(3) 14 日すべて 0 や、最大がマイナスのときの「最も多い日」の言い方。文章の組み立ては実装で迷う点です。 | 文章の型を、通常、不足が複数、すべて 0、最大がマイナスの 4 通りで 1 つずつ例示します。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/functional-design/frontend-components.md > 見た目の決まり（棒の色、枠） / functional-spec.md > 第 6 節 | (1) 赤は「design-system-mapping.md の赤」としか書いていません。同ファイルの `bad`（`#9b1c1c`、白との比 8.15）と名前で指すほうが迷いません。(2) 画面の幅が足りないとき枠の中で横スクロールすると書いていますが、一方でグラフを「キーボードの順番に入らない」としています。スクロールできる領域がキーボードで動かせないと、キーボードだけで使う人は隠れた日を読めません。(3) 画像の説明は「`aria-label`（または `title` と説明）」と 2 通りあり、どちらかが決まっていません。 | (1) `bad` と `green` の名前で書く。(2) 1280 px 以上では横スクロールが出ない最小幅を決める。スクロールを残すなら、その枠だけキーボードで動かせるようにし、第 6 節と矛盾しない書き方にする。(3) `role="img"` と `aria-label` に 1 つに決める。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/functional-design/functional-spec.md > 第 7 節、traceability.json > coverage | AC4.8.1（表と同じ値）をどう確かめるかが、機能の仕様には書かれていません（質問の確認文にだけ「テストで確かめる」とあります）。表のマイナス記号（U6 の表が U+2212「−」か、ハイフン「-」か）と SVG の数値の書き方がそろわないと、見た目は同じでも文字列の比較が合いません。 | 第 7 節に、AC4.8.1 を 14 日分の `balance` の表示文字列と SVG の数値文字列の一致で確かめることと、マイナス記号を表と同じ文字にすることを 1 行足します。 | Resolved (reviewer) |

> R-01 Reviewer note: 第 3 節の決まりが「上端と下端を間隔の倍数にそろえたとき 5 区間以下になる最小の値」になり、例 3 行目は 4 / −6 / 2 になりました。5 行すべてを決まりどおりに計算し直し、一致を確かめました（下の表）。

> R-02 Reviewer note: 余白（数値の高さ 1 つ分を上端の上と下端の下に取る）と、高さ 0 の棒の数値「0」は 0 の線の上、が第 3 節にあります。

> R-03 Reviewer note: BR39.5 に、絶対値の「6 本不足」、最大 3 日まで、「ほか N 日」、ない日の文、最大がマイナスやすべて 0 でも最大の日を言う、が書かれています。同点は日付の早い日（第 6 節）。

> R-04 Reviewer note: `bad`（#9b1c1c）、横スクロール枠の `tabindex="0"` と名前、`role="img"` の `aria-label` に一本化（`title` は使わない）が、spec と frontend-components.md の両方で一致しています。

> R-05 Reviewer note: 第 7 節に AC4.8.1 の確かめ方（表の 14 個と SVG の 14 個の文字の一致）と、マイナス記号を U+2212 にそろえることが書かれています。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 計算の例の手計算（条件は、ceil(最大 / 間隔) − floor(最小 / 間隔) が 5 以下になる最小の 1・2・5 × 10 の冪） | 5 行すべて一致 | 1 行目 最大 35、最小 0。間隔 5 は 7 区間で超え、間隔 10 は 4 区間なので、上端 40、下端 0、間隔 10。2 行目 最大 40、最小 −6。間隔 5 は 10 区間で超え、間隔 10 は 4 と 1 で 5 区間なので、40 / −10 / 10。3 行目 最大 4、最小 −6。間隔 1 は 10 区間で超え、間隔 2 は 2 と 3 で 5 区間なので、4 / −6 / 2。4 行目 すべて 0 は個別の決まりで 5 / 0 / 5。5 行目 範囲は 0 を含めて最大 0、最小 −26。間隔 5 は 6 区間で超え、間隔 10 は 3 区間なので、0 / −30 / 10。 |
| 受入条件の対応（US4.8、traceability.json） | AC4.8.1、AC4.8.2 とも spec 第 7 節に対応あり | 抜けなし。 |
| 新しい要求の有無 | なし | ライブラリ、表、外部連携は足していません。 |

### Summary

前回の 5 件はすべて直っています。計算の例 5 行は、決まりの文言どおりに計算して一致しました。新しい食い違いも、実装時に迷う点も見つかりませんでした。
