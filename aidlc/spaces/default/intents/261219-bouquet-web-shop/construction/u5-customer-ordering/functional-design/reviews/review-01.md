## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.2 手順 5 と 6、BR31.3、BR35.2 | 手順 5 で K7 の reserveUses を呼ぶが、reserveUses は入力に orderNumber を要る（contract-summary.md K7）。注文番号を取るのは手順 6 で、順が逆になっている。BR31.3 の「数え場所を押さえるのは取引の最後」も成り立たない。番号を手順 5 より前に取ると、数え場所の行の押さえが、判定を含む確定の大半の間続き、商品や単品が違う確定どうしも 1 本に並ぶ。BR31.12 の「門で 8 件同時」「2 秒」の見積もりと合わない | 注文番号を取る位置を、reserveUses の前に決め直す。数え場所を押さえる時間が長くなる影響（確定どうしが直列になる点）を BR31.3、BR31.12、BR35.3 に書く。または、番号の取り方を、押さえを短くできる形（例: 判定の前に取り、押さえは 1 回の更新だけにする）に変え、BR35.2 の押さえる順と矛盾しないことを示す | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.5、BR31.2 手順 0 と 1 | 同じ送信番号の二重確定の確かめ（手順 0）が、押さえの前にあるだけで、押さえた後に確かめ直さない。同時に 2 通が届くと、後の方は手順 0 を通り抜け、先の確定が終わるのを待った後、先の確定が置いた使用予定を含めて判定する。最後の 1 個分なら materials-not-available になり、「1 回目の結果を返す」ではなく、受注が確定済みなのに「受けられない」と案内する。材料が足りれば、使用予定を二重に置こうとして、受注の一意の制約の違反で戻る。その場合に 1 回目の結果を返す道筋（制約の違反を捕まえて取引の外で読み直す）は書かれていない。また requireActiveCustomer が得意先の行を共有の押さえで済ませるのか、更新の押さえにするのかが決まっておらず、共有なら同じ得意先の確定は直列にならない | 単品を押さえた後（手順 4 の直後）に、送信番号を確かめ直す手順を足す。または得意先の行を更新の押さえにして、同じ得意先の確定を直列にし、押さえた後に確かめ直す。制約の違反を捕まえた場合の戻し方も決める。同時の二重送信のテスト観点（先が成功、後が材料不足になる組）を spec に書く | New |
| R-03 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.2 手順 2、4、7、BR35.2 | 商品の構成の読み取り（手順 2）が、単品を押さえる（手順 4）より前にあり、商品の行を押さえるとも書かれていない。U2 の BR は、押さえる順を仕入先、単品（コード順）、商品とし、商品の構成の変更と単品の停止は押さえて行う。U5 の BR35.2 は「得意先、単品、受注、数え場所」とだけ書き、商品を落としている（手順 7 の markUsed が商品の行を押さえるはず）。この状態では、U2 が商品を停止、または構成を変えた直後の古い構成で受注を作れ、停止の確かめの画面（受注番号の一覧、BR34.4）に出ない受注ができる。順が U2 とずれていないかを、U5 の文書だけでは示せない | 手順 2 の商品の読み取りを、単品の押さえの後へ移す（まず商品コードから単品を知るための読み取りと、押さえた後の読み直しの 2 段にする）。商品の押さえを BR35.2 の順（得意先、単品、商品、受注、数え場所）に足し、U2 の順（単品、次に商品）と同じ向きであることを書く | New |
| R-04 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR32.1、未決の問い 10 件目、entities.md > OrderDraft | Q2 の A は「24 時間で消す」と答えているが、実際は「読むとき、保存するときに消す」だけである。ログインしなくなった得意先の下書き（届け先の氏名、住所、電話番号）は、誰も読まないので消えず、無期限に残る。U8 の毎日の起動に足すかは「仮」のまま。消去の入口（個人情報を消すとき下書きも消す）も、K9 の anonymizeCustomer の契約には書かれておらず、U8 が呼ぶ保証がない | 24 時間を超えた下書きを確実に消す仕組みを、この設計で決める（例: 確定、保存、ログインのたびに全得意先の期限切れを一括で消す、または U8 の毎日の起動に足すことを U8 の取り込む事項として明記する）。個人情報の消去の入口が U8 から呼ばれることを、U8 への引き継ぎとして contract に書く | New |
| R-05 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.9、BR34.1、BR29.7 | 検索の語（得意先の氏名、届け先の氏名）の守り方が「本文で受け取るか、記録のときに伏せる」と、2 つのうちどちらかを決めていない。既存の実装（src/main/java/bouquet/staffweb/RequestFacts.java の begin）は、クエリ文字列を付けた場所を要求の記録に残している。S6 と S9 の氏名の検索が GET のままなら、個人の氏名が記録に出る。BR31.9 の trigger は「受注を探す」までで、S9 の得意先の氏名の検索（BR29.7）が入っていない。本文で受け取る場合の、絞り込みと 50 件ずつの移動（再読み込み、戻る）の扱いも決まっていない | 検索の語の受け取り方を 1 つに決める（POST の本文、または記録側で該当の項目を伏せる）。S9 の氏名の検索も同じ決まりに入れる。決めた方式での絞り込みの条件と 50 件ずつの移動の引き継ぎ方を spec に書く | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.4、BR31.11、BR31.12 | 断られたとき、judgeShipDates（約 90 日分の判定）を、取引を戻す前か後か書いていない。手順 5 の続きで行うと、単品の押さえと門の席を、90 日分の計算の間、持ち続ける。BR31.11 の「取引の中で長い処理をしない」と矛盾する | 近い日の案内は、取引を戻して門を出た後、読み取りの取引で計算すると書く | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.3、entities.md > OrderNumberCounter | 「失敗で戻した番号は取引ごと戻るので、欠番になる場合がある」とある。取引ごと戻るなら欠番にならない。数え場所が取引の外で進む場合だけ欠番になる。entities.md の「失敗で戻した番号以外は戻さない」とも読みがずれる | どちらにするかを決めて、1 つの言い方にそろえる。取引の中で進めるなら、欠番は出ないと書く | New |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR29.8、BR35.2、BR35.3、BR34.3（電話番号か受付時間のどちらかが空なら未登録とする点）、traceability.json > coverage | 元の AC を持たない規則の扱い。BR29.8 は BR33.2、BR35.1 と重なる。BR35.2 は Customer の version を言うが、得意先の登録情報を変える操作がこの単位にない（パスワードの変更は U1）。BR35.3 は NFR の言い直し。BR34.3 の「どちらかが空」は、K4 の getShopContact の意味に未確認で足した条件。traceability.json はこれらを `N/A` と、出どころの文で表しているが、実際は設計者の足した規則である | 重なる規則は 1 つにまとめる。BR35.2 は、版が必要な操作（受注の状態変更）に絞る。BR34.3 の条件は未決の問いに足す。traceability.json では、AC を持たない規則を、出どころ（FR、NFR、Q）を明記した別の欄に分ける | New |
| R-09 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.10、BR33.3、BR31.3 | 引き継ぎの明確さ。(1) U1 の確認用の命令に足す確認は、U1 の完成した成果物を変えるが、誰がいつ作るか（U5 の Code Generation か）が書かれていない。(2) U6 の取り消し、U7 の結束は「同じ取引で使用予定を消す」とあるが、U6 と U7 が単品を先に押さえ、その後に受注を押さえる順（BR35.2）を守る必要がある。U6 の取り消しは、受注から単品を知るので、U4 の「発注から単品を知ってから押さえる」と同じ扱いを、U6 と U7 への引き継ぎに明記すべき。(3) U8 が受注の個人情報 5 項目を消す入口と、数え場所を「最大の番号より後ろへ進める」入口の名前、入力が、entities.md と rules.md に定まっていない | 引き継ぎの一覧（U6、U7、U8 ごと）を spec に足し、確認の追加の担当、押さえる順、消去と数え場所の入口の形（入力、出力）を書く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 照らし合わせ（stages の検証ツールは指定なし。手で確認） | 要件・AC の網羅: traceability.json の upstream_ids に対し、AC5.1.1 から AC5.4.3、AC2.1.1 から AC2.4.4、AC6.1.1 は rules.md に対応が見つかった。AC の漏れは見つからなかった | 網羅は足りている。AC を持たない規則（BR29.8、31.3、31.9、31.12、35.2、35.3）のうち、31.3、31.9、31.12 は Q1、FR16.2、NFR を出どころとして妥当。29.8、35.2、35.3 は上の Minor のとおり |
| 未決の問い 13 件 | rules.md の表は 13 行で、spec の「13 件」と数が合う。仮の値は定数か設定に置く旨がある | 扱いは妥当。ただし BR34.3 の未登録の条件は 13 件に入っていない（Minor に記載） |
| 押さえる順の突き合わせ | U4（単品、発注、数え場所）、U2（仕入先、単品、商品）に対し、U5（得意先、単品、受注、数え場所）は、得意先を先頭に置くだけで、U3 と U4 は得意先を押さえないので、向きの食い違いによる循環は、文書上は見つからなかった。ただし商品の押さえが U5 の順に出ていない（Major 3 件目） | 順の逆転によるデッドロックは見つからないが、商品の押さえと、番号取得の位置が未整理 |
| 在庫の本数と使用予定の整合 | BR31.10 と spec は、本数を減らさず使用予定だけを置き、日別の在庫予定は出荷日が今日以降の使用予定だけで計算するとしている。StockStore の planned_use の読み方（ship_date >= from）とも合う | 整合は取れている |

### Summary

注文確定の取引の手順に、設計どうしの矛盾が 3 件ある（注文番号の取得が reserveUses の後になっている点、二重送信の確かめ直しがない点、商品の押さえが順に出ていない点）。さらに、下書きを 24 時間で確実に消す仕組みと、検索の語を記録に出さない方式が未決のまま残っている。Major が 5 件あるため NOT-READY とする。要件と AC の漏れ、引当てと日別の在庫予定の整合、未決の問い 13 件の扱いは、おおむね妥当である。
