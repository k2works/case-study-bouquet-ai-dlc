## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-18
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/units-generation/unit-of-work.md > U2「境目」と U1「最初から守ること」、unit-of-work-dependency.md > 依存の理由 U3〜U5、unit-of-work-story-map.md > US5.2 | 許可の持ち主が U1 と U2 で二重になっています。U1 は「業務の部品の入口で操作者と役割を確かめ、表にない操作は断る」を作ります（ADR-006 のとおり）。一方 U2 は「役割ごとの許可の仕組みと表」を作り、「1 か所に作る」とされています。ADR-006 は、許可の判断を各部品の入口に置き、「Accounts がすべての操作の許可表を持つ」案を退けています。U2 の「仕組み」が集中した表を指すなら ADR と食い違います。入口ごとの判断を指すなら U1 がすでに作るので、U3、U4、U5 が U2 に依存する理由（「許可の仕組みを使う」）が弱くなります。 | 許可の分担を 1 つに決めて書き直してください。案：U1 が各入口の確認と断りの型を作る。U2 は Accounts 側（操作者の確認、役割の保持、メニューの出し分け、S-13）だけを作る。AC5.2.3 の表の行は、各機能のユニットが足す。その上で、U3〜U5 の U2 への依存を、本当に U2 の成果物を使うものだけに直してください。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/units-generation/unit-of-work.md > U1、U3、U4 の「受け持つもの」と unit-of-work-dependency.md > ユニットどうしの受け渡し | どのユニットの受け持ちにも書かれていない責務があります。(1) Catalog の「使える最後の日」と「発注した場合の入荷日」の計算（ADR-005）です。受け渡しの表では U1 が作るとされていますが、U1 の受け持ちに書かれていません。U4（最短の届け日）、U5（S-06 の表示と入力の検査）、U6（S-07 の発注の判断）が使います。(2) 注文したときの花束の名前・価格・構成と、注文した人の氏名・電話番号を受注に写すこと（ADR-003）です。U1 にも U4 にもありません。U3 の AC1.4.2、AC1.4.5 と U4 の AC3.2.1 は、この写しがあることが前提です。U3 は U4 に依存せず、U1 は写しを作ると書いていないので、U3 がテストの前提を持てません。 | U1 の受け持ちに、日数の計算 2 つと、受注への写し（最小限の形）を明記してください。または、U3 と U4 のどちらが作るかを決め、依存の線も合わせてください。受け渡しの表の「U1」と受け持ちの記述をそろえてください。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/units-generation/unit-of-work-story-map.md > US5.2（AC5.2.4） | AC5.2.4 の「ほかの得意先の情報のアドレスを直接開いても表示されない」を U2 に割り当てていますが、得意先の情報を持つ画面（S-02c 完了、受注）は U1 と U4 が作ります。U2 は U4 に依存しないため、U2 で確かめられるのは U1 で作った範囲だけです。Ordering の「自分の注文だけ」の制限をどのユニットが作るかも書かれていません。 | AC5.2.4 のうち「ほかの得意先の注文」の部分を、注文の画面を作る U1（S-02c）と U4 に割り当て直してください。U2 には、スタッフ向けの画面を得意先が開けない部分を残してください。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/units-generation/unit-of-work-dependency.md > U8 の依存（U7）、unit-of-work.md > U7「境目」 | U8 が U7 に依存するのは、AC3.4.7 を確かめるためだけです。U8 を作るのに U7 のコードは要りません。U7 は先に作られますが、電話注文の人の消去を、電話注文なしでは確かめられません。Should の U8 を外すと、電話注文の消去（AC3.4.7）がどこでも確かめられなくなります。 | 次のどちらかにしてください。(a) U7 が、受付方法「電話」の受注をテスト用のデータで用意して確かめ、U8→U7 の依存を外す。(b) 依存は残し、U8 を外すと AC3.4.7 が未確認になると story-map に書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/units-generation/unit-of-work.md > U1（大きさ XL） | U1 は最大のユニットで、土台（環境、データベース、テスト、枠）に加え、スタッフと得意先の 2 種類のログイン、単品・花束の登録、商品一覧、会員登録、注文、受注一覧までを含みます。ここを通るまで次のユニットに進めません。team-practices の範囲「商品を 1 件登録し、注文し、受注として確認する」には収まっています。ただし、通ったと言える 1 本の流れ（どの画面からどの画面まで）が書かれていません。 | U1 に、人が確かめる 1 本の流れ（例：初期データのスタッフで単品と花束を登録、会員登録、注文、受注一覧で確認）と、含めない範囲の境目を 1〜2 行で足してください。Q2 の答えは変えません。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/units-generation/unit-of-work-story-map.md > US1.2 | US1.2 の 3 つの受入条件は U3、U4、U5 に分かれ、U4 と U5 は修正の画面を使わずテスト用のデータで確かめます。修正の操作から、届け日と使える最後の日の変化まで通して確かめるユニットがありません。 | 3 つのユニットがそろった後に、通しで確かめる場所（U6 の後の Build and Test など）を story-map の「複数のユニットにまたがるストーリー」に 1 行で書いてください。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage units-generation | pass: true、gaps・orphans・invalid は 0 | 25 個のストーリーすべてに担当ユニットがあります。ただし、受入条件の分担の正しさは見ていません。上の指摘は、手で突き合わせた結果です。 |
| 依存の循環（unit-of-work-dependency.md の YAML を手で確認） | 循環なし | U1 を根に、U2、U3〜U5、U6〜U7、U8〜U9 の順に並べられます。components.md の部品の依存とも矛盾しません（Catalog←Ordering、Inventory、StockProjection は、U1 が Catalog の最小限を作るので成り立ちます）。 |

### Summary

ユニットの境目、依存の向き、ストーリーの割り当てはおおむね確かで、循環も、画面や操作の持ち主がいない箇所もありません。ステージの範囲も守られています（作る順番のおすすめはなく、ユニット内の順番は許される内容です）。承認の前に決めるべきことは 2 つです。許可の仕組みを U1 と U2 のどちらが持つか（ADR-006 との整合）と、日数の計算と受注への写しを、どのユニットが作るかです。
