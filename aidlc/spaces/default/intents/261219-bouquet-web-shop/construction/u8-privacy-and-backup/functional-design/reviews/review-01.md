## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-26
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/functional-design/rules.md > BR45.2（1 取引 1,000 件の区切り）、functional-spec.md > 入口（K8 は「契約にすでにある」） | BR45.2 は「受注 1,000 件ごとに取引を区切る」と書く。しかし K8 の anonymizeOrders の契約（contract-summary.md）は、入力が expiredAsOf か customerId だけで、件数の上限も続きの目印も持たない。出力は「前に消したものも含めた対象の全注文番号」である。このため、呼ぶ側から 1,000 件に区切る手段がなく、区切りは作れない。また、返る番号は年とともに増える（5 年で 18 万件超）。それを毎日 K3 の anonymizeEntries に渡す形になっている。未決の問いに「測る」とあるが、区切りの仕組み自体が契約にない | K8 の anonymizeOrders に、件数の上限と続きの目印（たとえば limit と、前の区切りの最後の注文番号）を足すことを、functional-spec.md の入口の表に `added_by: U8` で書く。あわせて、「毎回返す番号」をどう絞るか（今回消した分だけ返す、または操作の記録の側で personalContent が残る番号だけを選ぶ）を 1 つ決める。決めた形を contract-summary.md に書き足す手順を、引き継ぎの表の Code Generation の行に入れる | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/functional-design/rules.md > BR48.2、BR49.3 の (5)〜(9)、BR49.6 | 起動のとき「印があれば BR49.4 の消し直しを行う」と BR48.2 は書くが、印の stage（restoring か redoing）で分けていない。stage が restoring のとき、控えの取り込みは途中で、表は作り直しの最中か、まだ移行されていない。ここで suspendService（業務データの表 ServiceState に書く）と、消し直し（受注と得意先の表を読み書きする）を行うと、壊れた表や、存在しない表を相手にする。functional-spec.md の休止の表は「restoring: 起動しても休止」とだけ書き、BR49.6 は redoing の続きだけを起動に結び付けている。3 か所が食い違う。また、`./bouquet restore` は手元の命令だが、消し直しの入口 redoAfterRestore は「画面から呼べない専用の入口」である。命令がそれをどう呼ぶか（アプリを起動して起動の処理に任せるのか、別の形か）が決まっていない | stage 別の動きを 1 つの表にする。restoring のとき、起動は休止の表示だけを行い（表には書かず、消し直しも行わない）、取り込みは同じ命令だけが続ける。redoing のときだけ、起動の消し直しが走る。あわせて、戻す命令が redoAfterRestore に到達する経路を 1 つに決めて書く。この経路を、BR49.3 の (9) と BR48.2 の両方から参照する | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/functional-design/rules.md > BR46.2 の手順 4〜6、BR46.6、BR29.2（U5） | 求めの確かめ中は、得意先が使えない（isActive が「いいえ」）が、メールアドレスはまだ残る。U5 の「使える得意先どうしで重ならない」が、使えない得意先を数えない形の制約なら、この間に同じメールアドレスで別の登録ができる。その後に「行わなかった」で resumeCustomer すると、メールアドレスが重なり、得意先を戻せない。止まった求めが 1 日近く続く間（BR47.3）は、起こり得る | resumeCustomer が重なりで失敗したときの扱いを決める。または、確かめ中の得意先のメールアドレスを、その間も新しい登録から断る（制約の対象に入れる）と、BR46.2 か BR46.4 に書く | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/functional-design/functional-spec.md > 入口の表（resumeStalledRequests）、画面と入口（S9「もう一度行う」） | S9 の「もう一度行う」は、担当者の操作で、K2 の identifyStaff が要る（BR46.1）。しかし resumeStalledRequests の入力は「なし」で、担当者を受け取らず、起動と 1 日 1 回の処理の入口と同じ形になっている。S9 の止まった行は customerId しか持たず、requestErasure が要る得意先の version もない。画面からどの入口を、どの入力で呼ぶかが決まっていない | 画面から呼ぶ入口を、actor と customerId を受け取る形で 1 つ決める（version は求めない）。resumeStalledRequests は起動と 1 日 1 回の専用とし、画面から呼べないと書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/functional-design/rules.md > BR50.1（追い付き）と「同じ日の自動のやり直しは行わない」 | 追い付きは、lastSucceededOn が今日でなければ、起動のたびに全段を行う。段が 1 つ失敗し続ける日（たとえば控えが作れない日）は、lastSucceededOn が更新されず、起動のたびにやり直しになる。「同じ日の自動のやり直しは行わない」と矛盾する | 追い付きの条件を「今日まだ一度も始めていない」（lastStartedAt の日）にするか、失敗した日の起動でのやり直しを許す、と決めて書く | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/functional-design/rules.md > BR45.1、BR50.1、「未決の問い」1、「決めたこと」D3 | AC9.2.1 と AC9.2.6 は、1 年と 1 日が過ぎた受注を開くと読めない、と書く。設計は、消すのを 1 日 1 回（2:00）の処理に任せ、読む画面では期限を判定しない。そのため、期限の日の翌日 0:00 から処理まで、最長で 26 時間ほど（PC が止まっていれば次の起動まで）読める。ADR-004 の「次の 1 日 1 回の処理まで」の範囲だが、AC の文言とは差がある。未決の問いに載っているが、受け入れの確かめ方（処理を行った後に確かめる）を書いていない | AC の確かめは「期限を過ぎた日に処理を行った後」と、テストの観点 1 に書く。事業責任者の確認を Code Generation の前に取ると書く | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/functional-design/rules.md > BR46.2（手順 1〜7）、BR46.1 | 得意先の版を確かめて changed-by-other で断ることは、BR46.1 と functional-spec.md の流れ 2 にだけあり、BR46.2 の手順には入っていない。どの手順の前に、何と比べるか（手順 1 の得意先を読んだ直後、順番待ちの後）が決まっていない。順番待ちの後で止まった求めを続けるとき（手順 2）は、版を比べない。 | BR46.2 に、版の確かめを手順 1 と 2 の間に入れる（続きのときは比べない）と書く | New |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/functional-design/rules.md > BR46.3 (2)、contract-summary.md の K8（listOrderNumbersOfCustomer） | BR46.3 (2) は、listOrderNumbersOfCustomer で全受注を知り、続けて anonymizeOrders に customerId を渡す。しかし返った番号は使われない（anonymizeOrders が前に消したものを含む番号を返し、それを K3 に渡す）。呼びが重複し、listOrderNumbersOfCustomer の使い道が説明にない | 呼びを anonymizeOrders だけにするか、listOrderNumbersOfCustomer の結果を何に使うか（件数の表示など）を書く | New |
| R-09 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/functional-design/traceability.json > coverage（AC9.2.4）、reverse | AC9.2.4（同じメールアドレスで新しく登録でき、過去の受注が履歴に出ない）の対応先が BR46.4 と BR46.5 で、BR46.5 は同時の求めの規則であり、AC と関係が薄い。BR51.2 や BR49.4 の対応も入っていない | AC9.2.4 の対応先を BR46.4（と、U5 の BR29.2 を前提とする注記）に絞る | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この段階に、検証の道具の指定はなく、実行していない） | 該当なし | 手で突き合わせた。AC9.2.1 から AC9.2.6 と FR16.2、FR17.1 から FR17.4 は、すべて BR45 から BR52 のどれかに結ばれている。押さえる順は、消去の取引（得意先、受注の注文番号の順）が U5 の BR35.2 と同じ向きで、確定、取り消し、結束、出荷が単品、商品、受注の順なので、循環も行き詰まりもない（消去と期限の消去は在庫の門を通らず、単品を押さえない）。suspendCustomer が確定の終わりを待つことは、U5 の BR31.2 手順 1（得意先の更新の押さえ）と合う。advanceOrderNumberTo に任意の入力 atLeast を足すことは、U5 の「入力なし」の呼び方を壊さない。操作の記録の orderNumber と customerId は、U6 と U7 が実際に入れており、K3 の anonymizeEntries で選べる。shippedOn と couldNotShipOn の使い方も、U7 と合う。 |

### Summary

要件と AC は、漏れなく規則に結ばれ、期限、求め、休止、控え、戻した後の消し直しの流れは、U5 から U7 の設計（ロック順、注文番号の連番、ログインの状態、shippedOn）と整合している。Major は 2 件で、K8 の区切りが契約にない点と、戻す途中の印の stage ごとの起動の動きが決まっていない点である。どちらも、規則を足せば実装できるため READY とするが、Code Generation の前に直すこと。
