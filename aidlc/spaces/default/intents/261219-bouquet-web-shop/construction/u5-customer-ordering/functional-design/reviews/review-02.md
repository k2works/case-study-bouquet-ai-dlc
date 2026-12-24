## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.2 手順 5 と 6、BR31.3、BR35.2 | 手順 5 で K7 の reserveUses を呼ぶが、reserveUses は入力に orderNumber を要る（contract-summary.md K7）。注文番号を取るのは手順 6 で、順が逆になっている。BR31.3 の「数え場所を押さえるのは取引の最後」も成り立たない。番号を手順 5 より前に取ると、数え場所の行の押さえが、判定を含む確定の大半の間続き、商品や単品が違う確定どうしも 1 本に並ぶ。BR31.12 の「門で 8 件同時」「2 秒」の見積もりと合わない | 注文番号を取る位置を、reserveUses の前に決め直す。数え場所を押さえる時間が長くなる影響（確定どうしが直列になる点）を BR31.3、BR31.12、BR35.3 に書く。または、番号の取り方を、押さえを短くできる形（例: 判定の前に取り、押さえは 1 回の更新だけにする）に変え、BR35.2 の押さえる順と矛盾しないことを示す | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.5、BR31.2 手順 0 と 1 | 同じ送信番号の二重確定の確かめ（手順 0）が、押さえの前にあるだけで、押さえた後に確かめ直さない。同時に 2 通が届くと、後の方は手順 0 を通り抜け、先の確定が終わるのを待った後、先の確定が置いた使用予定を含めて判定する。最後の 1 個分なら materials-not-available になり、「1 回目の結果を返す」ではなく、受注が確定済みなのに「受けられない」と案内する。材料が足りれば、使用予定を二重に置こうとして、受注の一意の制約の違反で戻る。その場合に 1 回目の結果を返す道筋（制約の違反を捕まえて取引の外で読み直す）は書かれていない。また requireActiveCustomer が得意先の行を共有の押さえで済ませるのか、更新の押さえにするのかが決まっておらず、共有なら同じ得意先の確定は直列にならない | 単品を押さえた後（手順 4 の直後）に、送信番号を確かめ直す手順を足す。または得意先の行を更新の押さえにして、同じ得意先の確定を直列にし、押さえた後に確かめ直す。制約の違反を捕まえた場合の戻し方も決める。同時の二重送信のテスト観点（先が成功、後が材料不足になる組）を spec に書く | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.2 手順 2、4、7、BR35.2 | 商品の構成の読み取り（手順 2）が、単品を押さえる（手順 4）より前にあり、商品の行を押さえるとも書かれていない。U2 の BR は、押さえる順を仕入先、単品（コード順）、商品とし、商品の構成の変更と単品の停止は押さえて行う。U5 の BR35.2 は「得意先、単品、受注、数え場所」とだけ書き、商品を落としている（手順 7 の markUsed が商品の行を押さえるはず）。この状態では、U2 が商品を停止、または構成を変えた直後の古い構成で受注を作れ、停止の確かめの画面（受注番号の一覧、BR34.4）に出ない受注ができる。順が U2 とずれていないかを、U5 の文書だけでは示せない | 手順 2 の商品の読み取りを、単品の押さえの後へ移す（まず商品コードから単品を知るための読み取りと、押さえた後の読み直しの 2 段にする）。商品の押さえを BR35.2 の順（得意先、単品、商品、受注、数え場所）に足し、U2 の順（単品、次に商品）と同じ向きであることを書く | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR32.1、未決の問い 10 件目、entities.md > OrderDraft | Q2 の A は「24 時間で消す」と答えているが、実際は「読むとき、保存するときに消す」だけである。ログインしなくなった得意先の下書き（届け先の氏名、住所、電話番号）は、誰も読まないので消えず、無期限に残る。U8 の毎日の起動に足すかは「仮」のまま。消去の入口（個人情報を消すとき下書きも消す）も、K9 の anonymizeCustomer の契約には書かれておらず、U8 が呼ぶ保証がない | 24 時間を超えた下書きを確実に消す仕組みを、この設計で決める（例: 確定、保存、ログインのたびに全得意先の期限切れを一括で消す、または U8 の毎日の起動に足すことを U8 の取り込む事項として明記する）。個人情報の消去の入口が U8 から呼ばれることを、U8 への引き継ぎとして contract に書く | Resolved (reviewer) |
| R-05 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.9、BR34.1、BR29.7 | 検索の語（得意先の氏名、届け先の氏名）の守り方が「本文で受け取るか、記録のときに伏せる」と、2 つのうちどちらかを決めていない。既存の実装（src/main/java/bouquet/staffweb/RequestFacts.java の begin）は、クエリ文字列を付けた場所を要求の記録に残している。S6 と S9 の氏名の検索が GET のままなら、個人の氏名が記録に出る。BR31.9 の trigger は「受注を探す」までで、S9 の得意先の氏名の検索（BR29.7）が入っていない。本文で受け取る場合の、絞り込みと 50 件ずつの移動（再読み込み、戻る）の扱いも決まっていない | 検索の語の受け取り方を 1 つに決める（POST の本文、または記録側で該当の項目を伏せる）。S9 の氏名の検索も同じ決まりに入れる。決めた方式での絞り込みの条件と 50 件ずつの移動の引き継ぎ方を spec に書く | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.4、BR31.11、BR31.12 | 断られたとき、judgeShipDates（約 90 日分の判定）を、取引を戻す前か後か書いていない。手順 5 の続きで行うと、単品の押さえと門の席を、90 日分の計算の間、持ち続ける。BR31.11 の「取引の中で長い処理をしない」と矛盾する | 近い日の案内は、取引を戻して門を出た後、読み取りの取引で計算すると書く | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.3、entities.md > OrderNumberCounter | 「失敗で戻した番号は取引ごと戻るので、欠番になる場合がある」とある。取引ごと戻るなら欠番にならない。数え場所が取引の外で進む場合だけ欠番になる。entities.md の「失敗で戻した番号以外は戻さない」とも読みがずれる | どちらにするかを決めて、1 つの言い方にそろえる。取引の中で進めるなら、欠番は出ないと書く | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR29.8、BR35.2、BR35.3、BR34.3（電話番号か受付時間のどちらかが空なら未登録とする点）、traceability.json > coverage | 元の AC を持たない規則の扱い。BR29.8 は BR33.2、BR35.1 と重なる。BR35.2 は Customer の version を言うが、得意先の登録情報を変える操作がこの単位にない（パスワードの変更は U1）。BR35.3 は NFR の言い直し。BR34.3 の「どちらかが空」は、K4 の getShopContact の意味に未確認で足した条件。traceability.json はこれらを `N/A` と、出どころの文で表しているが、実際は設計者の足した規則である | 重なる規則は 1 つにまとめる。BR35.2 は、版が必要な操作（受注の状態変更）に絞る。BR34.3 の条件は未決の問いに足す。traceability.json では、AC を持たない規則を、出どころ（FR、NFR、Q）を明記した別の欄に分ける | Resolved (reviewer) |
| R-09 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.10、BR33.3、BR31.3 | 引き継ぎの明確さ。(1) U1 の確認用の命令に足す確認は、U1 の完成した成果物を変えるが、誰がいつ作るか（U5 の Code Generation か）が書かれていない。(2) U6 の取り消し、U7 の結束は「同じ取引で使用予定を消す」とあるが、U6 と U7 が単品を先に押さえ、その後に受注を押さえる順（BR35.2）を守る必要がある。U6 の取り消しは、受注から単品を知るので、U4 の「発注から単品を知ってから押さえる」と同じ扱いを、U6 と U7 への引き継ぎに明記すべき。(3) U8 が受注の個人情報 5 項目を消す入口と、数え場所を「最大の番号より後ろへ進める」入口の名前、入力が、entities.md と rules.md に定まっていない | 引き継ぎの一覧（U6、U7、U8 ごと）を spec に足し、確認の追加の担当、押さえる順、消去と数え場所の入口の形（入力、出力）を書く | Resolved (reviewer) |
| R-10 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.3、BR31.12、entities.md > OrderNumberCounter | 数え場所は「表の 1 行（lastNumber）」として書かれているのに、「取引に縛られず進み、行を押さえない」「取引が戻っても番号は戻らない」と書かれている。PostgreSQL の行の更新は取引が終わるまで押さえが残るので、行の更新で作ると、手順 5 から確定までの間（reserveUses を含む）ずっと数え場所が押さえられ、BR31.12 の「商品や単品が違う確定は並んで進む」と、BR31.3 の「1 本に並ばない」が成り立たない。「データベースの連番のように」とあるので、データベースの連番（シーケンス）が意図と読めるが、そうとは決めていない。また、控えから戻した後の保証が足りない。advanceOrderNumberTo は「今の値と受注の表の最大の番号の大きい方」へ進めるだけで、控えの後に確定して失われた受注の番号は、数え場所も控えと一緒に巻き戻るので、再び使われる。BR31.3 の「控えから戻した後も、重ならない」は、戻した後の表に残る受注に対してしか言えない。K8 の未決の問い「控えから戻した後に番号が重ならない方法」の答えとして、この限りを書いていない | 数え場所の実体を 1 つに決める（例: データベースの連番。上限は連番の最大値で表し、advanceOrderNumberTo は連番の値を進める操作とする）。「取引の中で取る」「取引に縛られず進む」の 2 つの言い方を 1 つにそろえる。「重ならない」の範囲を、戻した後の表にある受注に対してだけと書き、控えの後に失われた受注の番号が再び使われ得ることと、その影響（操作の記録の読み合わせ、得意先に伝えた番号）を、未決の問いに足して事業責任者に確かめる。必要なら数え場所を控えの外に置く案も並べる | New |
| R-11 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.2 手順 4、BR35.2、functional-spec.md > 押さえる順の段落 | 手順 4 は商品の行を押さえて構成を読み直すが、K4 には単品の押さえ（Catalog.lockItems）はあっても、商品を押さえて読む入口がない（既存の lockProduct は U2 の中だけで、更新の押さえである。K4 の契約にも、引き継ぎの表にもない）。また、BR35.2 と spec は「商品（共有の押さえ）」と書くが、手順 4 は使われた印のない商品を最初から更新の押さえにするとあり、言い方がそろっていない | K4 に足す入口（商品の押さえと構成の読み取り、共有か更新かの別）を名前と入力と出力で spec の引き継ぎ（U5 自身）に書く。BR35.2 と spec の「共有」に、使われた印がないときは更新と添える | New |
| R-12 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.2（取引の前の読み取り）、BR31.5 | 商品が受けられるか、届け日が範囲の中か、の確かめを、送信番号の確かめより前に行っている。1 回目で受注が確定した後、商品が停止された、または日付が変わって届け日が範囲の外になった後に、二重の送信（再読み込み、戻る）が届くと、1 回目の結果を返さず、invalid-input を返す。AC5.2.4 の「1 回目の結果を返す」と合わない。あわせて、手順 2 が「後の確定が先の確定の結果を必ず見る」ことは、書き込みの取引が READ COMMITTED であることに頼っているが、文書に書かれていない | 同じ得意先の送信番号の確かめ（読み取りだけ）を、取引の前の確かめより前に行い、あれば 1 回目の結果を返すと書く。手順 2 が READ COMMITTED を前提とすることを BR31.5 に 1 行足す | New |
| R-13 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR31.9、BR34.1、functional-spec.md > 引き継ぎ（U5 自身） | 検索の語を「要求の記録（RequestFacts の begin）が残すクエリ文字列」で伏せるとあるが、実コードの RequestLog は経路の名前、方法、結果、時間だけを出し、クエリ文字列を出していない。begin が残す場所は、失敗の画面の再読み込み、ログイン後の戻り先（StaffGateFilter の returnPath）、枠の現在地に使われる。ここを許可の一覧で削ると、絞り込み条件が再読み込みと戻り先から消える。実際に語が出る道（ブラウザの履歴、Referer、失敗の画面の表示）は検討されていない。また、得意先向けの入口が RequestFacts を使うかも決まっていない | 伏せる対象を、実際に語が出る場所（要求の記録、戻り先、失敗の画面、動作の記録）ごとに挙げて決める。戻り先と再読み込みで条件を保つか落とすかを決める。得意先の入口が使う部品と、許可の一覧を持つ場所を書く。検索の語を出さないテスト（spec の観点 4）の対象を、その場所に合わせる | New |
| R-14 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/functional-design/rules.md > BR35.2、BR29.7 | BR35.2 は「得意先の登録情報を変える操作は U5 にないので、得意先の版は使わない」と書くが、K9 の issueTemporaryPassword は accountKind が customer のときも version（画面を開いたときの版）を受け取り、違えば changed-by-other で断る。BR29.7 は version を渡すと書かず、Customer の version を誰がいつ進めるかも書かれていない。同じ送信が 2 回届いたとき、先に返した仮のパスワードを使えるまま残す、という K9 の目的が、得意先の分で満たされない | BR29.7 に、S9 が画面を開いたときの Customer の version を渡すことと、version を進める操作（仮のパスワードの発行、停止、消去、パスワードの変更）を書く。BR35.2 の「得意先の版は使わない」を直す | New |

