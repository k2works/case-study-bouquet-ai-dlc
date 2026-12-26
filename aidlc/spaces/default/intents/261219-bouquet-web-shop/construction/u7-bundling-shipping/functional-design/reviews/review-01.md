## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/functional-design/rules.md > BR40.1、BR40.2、BR40.4 手順 3 | BR40.1 は「表示の割り当ては、結束するとき実際に使う分と同じ計算」と書く。しかし表示は、その日の受付済みの受注すべてを注文番号の順に処理する。確定は、選んだ受注（商品ごとのまとめ、または一部だけ）だけで割り当て直す。選んだ範囲が違えば、実際に使う入荷分（前の受注が使う分が抜けて古い入荷分に当たる）は、画面に出した入荷分と食い違う。AC7.1.2 は画面に出した入荷分を使うことを求める。また、商品をまたいで同じ単品を使う受注は注文番号の順で共有されるが、その商品ごとの割り当て範囲を決めていない。100 件を超える日に区切りごとに処理するときの扱いもない | 割り当ての範囲を 1 つに決める。たとえば「表示も確定も、選んだ出荷日の受付済みの全受注を注文番号の順に割り当て、選んだ受注の分だけを採る」とする。この場合、確定の取引の中でも全受注を読み直して同じ割り当てにする。もう 1 つの選び方は、画面に出す割り当てに「全部を結束した場合」と注記し、一部だけの結束では実際の入荷分が変わることを示す。区切りをまたぐ日の計算範囲も書く | New |
| R-02 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/functional-design/rules.md > BR44.3 (a) | 確認は「結束の記録を持つ受注」だけを対象にする。結束済みなのに在庫の増減の行が 1 件もない受注（一番検出したい欠け）は、対象から外れ検出されない。確認用データの受注との区別も、Code Generation に先送りで未定である | 結束済みと出荷済みの受注のうち、確認用データを示す印（注文番号の形、または確認用データの一覧）を持たないものは、記録 0 件も食い違いとする。区別の方法を、この設計で 1 つ決める | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/functional-design/rules.md > BR40.2 と interaction-spec の補足（「出荷日と注文番号の順」） | 足りない受注を飛ばし、後の受注に続ける規則は、注文番号の若い受注が材料を得られず、遅い受注が先に結束できる状態を作る。仮置きとして未決の問い 2 に載っているが、AC7.2.3 の確かめでは「飛ばされた受注は、何度でも足りない」ことの画面の説明がない | 足りない受注の横に「後の受注の分を含めて足りない」場合の見え方（不足本数は飛ばした時点の残りに対する本数）を 1 文で足す。事業責任者の確認を Code Generation の前に取る | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/functional-design/rules.md > BR40.4（上限 100 件）、未決の問い 1 と 7 | 1 回 100 件の上限は NFR2 の「1 日 100 件」と同じ数で、ちょうど 1 日分の件数は、その日の追加の受注（ちょうど 101 件目）を結束できない。取引の長さ（100 受注、単品の数が多い場合）と共通の門の 5 秒待ちは測っていない。ほかの単位の変更が 8 席を埋める日に、100 件の結束が 5 秒を超える恐れがある | 上限を、NFR2 の 1 日 100 件に余裕を足した値にするか、101 件目以降を次の区切りで結束できると画面に書く。NFR の設計で測るまでの暫定として、定数 1 か所にあることを確かめる項目を Code Generation の手順に入れる | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/functional-design/rules.md > BR43.1 | S2 の「出荷の記録がない受注」は、AC3.4.4（出荷日が昨日の受付済み）に加えて、結束済みで出荷されていない受注も含める。K8 の searchOrders の決まりには合うが、AC にない拡張であることを書いていない。traceability の AC3.4.4 の行にも出てこない | BR43.1 に「結束済みを含めるのは K8 の決まりによる拡張」と書く。traceability.json の AC3.4.4 の note に同じことを足す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/functional-design/traceability.json > upstream_ids と coverage | 上流の ID の一覧に、U7 自身の規則 BR44.1 から BR44.3 を入れている。AC1.4.1 は BR40.1 だけに結んでいるが、結束と出荷できずの受け付け（BR40.3、BR42.1）でも商品の行を読まない確かめがある。AC3.2.2 は BR42.2 だけで、結束による使用予定の削除（BR40.4 手順 5）が入っていない | BR44.x を upstream_ids から外し、rules_without_ac だけに置く。AC1.4.1 に BR40.3、BR42.1 を、AC3.2.2 に BR40.4 を、対応として足す | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/functional-design/rules.md > BR40.3 と BR40.4 手順 2（今日の日付） | 出荷日が今日かの確かめは、取引の中の日本時間で行う。画面を開いたときの今日と違えば断る、とあるが、0 時をまたいだ後の応答（「出荷日の当日だけ」か「出荷日を過ぎた」か）の文言と、画面が示す選び直しの手順が決まっていない | 0 時をまたいだ場合の応答の文言（出荷日を過ぎたので出荷できずにするを選ぶ）を 1 文で決める | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この段階に検証の道具の指定がない。実行していない） | 該当なし | 手で突き合わせた。AC7.1.1 から AC7.4.3、AC3.4.4、AC3.4.5、AC5.3.2、AC1.4.1、AC3.2.2 は、すべてどれかの BR に結ばれている。K8 の allowed_transitions の 3 つの移りと、入口名（getBundlingInstruction、bundleOrders、shipOrders、markCouldNotShip）に、契約との食い違いはない。押さえる順（単品コードの順、次に受注の注文番号の順）は、U5 の BR35.2 と U6 の BR37.3 と同じで、行き詰まりはない（出荷は受注だけを押さえ、単品を持たないので循環しない）。 |

### Summary

要件と AC は、漏れなく規則に結ばれ、状態の移り、全部かゼロの取引、ロック順、U5・U6 との同時実行は、既存の契約と整合している。Critical はなく、Major は 1 件（表示と確定で割り当ての範囲が違う）で、割り当ての範囲を 1 つに決めれば実装できる。残りは Minor で、READY とする。
