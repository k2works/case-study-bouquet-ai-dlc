## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T06:48:26Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component PrivacyProtection behaviour と Accounts behaviour | 控えから戻した後に「終わるまで得意先も担当者も使えないようにする」とあるが、その使えない状態を持つ部品がない。Accounts のふるまいには、利用者ごとの停止と担当者の停止しかなく、全員を一斉に止める状態も、解除する決まりもない。PrivacyProtection は Accounts を「得意先を使えない状態にする」ためにしか呼ばない。戻した直後の再処理を、誰がいつ始めるのかも書かれていない（定時の起動は 1 日 1 回で、戻した時刻とは関係がない）。このままだと、再処理の前に得意先と担当者がログインでき、消したはずの個人情報が読める（FR17.4、NFR9）。 | Accounts に、保守中の状態（全員のログインを拒み、解除できる）を持たせ、その開始と解除を PrivacyProtection が行うと決める。戻した後の再処理を始める入口（戻す手順から呼ぶ）を PrivacyProtection の責務に加え、戻した後の流れを「主な流れ」の表に足す。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component PrivacyProtection external_dependencies、decisions.md > ADR-004 | 得意先の求めの流れは、Accounts の停止、Ordering の確認と巻き戻し、3 つの部品への指示、求めの記録を 1 つにまとめて行う必要がある。ところが ADR-004 と External Dependencies の表で業務データの保管場所を共有するのは 6 つの部品で、PrivacyProtection は含まれない。求めの記録は「控えとは別の保管場所」に置くため、業務データの変更と同じまとまりで確定できない。途中で止まったとき、求めだけが残って個人情報が消えていない状態、または逆の状態になり、その後に再実行する決まり（どの状態から再開するか、completedAt を何で判断するか）が書かれていない。 | PrivacyProtection がまとまりの始まりと終わりを受け持つことを ADR-004 に足す。求めの記録を先に残してから実行し、completedAt が空の求めを再実行して終わらせる、という順番と再開の決まりを部品の動作に書く。同じ手順が、戻した後の再処理にも使えることを示す。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component Accounts behaviour | 得意先のメールアドレスの重なりを拒む決まり（FR2 の受け入れ条件）と、個人を特定できない形にした後のメールアドレスが重ならない決まりを、どの部品も持たない。Catalog の単品コードの重なりの決まりだけが書かれている。FR17.2 の「同じメールアドレスで新しく登録できる」も、この決まりに依存する。 | Accounts のふるまいに、メールアドレスの重なりの拒否と、消した後の値が重ならないこと、消した得意先のメールアドレスを再利用できることを足す。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component OperationLog behaviour、PrivacyProtection behaviour | 保存期間による消去で、操作の記録のどの行を対象にするかの選び方が決まっていない。OperationEntry が持つのは customerId と targetId だけで、受注番号に結び付く記録（届け日の変更、結束など）は、受注番号を渡されない限り選べない。PrivacyProtection が Ordering から対象の受注番号の一覧を受け取り、OperationLog に渡すのかが書かれていない。 | PrivacyProtection が対象の受注番号の一覧を Ordering から受け取って OperationLog に渡す、または OperationLog が targetId で選ぶ、のどちらかに決めて、呼び出しの内容を書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component Ordering behaviour と PrivacyProtection behaviour | 個人情報の期限は、出荷済み、取り消し、出荷できずの受注にだけ決められている。出荷日を過ぎても受付済みや結束済みのまま残った受注は、どの規則にも当たらず、届け先の個人情報が消えない。また、出荷できず、取り消し、出荷日超過のときに使用予定を外すのか、読み飛ばすだけで残すのかが書かれていない（残すと、ADR-001 の「受付済みの受注と使用予定が一致する」確認に合わなくなる）。 | 状態が終わらない受注の扱い（期限の起点、または人が処理するまで残すこと）を決めて書く。使用予定は、受付済みでなくなる状態の移りで必ず外すことを Ordering の動作に書く。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component Ordering behaviour（結束） | 結束を商品ごとにまとめて行うとき（FR8.2）、1 件ずつ確定するのか、全件を 1 つの処理にするのかが決まっていない。途中の 1 件で材料が足りないと、それまでの分がどうなるかが、NFR7（途中で失敗したら何も変わらない）に対して定まらない。 | まとめて結束するときの単位（受注 1 件ごとの処理にして結果を一覧で返す、など）を決めて書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability --stage domain-design | PASS: gaps 0, orphans 0, invalid entries 0 | 要件と物語への対応に欠けはない。 |
| 呼び出しの向きの確認（components.md の depends_on を手で追跡） | 循環なし | OperationLog を最下層、Web の 2 部品を最上層とする一方向の構造になっている。「使われた印」の知らせ（ADR-006）も Catalog へ向く書き込みで、循環にならない。 |

### Summary

部品の分け方と呼び出しの向きは健全で、注文の確定、届け日の変更、入荷、結束は、1 つの処理にまとめる前提で矛盾なくたどれる。気になるのは、控えから戻した後の使えない状態と再処理の持ち主がいないこと、PrivacyProtection のまとまりと別の保管場所の関係が決まっていないことの 2 点で、どちらも個人情報の保護に直結するため、承認の前に判断してほしい。