> R-01 Reviewer note: BR31.2 は、番号を取る（手順 5）を reserveUses（手順 6）の前に置いた。BR31.3、BR31.12、spec の押さえる順も同じ向きに直っている。数え場所を押さえない形にしたことで、直列になるのは同じ得意先と同じ単品だけになった。ただし、押さえない数え場所の実体が文書で決まっていない点は、新しい指摘 1 に移す

> R-02 Reviewer note: 得意先の行を更新の押さえにし（手順 1）、その直後に送信番号を確かめ直す（手順 2）形に直った。Transactions の書き込みの取引は既定の READ COMMITTED なので、押さえを待った後の読み取りは先の確定を見る。一意の制約の違反は、取引を戻して外の読み取りで 1 回目を返す道筋（手順 7）がある。テストの観点 (2)(3) も spec にある。K2 の requireActiveCustomer と K9 の suspendCustomer の契約とも向きが合う

> R-03 Reviewer note: 商品の構成の読み直しを単品の押さえの後（手順 4）に移し、押さえる順を得意先、単品、商品、受注に固定した（BR35.2、spec）。U2 の仕入先、単品、商品、U3 と U4 の単品、発注、U6 と U7 の単品、受注と、向きの逆転はなく、循環は見つからない。カタログの実装でも、markUsed は押さえ済みの行への更新である。実装に必要な商品の押さえの入口が K4 にない点は、新しい指摘 2 に移す

