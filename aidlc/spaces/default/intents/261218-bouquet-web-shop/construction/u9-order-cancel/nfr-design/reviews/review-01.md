## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u9-order-cancel/nfr-design/reliability-design.md > RD66、RD67（performance-design.md > PD37、security-design.md > SD50） | 知らせ以外の結果で、操作の場所を移す仕組みがありません。今の `app.js` は、開いたときに `[data-focus-on-load]` だけに操作の場所を移します。`orders.html` の「この受注は見つかりません」と「内容を読み込めませんでした」の要素、一覧を読めない文には、この印がありません。設計が印を付けるのは、知らせと、確かめの POST の tooLate と alreadyCancelled の内容の文だけで、RD66 は U5 の誤りの文には付けないとしています。そのため次の 3 つが満たせません。(1) 確かめの POST の notFound（BR45.4、NFR1.30）。(2) 確かめの POST の一覧や内容の故障（BR45.4、NFR1.32）。(3)「はい、取り消す」の notFound（NFR1.31）。(3) は、SD50 が `cancel` を付けずに 303 で移すので、移った先の GET は一覧から開いた S2 と区別できません | 結果ごとに、どの要素に `data-focus-on-load` を付けるかと、それをどう決めるかを表にします。確かめの POST の答えは、POST の受け取りがひな型に値を渡せば足ります。「はい、取り消す」の notFound は、移った先で区別できる値（たとえば `cancel=notFound` を足し、SD51 と `data-drop-address-values` に含める）か、BR45.5 の置き換え（移らずに 404 で示す）を決めます。ふつうに S2 を開いたときは、印を付けないことも書きます | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u9-order-cancel/nfr-design/reliability-design.md > RD68、RD70（performance-design.md > PD41 の NFR1.33） | 「戻る」を使う試験の手順が、今の作りではそのまま動かないおそれがあります（ブラウザーでは確かめていません）。取り消しの 2 つの POST はふつうの全画面の移動（Q1）で、答えはすべて `Cache-Control: no-store`（`EntryFilter`）です。RD70 の 3 番目の「戻るで確かめの POST の答えに戻り、はい、取り消すを押す」は、Chrome では POST の結果のページに戻ると再送信の確認（ERR_CACHE_MISS）になり、窓が出ないことがあります。RD68 と PD41 の「S2 で取り消し、戻るで確認の画面に戻って押し直す」は、確認の画面が U8 の `app.js` のメモリー上の値（`previousScreen`）にしかありません。同じタブで全画面の移動をすると、この値は失われ、確認の画面には戻れません。NFR3.30、NFR3.32、NFR1.33 の確かめを、作る人が考え直すことになります | 実際にできる手順に直します。たとえば、S7 の場面は、取り消しを別のタブ（別のスタッフ）で行い、元のタブで「戻る」を押します。窓の場面は、同じ受注の窓を 2 つのタブで開き、片方で取り消してから、もう片方で押します。同じタブの「戻る」で窓や確認の画面に戻れる前提を残すなら、Chrome で確かめる手順を計画の初めに置き、戻れないときの扱いを決めます。BR45.6 と functional-spec の前提と違う場合は、その違いも書きます | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u9-order-cancel/nfr-design/reliability-design.md > RD66 と nfr-design-questions.md > Q6 | 業務の決まり（rules.md の BR45.5）は、取り消しの知らせを「電話の知らせがあれば、その下」に置き、除く値を `data-drop-address-values="cancel"` とします。設計は、両方の値があるときは取り消しの知らせだけを示し、`cancel phoneOrder differs` を除きます。どちらに従うかが分かりません。また、`cancel` が形に合わないか、状態が合わないときに、電話の知らせを示すのかも決まっていません | 設計が BR45.5 を変える点として名前を挙げ、rules.md を直すか手順を決めます。「取り消しの知らせを実際に示すときだけ、電話の知らせを出さない」のように、条件を 1 つに書きます | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u9-order-cancel/nfr-design/security-design.md > SD53 | `callMethodWhere` は呼び出しだけを見ます。StorefrontUI が `ordering::cancelOrder` のようなメソッド参照で呼ぶと、決まりを通ります。違反の部品は直接の呼び出し 1 つだけなので、この抜けは分かりません | 決まりを、呼び出しとメソッド参照の両方を見る条件（たとえば対象へのアクセス全体を見る `accessTargetWhere`）にし、違反の部品にメソッド参照の例も足すか、この範囲は見ないと書きます | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability（nfr-design） | PASS（findings_count 0） | NFR の対応表に抜けと余りはありません。上の指摘は、対応先の中身についてのものです |

### Summary

取り消しの中心の作り（1 つのひとまとまり、条件付きの更新、0 件のときの状態の読み直し、日付を値で渡すこと、壊す切り替え、記録の行、`LOCK_TIMEOUT` 3 秒、CT5 の直しの置き場所）は、今のコードと合っていて、作れます。直しておきたいのは、知らせ以外の結果で操作の場所が移らないことと、「戻る」を使う試験の手順の 2 点です。同時の取り消しで H2 が 2 回目を 0 件にする前提は確かめていませんが、RD70 の試験と、通らないときに設計に戻る手順があります。
