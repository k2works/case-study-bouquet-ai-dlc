## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T01:57:20Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/contract-design/contract-summary.md > CT4 `Quote` と `quoteChanged`、CT2 rules | CT2 は「得意先用の画面は listListedBouquets と getPhoto だけを使う。構成は渡さない」と決めている。一方 CT4 の `Quote.recipe` は materialId と quantity の組で、checkOrder から得意先の画面に渡り、確定時に画面から送り返される。2 つの決まりが食い違う。C3 の「価格か構成が変わっていた」（mockups、AC2.4.4）では「前の値と今の値」を示すが、Id は意味を持たない文字で、得意先の画面は花材の名前を読む受け渡し（listMaterials）も使えない。そのため、構成が変わったときに何がどう変わったかを示せない | 構成の何を得意先に見せるかを決める。構成を見せないなら、Quote から recipe を外し、構成の変化は「構成が変わった」という印と価格の前後だけで返す（画面の文もそれに合わせる）。見せるなら、花材の名前を持つ形に変え、CT2 の rules を直す。どちらの場合も、quoteChanged の before と current の項目を画面の文と対応づけて書く | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/contract-design/contract-summary.md > CT4 `placeOrder` の outcomes と errorKinds | 届け日が範囲の外のとき、checkOrder は invalidInput の outOfRange で返す。placeOrder は deliveryDateOutOfRange（DeliveryRange 付き）と invalidInput の両方で返せる形になっており、どちらが返るか決まっていない。画面（C3 の「届け日を選び直してください」）がどちらも見分けないといけなくなる | placeOrder では届け日の範囲外を deliveryDateOutOfRange だけで返し、invalidInput の outOfRange に届け日を含めないと書く。または、片方に統一する | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/contract-design/contract-summary.md > CT5 `cancelOrder`、`OrderDetail`、`OrderSummary` | S2 は、出荷日の当日か過ぎた受注では取り消すボタンの代わりに「出荷日の前日を過ぎたため、取り消せません」と示す。この判断に必要な項目（取り消せるか）が受け渡しにない。画面が shippingDate と今日から出荷日の前日までという決まりを自分で計算すると、tooLate の決まりと食い違うおそれがある | OrderDetail（または OrderSummary）に、取り消せるかを示す項目（now を受け取って決める）を足す。または、画面が決めてよく、tooLate は念のための答えであると書く | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/contract-design/contract-summary.md > Contracts の表、依存関係との対応の表 | Owner と Consumer の列が、本文と合っていない。(1) CT5 は U3 が countOrdersUsing を、CT7 は U3 が getRemaining と clearMaterial を足すが、Owner の単位に U3 がない。受け渡しごとの試験は答えを返す側の単位が作るため、U3 の分の試験の持ち主が決まらない。(2) CT6 の Consumer に U9 があり、「U5 を通して使う」とあるが、U9 は getDemand を呼ばず、取り消しを除く処理は U1 の getDemand の中にある。(3) U1 の画面（C1 から C4、S2、S3、S4）が CT2、CT4、CT5、CT7、CT8 を使うが、Consumer の列に U1 がない | Owner に U3 を足す。CT6 の Consumer から U9 を外す（U9 は Ordering の中で取り消しを足す側と書く）。U1 が自分で作った受け渡しを使う画面も、Consumer に書くか、書かない理由を 1 行で足す | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/contract-design/contract-summary.md > CT7 `receiveArrival` の conflict、CT1 `Conflict` | receiveArrival の conflict は「在庫と入荷予定の Conflict。違っていた方だけが入る」とあるが、形が書かれていない。CT1 の Conflict は current が 1 つで、2 つの結果をどう持つかが決まっていない。S4 は、在庫と入荷予定のどちらが違ったかで示す内容を変える | 例として stock: optional Conflict と plan: optional Conflict のように、どちらが入るかを項目で示す。両方とも入らない場合は起きないと書く | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/contract-design/contract-summary.md > CT9 `checkSession`、操作の決まり（28 分の知らせ） | 28 分の知らせの窓で「続けて使う」を押すと 30 分に延びるが、延ばす操作が受け渡しにない。「active のとき最後に操作した日時を now に進める」だけが根拠で、画面が checkSession を延長目的で呼んでよいのか、知らせの窓を出す前の確かめと見分けられるのかが分からない | 延長に使う操作を決める。checkSession をそのまま使うなら、「続けて使う」はこれを呼ぶと書き、知らせの窓を出すための確かめは expiresAt を読むだけで足りることも書く | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/contract-design/contract-summary.md > CT7 `clearMaterial`、`getRemaining`（AC1.1.7、FR1.6） | 本数が 0 の入荷予定の行は入力できる（0 以上）。getRemaining では 0 本で消せる側に入るが、clearMaterial と CT3 の rules は「0 本の在庫の記録」しか消すと書いていない。0 本の入荷予定の行が残ると、花材を消したあとに行が残るか、消せないかが決まらない | 花材を消すときは、0 本の入荷予定の行も一緒に消すと書く | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/contract-design/contract-summary.md > Contracts の表（CT3 の Consumer）、依存関係との対応の表（U4 → U3） | 依存関係の表は U4 が CT3 を使うと書くが、CT3 の Consumer は U3 だけである。U4 は登録、直す、消すの操作を呼ばない。「確かめている間に花束が直された場合」は、CT4 の中で見る結果であって CT3 の呼び出しではない。受け渡しごとの試験の範囲が曖昧になる | U4 → U3 の行から CT3 を外し、CT4 の notOrderable と quoteChanged で扱うと書く。または、U4 が CT3 のどの操作を呼ぶかを書き、Consumer に U4 を足す | New |

> R-01 Reviewer note: Quote.materials に花材の名前が入り、CT2 の rules も「構成を受け取るのは CT4 の Quote だけ」に直った。CT4 の rules が quoteChanged の before と current を画面の文（価格と構成の前と今）に対応づけている。

> R-02 Reviewer note: CT4 の rules に「placeOrder では範囲外は deliveryDateOutOfRange だけ。invalidInput の outOfRange は checkOrder だけ」と書かれた。

> R-03 Reviewer note: OrderDetail に cancellation（possible、tooLate、alreadyCancelled）が入り、「画面は日付から計算しない」と CT5 の rules に書かれた。

> R-04 Reviewer note: CT5 と CT7 の Owner に U3 が入った。CT6 の Consumer は U6 だけになり、U9 は CT6 を呼ばないと書かれた。U1 が自分で作った受け渡しを使うことも本文に書かれた。

> R-05 Reviewer note: receiveArrival の conflict が stock と plan の optional な Conflict になり、少なくとも 1 つが入ると書かれた。

> R-06 Reviewer note: 2 分前の知らせは expiresAt だけを見て出し、「続けて使う」は checkSession を呼ぶと書かれた。

> R-07 Reviewer note: clearMaterial と CT3 の rules が、0 本の在庫の記録と 0 本の入荷予定の行をどちらも消すと書いた。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（指定なし） | - | 検証用のツールの指定がないため、実行していない |

### Summary

前回の 7 件はすべて解消しており、修正で新しくできた食い違いは Minor 1 件（U4 と CT3 の対応）だけです。重大な指摘はなく、READY と判断します。
