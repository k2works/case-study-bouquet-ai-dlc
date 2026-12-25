## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u4-web-order/functional-design/functional-spec.md > W30 内容を確かめ、戻って直す | 「入力に戻って直す」（と「届け日を選び直す」）を、今の C3 の送り方の上にどう足すかが決まっていません。今の C3 のフォームは `data-replaces-screen` で、app.js がボタンの送信を横取りして画面を入れ替えます。このまま 2 つめのボタンを足すと、次の 3 つが起きます。`data-sending` がなければボタンの文が「undefined」になる。戻る操作の故障や応答なしで「もう一度「この内容で注文する」を押してください」が出る。押したボタンしか押せなくならないので、BR25.2 の「両方とも押せなくする」を満たさない。戻る操作が失敗したときの動きは、W30 にも決まりにもありません | 戻る操作と届け日の選び直しが、ふつうの画面の送り替え（スクリプトで横取りしない）か、画面の入れ替えかを決めてください。故障と応答なしのときの表示と、送っている間に 2 つのボタンを押せなくする方法を W30 と BR25 に書いてください | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u4-web-order/functional-design/rules.md > BR28.1 | 「受け取る側が Ordering の決まりを欄の属性として書き出し、画面の側に数字や形を書かない」としていますが、StorefrontUI が Ordering から決まり（上限、電話番号とメールアドレスの形、必須の欄）を受け取る操作や型が、設計にも CT4 にもありません（CT4 にあるのは `limits` の表だけです）。属性で何を渡すか（正規表現か、値の名前か）も決まっていません。一方で、画面の側には BR23.1 から BR23.5 と同じ確かめ（見た目の 1 文字の数え方、@ の前後、制御の文字）を書く必要があります。画面と受け取る側が同じであることを確かめる方法もありません | Ordering が決まりを渡す形（操作か定数と、その項目）を決めて CT4 に足してください。画面の動きのファイルが持ってよい確かめの手順と、属性で受け取る値を分けて書いてください。同じ入力の例の表を、受け取る側と画面の両方の試験で使うと決めてください | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u4-web-order/functional-design/functional-spec.md > State Machines 注文の画面の状態 | 図では `deliveryDateOutOfRange` で Sending から Entering（C2）に直接移ります。W31 の表、BR24.5、mockups では、C3 に「届け日を選び直してください」を示し、ボタンを押してから C2 を開きます。この文書は状態の移り変わりの正本なので、食い違いが残ると実装が分かれます | C3 にとどまる状態（または Confirming への道）を通ってから Entering に移る図に直してください | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u4-web-order/functional-design/rules.md > BR23.1、BR23.2、BR23.4 の violation | 長すぎる、形が違う、使えない文字の文が、届け先と注文者で同じです（「お名前は 50 文字までです」、電話番号の同じ文）。両方を誤ると、画面の先頭の一覧に同じ項目が 2 つ並び、どちらの欄か分かりません。今の必須の文は「届け先の」「ご注文者の」で分けています。「（欄の名前）に使えない文字が入っています」の欄の名前も決まっていません | 欄ごとの文を表にして、届け先と注文者を分けてください。mockups の C2 の文を変えるなら、合わせて直してください | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u4-web-order/functional-design/rules.md > BR23.3、BR23.4 | 「空白」と「制御の文字」の範囲が定まっていないので、試験の期待値が決まりません。Java の `strip` や `s` と、JavaScript の `trim` や `s` では、NBSP、U+FEFF、全角の空白、U+2028 などの扱いが違います。電話番号はハイフンの数に、見た目の 1 文字は結合する記号の数に上限がないので、長い値がそのまま保存され、S2 に示されます | 前後から除く文字、空白とみなす文字、制御の文字（Unicode の分類）を書いてください。電話番号全体の長さの上限を置くかどうかも決めてください | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u4-web-order/functional-design/rules.md > BR24.6 | 確定のときに、ほかの欄の誤りと、届け日の範囲の外が重なると、`invalidInput` だけが返り、届け日の誤りは含まれません。C2 では届け日が選ばれていない状態になりますが、理由が示されるかが決まっていません | この場合に届け日の欄へ「届け日を選び直してください」を示すかどうかを書いてください | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage functional-design` | pass、指摘 0 件 | 対応表の対象は解決します |
| U1 と U3 の機能の設計の traceability.json の AC2.x（受け渡し先の確かめ） | U1 が U4 に渡した AC2.1.2、AC2.2.4、AC2.2.5、AC2.2.7、AC2.3.2、AC2.3.3、AC2.4.4、AC2.4.5、AC2.4.6 は、U4 の表にすべてあります。AC2.1.1 は U3 が OK（BR19.6、BR20.7）です | U1 と U3 に渡した扱いは妥当です |
| 今のコード `Ordering.placeOrder` と U3 の RD23 の照らし合わせ | 受注番号の行、送り直し、入力、届け日、花束の行、構成の花材の行の順です | BR24.2 の記述はコードと合っています |
| 今の `DatabaseSchema` の orders の列 | 文字の列は長さの上限がない VARCHAR です | U4 の文字数の決まりで、保存に失敗することはありません |

### Summary

要件、ストーリー、CT4 の足した 8 行、押さえる順番は、互いと今のコードに合っていて、大きな矛盾はありません。実装の前に決めてほしいのは、C3 の戻る操作を今の画面の動きの上にどう足すかと、画面での確かめに使う決まりを Ordering からどう渡すかの 2 点です。
