## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T07:39:56Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/contract-design/contract-summary.md > K2 identifyCustomer, K9 suspendCustomer / Customer | components.md では Ordering が注文の確定時に「使える得意先か」を Accounts で確かめ、PrivacyProtection は「得意先を使えない状態にしてから」出荷前の受注を確かめる。しかし K2 に得意先の ID から使えるかを返す呼び出しがなく（getCustomerNames は name と isAnonymized だけ）、identifyCustomer の refusals にも account-stopped がない（identifyStaff にはある）。suspendCustomer の rule にもログイン中の状態を終えるとは書かれておらず、終えるのは anonymizeCustomer だけである。このため、停止した直後でも、すでにログインしている得意先が注文を確定でき、出荷前の受注の有無を確かめた後に新しい受注が入る余地が残る。個人情報の消去が受注を取りこぼす経路になる。 | K2 に、得意先の ID で使えるかを同じまとまりの中で確かめる呼び出しを足し、注文の確定がそれを呼ぶと書く。identifyCustomer に account-stopped を足す。suspendCustomer が以後の identifyCustomer を断る（またはログインの状態を終える）ことと、resumeCustomer で戻ることを rule に明記する。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/contract-design/contract-summary.md > K8 searchOrders、Order | U7 の受け入れ条件を、宣言された呼び出しと項目だけでは満たせない。(1) searchOrders の shipDate と status は完全一致だけで、期間を指定できない。FR16.1 の「出荷日を過ぎても出荷も出荷できずも記録されていない受注」（status が受付済みか結束済み、かつ出荷日が今日より前）を引けない。(2) AC7.4.3 の「月ごとの件数」で、出荷できずにした日（月）を持つ項目が Order にない（shippedOn は出荷済み用だけ）。(3) AC7.1.1 は商品ごとの作る数と単品の合計を示すが、Page の items は any で、materials を含むかが決まっていない。U7 は K8 に呼び出しを足していないため、K8 の持ち主である U5 が作る範囲に入らず、作り手がいない。 | K8 の searchOrders に出荷日の期間と状態の複数指定を足す。出荷できずにした日を Order に足すか（例: statusChangedOn）、月ごとの件数を返す呼び出しを U7 の added_by として足す。searchOrders の items の形（materials を含む）を決める。あわせて、K10 の「出荷の記録がない受注」の読み方を書く。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/contract-design/contract-summary.md > K1 末尾の version の決まり、K4 getItems / getProducts | 「変える対象を読む呼び出しは version を返す」とあるが、K4 の getItems と getProducts の出力に version も、使われたかを示す isUsed もない。Catalog の持ち主 U1・U2 の中だけで使うなら支障はないが、決まりの書き方と食い違う。 | getItems と getProducts は読み取り専用で version を返さないと書くか、返す項目に version を足す。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/contract-design/contract-summary.md > K5 rules（単品コードの順に押さえる）、K8 | 同じ単品への処理を順番にする決まりは「いくつもの単品を変えるときは単品コードの順」とあるが、AC7.2.2 の商品ごとにまとめた結束（複数の受注、複数の単品を 1 つの処理で変える）では、まとまり全体で単品コードの順にそろえるのか、受注ごとにそろえるのかが読めない。後者だと並行する 2 つの結束や、結束と確定がたがいに待ち合って止まる恐れがある。未決の K5 の項目に似るが、それは待つ時間の上限だけを指す。 | まとめた処理の中では、全部の受注の単品を通して単品コードの順に押さえると K5 に書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この段階に検証ツールの指定はなかった） | 未実行 | 取り決めと components.md、unit-of-work.md の突き合わせを、読んで確かめた。呼び出しの向きは、確認した範囲では components.md の一方向に反しない。 |

### Summary

取り決めは、components.md の一方向の依存、部品の持つ情報、NFR7 と NFR8 の扱いとよく合い、K1 から K11 は実装を始められる水準にある。承認の前に見てほしいのは 2 点である。得意先の停止が注文の確定と消去の確かめに効く形になっていないこと、そして U7 が必要とする受注の検索と出荷できずの日付が K8 にないことで、どちらも承認後に取り決めへ足す形で直せる。
