## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T01:04:02Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/functional-design/rules.md > 許可の表（U1 の入口）、functional-spec.md > WF7 | S-02a と S-02b に出す「花束の名前と価格」を、どの入口から読むかが書かれていない。許可の表の Catalog には「販売中の花束を読む」（一覧）しかなく、WF7 の図にも画面から Catalog への読み取りがない。表にない操作は断る（BR5.1）ので、開発者は「一覧から ID で選ぶ」と推測するしかない。花束がないときの「ページが見つかりません」を何が返すのかも決まっていない | WF7 と許可の表に、S-02a と S-02b が花束の内容を読む入口を書く（例：販売中の花束を読む結果から ID で選び、なければ「ページが見つかりません」）。販売停止の花束は U1 では作れないので、U4 が足す扱いも 1 行添える | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/functional-design/rules.md > BR3.1、BR3.3 の「登録した順」、entities.md > Item、Bouquet | 単品の一覧と商品一覧を「登録した順」に出すとあるが、Item と Bouquet には登録の順を決める項目（登録日時や通し番号）がない。ID の形は NFR 以降に任されており、並びをどの値で決めるかが開発者の推測になる。テストで並びを確かめることもできない | 登録の順を決める項目を entities.md に足す（受注の注文番号のように単調に増える値、または登録日時）。または並びは「ID の昇順」と決め、ID を単調に増える値にすることを書く | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/functional-design/rules.md > BR1.1（「保存できる範囲を超える」） | 「保存できる範囲」の具体的な上限（文字数、整数の最大値、価格の最大など）がどこにもない。データベースの決定は次のステージだが、境界値のテストを書くには値が要る。決まらないまま構築に入ると、上限を開発者が決めることになる | 次の NFR Requirements で上限（text の最大文字数、integer と money の最大値）を決めると記し、決める場所を Assumptions & Open Questions に足す。決まるまでの暫定値を書いてもよい | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/functional-design/functional-spec.md > 契約との対応（C0、C1 の行）、BR5.2 | C0 の行が「U1 での違い：なし」だが、ROLE_MISSING の行き先は C0 では S-13 なのに、U1 は Q5 によりその場の「この画面は使えません。」にしている。C1 も、確かめるたびに最後の操作の日時を更新するという契約の動きを U1 では行わない（entities.md の lastActivityAt）のに、違いの欄に出ていない。契約を読んで作るユニットが取り違える恐れがある | C0 の行に ROLE_MISSING の行き先の違い（U2 が S-13 にする）を、C1 の行に最後の操作の日時の更新は U2 が足すことを書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/functional-design/entities.md > relationships（Order から OrderSubmission）と OrderSubmission、aidlc/spaces/default/intents/261218-bouquet-webshop/inception/domain-design/components.md > Order の references | Order は OrderSubmission を指す（entities.md）が、components.md の Order の references に OrderSubmission がない。また、「発行の記録を消した後も値を残す」とあるのに、記録を消す決まりがない。確認の画面を開くたびに記録が増えるので、使われない記録が溜まる。U4 が期限を足すまでの扱いも、どこにも書かれていない | components.md の Order の references に OrderSubmission を足す。発行の記録を消す決まりを書くか、「U1 では消さない。消す決まりは U4 が足す」と明記する | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/functional-design/functional-spec.md > 受け持つストーリー（US5.2 の行）、traceability.json > AC5.2.4 | ストーリーとユニットの対応表では、AC5.2.4 のうち「得意先がスタッフ向けの画面を開けないこと」は U2 の分担。しかし U1 の WF9 と BR5.1 は STAFF_ONLY で得意先を断るので、同じ動きを U1 も作る。トレーサビリティでは AC5.2.4 が OK のため、U1 と U2 のどちらがそのテストを持つかが曖昧 | 受け持つストーリーの表に「得意先がスタッフ向けの入口を断られる動きは U1 の入口の仕組みとして作り、AC5.2.4 のこの部分の確かめは U2 が持つ」と書くか、U1 でも自動テストを持つと決める | New |

### Validation Tool Results

| Tool | Result | Interpretation |
| :--- | :--- | :--- |
| 検証ツールは実行していない | 該当なし | このステージの検証は、成果物の目視と、入力の文書との突き合わせで行った。traceability.json の AC と BR の対応は、stories.md、story map と手作業で照合し、食い違いはなかった |

### Summary

U1 の分担（US1.1、US1.3、US2.1〜US2.5、US3.1、US5.1、US5.2 の一部）は、unit-of-work.md とストーリーとユニットの対応表に合っており、U1 で守らない決まりも U2〜U4 の担当と食い違っていません。OrderSubmission の追加と C4 の未決の解消は、components.md、contract-summary.md、entities.md、rules.md の間で一致しています。Critical と Major はなく、残るのは構築前に補えば足りる Minor の穴です。
