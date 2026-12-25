## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/nfr-design/scalability-design.md > SC19 と logical-components.md > LC25、observability-design.md > OD17 の busy の行 | 「受注番号の行が押さえられないときは busy で断る（U4 のまま）」は、今のコードと合いません。受け付けの道に `busy` の扱いはなく、`OrderPlacementController` は押さえの待ちすぎを含むすべての例外を故障（`op=placeOrder kind=fault`、500）にします。機能の設計の受け付けの結果にも busy はありません。一方で NFR11.28 は、混み合ったときを起こして `busy` の行の channel を確かめるとしています。このままでは、作る人が新しい断りの道を足すか、決められずに止まります。 | SC19 と LC25 を今の動き（故障として示し、同じ印で押し直せる）に直し、OD17 から受け付けの `busy` の行を除いて、NFR11.28 の「busy」と「4 つの断り」も合わせてください。busy の道を足すなら、どこで待ちすぎを見分け、どの画面と文と HTTP の状態で返すかを、機能の設計とあわせて決めてください。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/nfr-design/reliability-design.md > RD61 の「受け付けたあとに一覧を読めない、内容を読めない」と performance-design.md > PD36 | 「Playwright の答えの出来事で 303 を見たときに LIST_BROKEN か FIND_BROKEN を入れる」は、順番が保証されません。`fetch` は 303 をすぐにたどります。試験の側の出来事の処理より先に S2 が読まれると、故障が起きず、NFR1.28 と NFR3.27 の試験と測りがときどき失敗します。 | 受け付けを押す前にスイッチを入れる形にしてください。`placeOrder` は一覧の 3 つの問い合わせも `find` も使わない（送り直しの見分けは `findBySubmissionKey`）ので、先に入れても受け付けは壊れません。S2 の答えを受け取ったら戻す点はそのままで足ります。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/nfr-design/reliability-design.md > RD60、RD62 の S7 の画面 | `data-answer-screen` の扱いを S2 についてしか決めていません。S7 の確認の画面の受け付けは画面を入れ替える送り方なので、保存できなかった（500）の画面にこの印がないと「結果が分からない」になります。C3 はひな型の `main` にいつも印があり、C2 は答えのときだけ付けます。 | S7 の確認の画面（断りと保存できなかったを含む）の `main` にいつも `data-answer-screen` を付け、受け付けの答えで入力の画面を返すときにも付けると、RD60 に書いてください。「入力に戻って直す」のフォームは、保存していない確認の窓が開かないように `data-input-pane` の中に置くことも書いてください。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/nfr-design/reliability-design.md > RD60 の S2 を入れ替えて示す道 | 全画面用の動きのファイルは、部品の選び方を開いたときと `pageshow` でしか覚えません。入れ替えて示した S2 では覚えていないため、範囲や絞り込みの入れ替えが失敗しても、選び方が元に戻りません。また、値を除く `history.replaceState` で今の `history.state` を渡すと書いていません。渡さないと「進む」で S2 に戻れません。 | `screenshown` で選び方を覚え直すことと、`replaceState` には今の `history.state` を渡すことを RD60 に書き、画面の試験に「戻る」と「進む」を足してください。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/nfr-design/security-design.md > SD46 の `order` の形 | 「4 桁以上の数字、20 文字まで」は、U5 の読み方（`OrderNumber.parse`。4 から 9 桁で、書き直すと同じになるもの）より広い形です。一覧を読めないときは確かめられないため、受注番号にならない値（10 桁以上や余分な 0）でも「受け付けています」が出ます。 | `order` は U5 の `OrderNumber.parse` と同じ決まりで受け付けると書き、その境目の値を SD46 の試験に足してください。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/nfr-design/reliability-design.md > RD61 の jar の中身の確かめ | 「`bouquet:verify` の中の試験」だけでは、jar ができる前の単体の試験に置かれることがあります。その場合は jar がないか、前の回の古い jar を見ます。 | jar を作ったあとに動く試験（`*IT`、failsafe）に置くと書いてください。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage nfr-design | PASS（gaps 0、orphans 0、findings 0） | 要件の番号と設計の対応に欠けはありません。 |

### Summary

submissionKey を shared に移すこと（部品の境目の決まりに反しません）、channel を受け取る側で固定すること、受け付けの 2 秒の内訳、記録の部品の直接の試験は、今のコードに合っていて実装できます。承認の前に見ていただきたいのは、受け付けに実在しない `busy` の断りを前提にしていることと、受け付け後の S2 を壊す試験の順番が保証されないことです。
