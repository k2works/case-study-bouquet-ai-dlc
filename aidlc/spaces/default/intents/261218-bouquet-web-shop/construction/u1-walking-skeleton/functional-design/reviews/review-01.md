## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T02:59:46Z
**Iteration:** 1

### New findings

| Severity | Location | Finding | Required action |
| :--- | :--- | :--- | :--- |
| Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/functional-spec.md > W6 の末尾の段落と「注文の画面の状態」の図 | W6 は「C4 から C3 に戻ってもう一度押したときは、同じ値を使うので、同じ受注番号を示します」と書いている。状態の図では Completed から先へ進む線がなく、Confirming に戻れない。また、`checkOrder` の `notOrderable` と故障の知らせが Entering からどこへ移るかも図にない | 図に Completed から Confirming への線（同じ `submissionKey` のまま）を足す。または、W6 の文を「U1 では C4 から戻らない」に直す。Entering での `notOrderable` と故障の移り先も図か表に 1 行ずつ書く |
| Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/functional-spec.md > Workflows の冒頭「画面が時計を 1 回読んで `now` として渡します」と rules.md > BR9.3 | 冒頭は「画面」が時計を読むと書き、BR9.3 は「受け取る側の時計を読む。ブラウザーから送られた日時は使わない」と書いている。「画面」がブラウザー側かサーバー側か読み分けられず、実装者が時計の読み場所を取り違えるおそれがある | 冒頭の文を BR9.3 に合わせ、「画面を受け持つサーバー側が時計を 1 回読む」と書く。用語集に「画面」の意味を一言足す |
| Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/traceability.json > coverage の AC1.1.3、AC1.2.2、AC1.2.3 | 名前が空の場合（AC1.1.3）、構成が 0 行の場合（AC1.2.2）、名前か価格が空の場合（AC1.2.3）は、BR1.1 と BR2.1 が U1 で扱う。それなのに全体を `N/A` で u3-catalog に回している。U1 の試験の範囲が読み取れない | `N/A` の理由に「U1 は必須の欄（BR1.1、BR2.1）まで。形の誤りと誤りごとの示し方は U3」と書く。または、一部を `OK` にして BR1.1、BR2.1 を対応させる |
| Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/functional-spec.md（全体）と unit-of-work.md > U1「画面に共通の部分」「画面の幅ごとの並び」 | unit-of-work は U1 の作るものに、上のメニュー、誤りの一覧、知らせの枠、確認の窓の土台、C1 から C4 と S1 から S6 の幅ごとの並びを挙げている。functional-spec と traceability.json のどこにもこれらの記述も引き継ぎ先もない | 「画面に共通の部分」と「幅ごとの並び」を、mockups の節を指す短い一覧として functional-spec に足す。または、後のステージ（Frontend の設計）に引き継ぐと「後のステージに引き継ぐこと」に書く |
| Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/rules.md > BR1.4 | 形に合わない花材と花束の値を、保存先の故障と同じ「故障の知らせ」の道に載せている。contract-summary の CT1 では、故障は記録を残して例外のように返す道である。入力の誤りが故障の記録に混ざる。BR1.4 の文言は「入力した内容を確かめてください」で、W6 の故障の文言「もう一度お試しください」とも違う。承認済みの判断なので誤りではないが、実装で入力の誤りと故障が同じ扱いになる | BR1.4 に、この「故障」は記録に「入力の形の誤り」という原因で残すこと、画面の文は上の文を使うことを 1 文足す。U3 で `invalidInput` に変えるときの対象をこの節に残す |

### Validation Tool Results

| Tool | Result | Interpretation |
| :--- | :--- | :--- |
| なし（ステージ定義に検証用のツールの指定がない） | 該当なし | 手で確かめた。BR の全 ID（BR1.1 から BR9.4）が traceability.json の coverage か reverse に 1 回ずつ載っている。stories.md の U1 の 11 件と対応表の「単位の中で作る順」は一致する。計算の例（バラ、カスミソウ）は BR7.1 の手順で再計算して表と一致した。届け日の範囲（12/22 から 1/18 の 28 日）も一致した |

### Summary

手順、状態、受け渡しの形は、contract-summary の CT1 から CT9、components、ストーリーの割り当てと矛盾しなかった。このステージで直した contract-summary、components、mockups の差分も、rules.md と entities.md に合っている。順番の決まり（送り直しの確かめを先に行う）、同時の操作（在庫の版の番号、`submissionKey`、受注番号）、在庫推移の計算は、実装者が迷わない水準で決まっている。ひとまとまりの保存の具体的な方法は NFR Design に引き継いである。指摘は表現と引き継ぎの Minor が 5 件で、Critical と Major はないため READY とした。

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| - | - | - | No findings | No action required | Resolved |