> R-04 Reviewer note: 期限切れの下書きの消去を、(1) 読む、保存する、確定するとき、(2) ログイン、保存、確定のたびの全得意先分の一括削除（100 件まで、別の短い取引）、(3) U8 の 1 日 1 回の起動で purgeExpiredDrafts を呼ぶ、の 3 本にした。U8 の責務には「1 日 1 回の起動」がある（unit-of-work.md）。個人情報を消す入口 deleteDraftOfCustomer と U8 への引き継ぎも spec の表にある

> R-05 Reviewer note: 「記録側で伏せる」に 1 つ決め、S6 と S9 の両方の検索を BR31.9、BR34.1、BR29.7 に入れ、許可の一覧を既定で残さない形にした。決め方は閉じている。ただし、対象にした場所が実コードと合っていない点は、新しい指摘 4 に移す

> R-06 Reviewer note: BR31.4 に、近い日の案内は取引を戻して門を出た後、読み取りの取引で計算すると書いた

> R-07 Reviewer note: 取引に縛られない数え場所として、欠番を許す扱いにそろえた。BR31.3、entities.md、未決の問い 8 件目が同じ言い方になった。「取引の中で取る」と「取引に縛られず進む」が並ぶ書き方が残るので、新しい指摘 1 で 1 つにそろえる

