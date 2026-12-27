## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T06:57:24Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component PrivacyProtection behaviour と Accounts behaviour | 控えから戻した後に「終わるまで得意先も担当者も使えないようにする」とあるが、その使えない状態を持つ部品がない。Accounts のふるまいには、利用者ごとの停止と担当者の停止しかなく、全員を一斉に止める状態も、解除する決まりもない。PrivacyProtection は Accounts を「得意先を使えない状態にする」ためにしか呼ばない。戻した直後の再処理を、誰がいつ始めるのかも書かれていない（定時の起動は 1 日 1 回で、戻した時刻とは関係がない）。このままだと、再処理の前に得意先と担当者がログインでき、消したはずの個人情報が読める（FR17.4、NFR9）。 | Accounts に、保守中の状態（全員のログインを拒み、解除できる）を持たせ、その開始と解除を PrivacyProtection が行うと決める。戻した後の再処理を始める入口（戻す手順から呼ぶ）を PrivacyProtection の責務に加え、戻した後の流れを「主な流れ」の表に足す。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component PrivacyProtection external_dependencies、decisions.md > ADR-004 | 得意先の求めの流れは、Accounts の停止、Ordering の確認と巻き戻し、3 つの部品への指示、求めの記録を 1 つにまとめて行う必要がある。ところが ADR-004 と External Dependencies の表で業務データの保管場所を共有するのは 6 つの部品で、PrivacyProtection は含まれない。求めの記録は「控えとは別の保管場所」に置くため、業務データの変更と同じまとまりで確定できない。途中で止まったとき、求めだけが残って個人情報が消えていない状態、または逆の状態になり、その後に再実行する決まり（どの状態から再開するか、completedAt を何で判断するか）が書かれていない。 | PrivacyProtection がまとまりの始まりと終わりを受け持つことを ADR-004 に足す。求めの記録を先に残してから実行し、completedAt が空の求めを再実行して終わらせる、という順番と再開の決まりを部品の動作に書く。同じ手順が、戻した後の再処理にも使えることを示す。 | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component Accounts behaviour | 得意先のメールアドレスの重なりを拒む決まり（FR2 の受け入れ条件）と、個人を特定できない形にした後のメールアドレスが重ならない決まりを、どの部品も持たない。Catalog の単品コードの重なりの決まりだけが書かれている。FR17.2 の「同じメールアドレスで新しく登録できる」も、この決まりに依存する。 | Accounts のふるまいに、メールアドレスの重なりの拒否と、消した後の値が重ならないこと、消した得意先のメールアドレスを再利用できることを足す。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component OperationLog behaviour、PrivacyProtection behaviour | 保存期間による消去で、操作の記録のどの行を対象にするかの選び方が決まっていない。OperationEntry が持つのは customerId と targetId だけで、受注番号に結び付く記録（届け日の変更、結束など）は、受注番号を渡されない限り選べない。PrivacyProtection が Ordering から対象の受注番号の一覧を受け取り、OperationLog に渡すのかが書かれていない。 | PrivacyProtection が対象の受注番号の一覧を Ordering から受け取って OperationLog に渡す、または OperationLog が targetId で選ぶ、のどちらかに決めて、呼び出しの内容を書く。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component Ordering behaviour と PrivacyProtection behaviour | 個人情報の期限は、出荷済み、取り消し、出荷できずの受注にだけ決められている。出荷日を過ぎても受付済みや結束済みのまま残った受注は、どの規則にも当たらず、届け先の個人情報が消えない。また、出荷できず、取り消し、出荷日超過のときに使用予定を外すのか、読み飛ばすだけで残すのかが書かれていない（残すと、ADR-001 の「受付済みの受注と使用予定が一致する」確認に合わなくなる）。 | 状態が終わらない受注の扱い（期限の起点、または人が処理するまで残すこと）を決めて書く。使用予定は、受付済みでなくなる状態の移りで必ず外すことを Ordering の動作に書く。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component Ordering behaviour（結束） | 結束を商品ごとにまとめて行うとき（FR8.2）、1 件ずつ確定するのか、全件を 1 つの処理にするのかが決まっていない。途中の 1 件で材料が足りないと、それまでの分がどうなるかが、NFR7（途中で失敗したら何も変わらない）に対して定まらない。 | まとめて結束するときの単位（受注 1 件ごとの処理にして結果を一覧で返す、など）を決めて書く。 | Resolved (reviewer) |
| R-07 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component Accounts behaviour（得意先の番号は、控えから戻した後も使い回さない）、component PrivacyProtection external_dependencies（控えとは別の保管場所） | 「戻した後も番号を使い回さない」と書かれているが、番号を決める仕組みがどこにあるかが書かれていない。番号の採番を Accounts の保管場所（控えに入る側）で行うなら、戻した時点で採番が控えの時点まで戻る。控えの後、戻す前に登録して消す求めを出した得意先 N の求めは、控えとは別の場所に「実行する」または「完了」で残る。戻した後に新しく登録した人が番号 N を受け取ると、戻した後の再処理が、その別の人の登録情報と受注と操作の記録を消してしまう。これは、この仕組みが防ぐと言っている事故そのものである（FR17.4、FR2.3）。 | 得意先の番号の採番を、控えとは別の保管場所（求めの記録と同じ場所）に置く、または、その場所に採番の最大値を残して、戻した後の採番がそれを下回らないようにすると決める。決めた方法を Accounts の動作と External Dependencies に書き、戻した後に新規登録した得意先が、控えの外に残る求めの対象にならない確認を設計の決まりに加える。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component PrivacyProtection behaviour（控えから戻したとき） | 戻した後の再処理が対象にするのは、期限を過ぎた分と、「実行する」と「完了」の求めだけである。「確かめ中」の求めは含まれない。控えが求めより前の時点のものなら、その得意先は戻した直後から使える状態で、休止が終わった後、次の 1 日 1 回の処理でやり直されるまでログインでき、登録情報を読める。また、控えとは別の保管場所の求めの記録は、いつまで残すか決まっていない。控えが 30 日で消えるのに、得意先の番号と日付が無期限に残る。 | 戻した後の再処理に「確かめ中」の求めも含めるか、含めないなら休止を終える条件に「確かめ中が 0 件」を加える。求めの記録は、最後の控えより古くなった完了分を消せる期限を決めて書く。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/domain-design/components.md > component Accounts behaviour（休止中）、component PrivacyProtection behaviour（途中で失敗したら、休止のままにして失敗を知らせる） | 再処理が失敗して休止のままになったとき、誰がどの入口から再試行するかが書かれていない。休止中は担当者もすべて拒まれるため、StaffWeb からは何もできない。戻す手順の入口を呼び直すことが唯一の方法になるが、それが許されること、何度呼び直してもよいことは、「何度指示しても結果は変わらない」から読み取るしかない。 | 失敗後は、戻す手順が同じ入口を呼び直すことで再試行する、と PrivacyProtection の動作と「控えから戻した後」の流れに 1 行で書く。 | New |

