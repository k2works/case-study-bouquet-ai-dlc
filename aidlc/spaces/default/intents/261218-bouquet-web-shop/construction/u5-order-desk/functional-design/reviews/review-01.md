## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/functional-design/functional-spec.md > 後のステージに引き継ぐこと（U6 の `data-replaces-part` をそのまま使う）、W35、W36 | U6 の仕組みは、そのままでは S2 に使えません。`app.js` は、選ぶ部品を入れ替えの外に置き、答えに合わせて直すのも、失敗したときに戻すのもラジオボタンとチェックボックスだけです（`choiceControls`、`followChoices`、`restoreChoices`）。S2 は届け日と出荷日が選択欄です。このままだと、(1) 範囲を切り替えても選択欄の日の並びが前の範囲のまま残り、「すべて」にも戻りません（BR29.4、BR30.1 に反します）。(2)「絞り込みを解く」でも選択欄が戻りません。(3) 入れ替えに失敗すると、前の一覧と選択欄の値が食い違います。また、何を入れ替えの中に置くか（内容の場所を含めるか）と、「次の 50 件」を押してリンクが消えたときの操作の場所も決まっていません | 入れ替える部分と外に残す部分を決めて書きます。内容の場所は入れ替えの中に置きます。選択欄の並びと値を答えに合わせて直し、失敗したら戻すことを決めます（`app.js` を選択欄にも広げるか、選択欄を入れ替えの中に置いて操作の場所を戻すか）。ページを移ったあとの操作の場所も決め、U6 の S3 の動きが変わらないことを確かめる対象に入れます | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/functional-design/entities.md > OrderQuery の page、OrderPage の page（CT5 の `listOrders`） | CT5 は「page を省くと全件を返す」と決めています。一方、W34 は「アドレスに値がなければ 1 ページ目」です。StaffUI が、アドレスに `page` がないときも 1 を必ず渡すことが、どこにも書いてありません。そのまま作ると、最初に開いた画面が全件になります。CT5 に足した行は「ok の page は、page を受け取ったときだけ返す」ですが、entities.md は `page` を必須にしています。読めない文字を 1 に直すのが StaffUI か Ordering かも決まっていません（input の型は整数です） | StaffUI は画面では必ず `page` を渡す（省略と読めない値は 1 にする）と書きます。`page` を省いた呼び出しは全件を返すままにするかを書き、OrderPage の `page` の必須・任意を CT5 の行とそろえます。「51 件以上でアドレスに page なし」の試験を例に足します | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/functional-design/rules.md > BR29.5、BR30.1（知らせる文） | BR30.1 と W35 は件数の文を読み上げ、W36 は件の範囲（「51 から 100 件 / 全 230 件」）を読み上げます。どの場所が `role="status"` かが決まりません。0 件のときに何を読み上げるかもありません（W35 の表は「—」で、今の画面は 0 件で件数の文を消します）。0 件のときも範囲の切り替えと選択欄を出すかが、W34 の手順 4 と 5 からは読み取れません | 知らせの場所を 1 つに決め、絞り込み、ページの移動、0 件のそれぞれで入る文を書きます。受注が 0 件でも、範囲の切り替えと選択欄は示すと書きます | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/functional-design/rules.md > BR29.3、BR29.4 | 「範囲の外の日」を届け日で判定するとき、届け日そのものか、前日の出荷日かが書いてありません。たとえば今日以降で届け日が今日の場合、出荷日は昨日なので扱いが分かれます。CT5 に足した行は「範囲に入らない日」が届け日だけの話にも読めます。また、受注がなくなった選択日を並びに入れるのは StaffUI か Ordering かが決まっていません | 「出荷日（届け日の前日）が範囲に入るかで判定する」と書き、届け日が今日の例を足します。CT5 の行は出荷日にも当てはまる形にします。選んだ日を並びに足す部品を決めます | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/functional-design/rules.md > BR31.4、BR32.1 | 一覧を読めないとき、内容を読めないとき、受注が見つからないときの HTTP の状態が決まっていません。今の試験は一覧の故障で 500 を確かめていて、書き直しの対象です。一覧を読めないときに内容も読むかも書いてありません | 3 つの場合の状態の番号と、一覧の故障のときは内容の場所をどうするかを書きます | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage functional-design` | PASS（findings_count 0） | US3.1 から US3.3 の受入条件は、すべて決まりか U1 に対応しています |

### Summary

データと決まりは、U1 の今のコードと CT5 に沿っていて、届け日を出荷日に読み替えること（Q3）と件数の文の形に、上流との食い違いはありません。作る前に決めてほしいのは、一覧の部分の入れ替えを U6 の仕組みのままでは使えない点と、`page` を省いたときに全件が返る CT5 の決まりの扱いの 2 つです。
