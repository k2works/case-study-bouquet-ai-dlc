## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23T02:10:00Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-design/reliability-design.md > 書く操作 > NFR7.8 | 送信ごとの印を「使われた記録として 1 日残し、2 回目は 1 回目と同じ結果を示す」としているが、どこに保存するかが決まっていない。performance-design、scalability-design、NFR14.6 は「表は足さない」と言い、索引だけを足すとしている。印も結果も保存する場所がなければ実装できない。同時に届いた 2 つの同じ印を、どちらか 1 つだけ通す仕組み（一意の制約など）もない。U5 の K8 には Order.submissionKey という保存先があるが、U3 にはそれに当たるものがない。また、印の記録を NFR7.6 の 1 つの取引に入れるかも書かれていない。入れなければ、書き込みが成功して印の記録だけ失敗する、またはその逆が起きうる。 | 印の保存先を決める。選択肢は、印の表を足す（NFR14.6 と「表は足さない」の方針を直し、戻せることも書く）、増減の記録に印の列と一意の索引を足す、のどれか。決めた上で、(1) 同時の 2 回目をその一意の制約で防ぐこと、(2) 印の記録を廃棄・修正・使い始めの書き込みと同じ取引に入れること、(3) 1 日たった印を消す方法、(4) 2 回目に返す「同じ結果」の中身を書く。印は、担当者に結びつけるかどうかも書く。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-design/performance-design.md > NFR1.11 今日の作業 / aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-design/reliability-design.md > 今日の作業 > NFR8.5 | 「間に合わない不足」と「間に合う不足」の 2 種類が、1 回の計算を分け合う設計になっている。K10 の約束は、1 つの load が失敗しても、ほかの種類は出すことである。計算が 1.5 秒の打ち切りを超えるか失敗すると、2 種類とも落ちる。種類を分けて隔離するという NFR8.5 と NFR2.9 の主張が、この 2 種類では成り立たない。さらに、(a) 1 回の計算を 2 つの load がどう共有するか（先に動いた方が持つ結果を待つのか）、(b) 1.5 秒で打ち切った後も裏で動き続ける問い合わせを止めるのか、(c) 並べて読むときの接続の数と、ほかの画面（得意先 50 人の注文）との取り合い、のどれも決まっていない。S2 は全体の目標が 2 秒で、打ち切りが 1.5 秒のため、表示に使える余裕は 0.5 秒しかない。 | 2 種類が計算を共有することを設計に明記し、「共有する計算が失敗または超過したら、2 種類とも『読み込めませんでした』にする。ほかの種類（期限など）は出す」と書く。または、共有をやめ、種類ごとに独立させる。そのうえで、共有の方法（1 回だけ動かして結果を渡す）、打ち切り時の問い合わせの取り消し、並べて読むための接続数の上限と全体の接続の枠を書く。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-design/traceability.json | 追跡の表が、U3 の要件 29 件と合っていない。U3 の NFR の要件定義は 29 件（性能 6、信頼性 8、規模 3、安全 6、見守り 6）ある。表の upstream_ids は 25 件で、そのうち NFR1.1 と NFR1.9 は U1 の番号である。そのため、U3 の分は 23 件しか入っておらず、NFR10.10、NFR10.11、NFR11.6、NFR11.7、NFR12.4、NFR15.4 の 6 件が落ちている。この 6 件は observability-design.md で設計されているのに、この文書がどの表からも参照されていない。NFR13.5 は reliability-design に対応づけられているが、その文書にテストの先行や 80% 以上、計算部分 95% 以上に当たる設計がない。NFR8.5 が NFR1.11 の次に並び、NFR14.6 が信頼性の行にあるなど、対応先の文が要件と合っていない行もある。 | 要件 29 件すべてを upstream_ids と coverage に入れ、見守りの 6 件は observability-design に対応づける。U1 の NFR1.1 と NFR1.9 は、U3 の分とは別に「U1 から引き継ぐ」と区別する。NFR13.5 は、テストの進め方と範囲（80%、計算部分 95%、`./gradlew verify`）の設計を、どこかの設計に書くか、設計の対象外であることを理由つきで示す。対応先の文を、要件ごとに合った設計の場所に直す。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-design/performance-design.md > NFR1.10、索引 | 「入荷分、使用予定、入荷予定を期間の分だけ読む」とあるが、入荷分は期間より前に入荷した残りのあるものも必要で、期間では絞れない（K5 の getForecast は期間の前の入荷分も計算に使う）。入荷分の索引 `(item_code, arrival_date)` は、残りのあるものだけを読む形になっていない。S3-2 の「期限が来た入荷分」「期限切れの本数」を絞る索引（期限の日付）も挙がっていない。 | 入荷分は「残りが 1 以上のものを単品ごとにまとめて読む」と直す。残りが 1 以上の部分索引と期限の日付の索引が要るかを、NFR2.8 の実行計画のテストの対象に加える。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-design/security-design.md > NFR3.15 | 設計に書かれているのは、残りより多い廃棄を書くときに読み直して断ることだけである。要件の NFR3.15 にある「0 本の廃棄」「本数が変わらない修正」「傷みで増やす修正」を、入口でどう断るかの設計がない。表の制約は残りが 0 以上であることしか守らない。 | これら 3 つの断り方を、入口の確かめ（NFR3.14）の一覧に足し、断る理由の名前（invalid-input）を書く。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-design/reliability-design.md > NFR7.6 | 取引に「操作の記録」まで入れると書いているが、要件は入荷分の書き換えと増減の記録だけである。操作の記録の書き込みが失敗したとき、廃棄そのものを取り消すのかが書かれていない。K1 の runInOneTransaction との関係も触れていない。 | 操作の記録を同じ取引に入れる（失敗したら全部取り消す）と明記し、K1 の runInOneTransaction に加わる形で行うことを書く。要件側の表現とそろえる。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-design/scalability-design.md > NFR2.9 | 「全体の時間は、いちばん遅い 1 つの種類で決まる」とあるが、並べる数の上限は 4（performance-design）である。U4、U5、U7 が種類を足して 5 つ以上になると、一部の種類は待つので、この文は成り立たない。 | 「種類が 4 つまでは」と条件をつけるか、5 つ以上になったときの上限の見直しを U4、U5、U7 の設計の宿題として書く。 | New |