> R-01 Reviewer note: Accounts に ServiceState（休止中）が加わり、始めと終わりは PrivacyProtection だけに許されている。「控えから戻した後」の流れが主な流れの表にあり、専用の入口と、失敗時は休止のままにする決まりも書かれている。

> R-02 Reviewer note: ADR-004 に、PrivacyProtection がまとまりの境目を受け持つこと、「求めを残す → 確かめる → 実行すると決める → 消す → 完了」の順、止まった求めを進み具合からやり直すことが書かれた。戻した後も同じ処理を使うと示されている。

> R-03 Reviewer note: Accounts のふるまいに、メールアドレスの重なりの拒否と、個人を特定できない形にした後は同じアドレスで再登録できることが書かれた。

> R-04 Reviewer note: OperationEntry が orderNumber と customerId を必ず持ち、消す対象を受注番号の一覧か得意先の番号で選ぶと決まった。受注番号は Ordering が返す。

> R-05 Reviewer note: 受付済みや結束済みのまま残った受注は届け日から 1 年と決まり、FR17.1 とそろっている。使用予定は結束済み、取り消し、出荷できずに移るときに同じ処理で消すことも書かれた。

> R-06 Reviewer note: 商品ごとの結束と出荷は、選んだ受注の全部を 1 つのまとまりとし、1 件でも失敗したら全部を元に戻すと決まった（Ordering と ADR-004）。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability --stage domain-design | pass: true、gaps 0、orphans 0、invalid 0 | 上流の要件と物語への対応は、構造の上で欠けていない。 |

### Summary

前回の 6 件はすべて直っており、休止の状態、求めの順番とやり直し、再処理の入口が部品の動作に書かれている。残る大きな懸念は 1 件で、戻した後に採番が巻き戻ると、控えの外に残した求めが別の人の情報を消すおそれがある点である。これは採番の置き場所を 1 つ決めれば足りるため、Critical ではなく、承認の前に判断してほしい。