> R-08 Reviewer note: BR29.8 と BR35.3 を統合して欠番にし、BR35.2 を受注の版と押さえる順に絞った。BR34.3 の「片方だけ空」は未決の問い 15 件目に入った。traceability.json は rules_without_ac と merged_rules に分けて出どころを書いた。ただし BR35.2 の「得意先の版は使わない」は K9 と合わない（新しい指摘 5）

> R-09 Reviewer note: spec に U5 自身、U6、U7、U8 ごとの引き継ぎの表ができ、確認の追加の担当、押さえる順、advanceOrderNumberTo、deleteDraftOfCustomer、purgeExpiredDrafts の入力と出力が書かれた

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 検証ツール | stage に指定なし。手で確認した | 次の 4 行は手での確認である |
| 要件と AC の網羅 | traceability.json の upstream_ids の AC は、coverage にすべて対応がある。AC を持たない規則は rules_without_ac（BR31.3、31.9、31.12、35.2）と merged_rules に分けてある | 漏れはない。BR34.3 は AC1.6.3 に対応している |
| 未決の問い | rules.md の表は 16 行で、spec の「16 件」と合う。仮の値は表にあり、1 か所の定数か設定に置くとある | 数と仮の値は妥当。件数の食い違いはない |
| 押さえる順 | U5 は得意先、単品（コード順）、商品、受注。U2 は仕入先、単品、商品。U3 と U4 は単品、発注、数え場所。U6 と U7 は単品、受注。実コード（Catalog、CatalogStore、Transactions、Purchasing）の押さえ方と向きが合う | 循環とデッドロックの道筋は見つからない。得意先の更新の押さえは、U8 の停止、消去の流れとも向きが合う |
| 実コードとの突き合わせ | Transactions.runChangingStock は同時 8 件、待ち 5 秒、書き込みの取引は既定の READ COMMITTED。接続の lock_timeout は 5 秒。RequestLog はクエリ文字列を出さない。データベースは PostgreSQL | 上の新しい指摘 1、3、4 の根拠 |

### Summary

1 回目の Major 5 件（番号を取る順、二重送信の確かめ直しと一意制約の戻し方、押さえる順と U2 などとの整合、下書きの確実な消去、検索の語の守り方）は、文書の上で直っている。残る Major は 1 件で、押さえない数え場所の実体（連番かどうか）と、控えから戻した後の「重ならない」の範囲を決めていないことである。Critical はなく Major は 2 件以下なので READY とするが、この Major と Minor 4 件は、Code Generation の前に文書へ反映することを勧める。