> R-01 Reviewer note: reliability-design NFR7.8 と performance-design の索引に、stock_change の submission_key 列、空でないものだけの一意索引、同じ取引内の書き込み、重なった 2 回目の取り消しと 1 回目の内容の表示が書かれた。NFR14.6 の番号 3 の変更とも整合する。

> R-02 Reviewer note: performance-design NFR1.11 と reliability-design NFR8.5 で、2 種類が各自で計算し、文の時間切れ 1.5 秒で打ち切られ、並べる数の上限が 4 と書かれた。失敗は種類ごとに分離される。

> R-03 Reviewer note: traceability.json の upstream_ids は 31 件で、coverage も 31 件ある。NFR1.1 と NFR1.9 は「U1 で満たす」「U2 で満たす」と区別されている。

> R-04 Reviewer note: 入荷分の読み方（残りが 1 以上、期間前も含む）と、`(item_code, arrival_date)` と `(expiry_date) WHERE remaining_quantity > 0` の索引が書かれた。

> R-05 Reviewer note: security-design NFR3.15 に、0 本の廃棄、本数が変わらない修正、傷みで増やす修正の 3 つの断りが書かれた。

> R-06 Reviewer note: reliability-design NFR7.6 で、操作の記録を K1 の同じ取引に入れ、書き込みが失敗したら全部を取り消すことが書かれた。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability.json の件数確認（目視） | upstream_ids 31 件、coverage 31 件、すべて OK | 取りこぼしなし |

### Summary

前回の 6 件はすべて直っており、Critical と Major は残っていない。新しい指摘は、並べる数の上限と全体時間の説明の食い違いという Minor 1 件だけで、実装を妨げない。
