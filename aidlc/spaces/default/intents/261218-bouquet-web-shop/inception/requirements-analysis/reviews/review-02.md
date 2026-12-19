## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-18T11:07:10Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR1.6 | 要約の確認で承認された決定は「受注や花束で使っている花材と、受注のある花束は消せない」です。FR1.6 は「花束の構成に使われている花材」と「受注のある花束」しか書いておらず、受注だけが使っている花材は消せることになります。花束の構成を直したあとは、古い受注の控え（FR1.7）にしか出てこない花材ができます。また、在庫や入荷予定が入っている花材を消すとどうなるかも、どこにも書いていません。取り消した受注が「受注のある」に数えられるかも不明です | FR1.6 に、受注の控えに入っている花材と、在庫か入荷予定が入っている花材も消せないと明記する。取り消した受注を数えるかどうかも決める。それぞれの消せない理由の示し方を受入条件に加える | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR4.4、FR4.15 | 受入条件も計算の例もありません。FR4.4（すでに数えたかの質問）と FR4.15（期限切れの内訳）は、日付の境目で結果が分かれる規則なので、QA は合否の値を決められません。FR4.15 は、期限切れの本数が見込みと廃棄予定のどちらにも二重に入らないことも書いていません | FR4.4 と FR4.15 に、日付と本数を入れた Given/When/Then を 1 つずつ加える。期限切れが廃棄予定とは別に数えられることを 1 文で書く | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR2.4、FR2.11 | 名前、住所、お届けメッセージには文字数の上限がありますが、電話番号とメールアドレスには、形式も上限もありません。「入力してください」以外の誤りの条件を、QA がテストにできません | 電話番号とメールアドレスの形式（許す文字と桁数など）と上限を決め、誤ったときの示し方を 1 つ加える | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > 前提 A-4、FR4.1 | A-4 は、スタッフが朝の出荷の前に在庫を数えると仮定しています。ところが承認済みの画面の下書き（S3）には、最後の入力が「12/18 17:30」の例があります。夕方に入力すると、その日の出庫が二重に引かれ、見込みが少なく出ます。画面や要件に、この誤りを防ぐ手段がありません | 前提 A-4 を依頼者に確かめる。必要なら、入力の画面に「その日の出荷の分を引く前の本数」と示す一文を要件に加える | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR1.1、FR4.8、NFR4 | 品質維持日数を直したとき、すでに入荷した分の「使える最後の日」が変わるのかが決まっていません。NFR4（同時の変更）は花材と花束だけを対象にしていて、在庫と入荷予定の保存で 2 人が同時に直す場合に、同じ扱いになるかが読み取れません | 品質維持日数を直したときの計算への影響（過去の入荷分にも新しい日数を使うか）を 1 文で決める。NFR4 の対象に、在庫と入荷予定の保存を含めるか明記する | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > NFR1、NFR9 | NFR1 の「表示する」は、計測の終点（画面の主な内容が見えたとき、など）が決まっていません。NFR9 の「全画面で WCAG 2.1 のレベル AA を満たす」は、自動の検査だけでは確かめきれません | NFR1 に計測の終点を決める。NFR9 は、自動検査で確かめる項目と、人が確かめる項目を分けて書く | Resolved (reviewer) |

> R-01 Reviewer note: FR1.6 が、花束の構成、受注の注文時の構成、在庫か入荷予定の 1 本以上のどれかに入る花材を消せないと明記した。取り消した受注も数える。受入条件が 4 つあり、理由の示し方も書いてある

> R-02 Reviewer note: FR4.4 と FR4.15 に、日付と本数の受入条件が加わった。「まだ数えていない」は 12/19 に 40 本、「もう数えた」は 20 本、期限切れは 8 本で、廃棄になる日が今日のときは廃棄予定 8 本になる。計算し直して一致を確かめた。期限切れを廃棄予定と見込みに入れないことも FR4.15 に書いてある

> R-03 Reviewer note: FR2.12 が電話番号（半角の数字とハイフン、数字 10 桁か 11 桁）とメールアドレス（形式、254 文字まで）を定め、誤ったときの示し方も決めた。受入条件の桁数の例も合っている

> R-04 Reviewer note: FR4.18 が入力欄のそばに常に注意書きを示し、FR4.1 が「引く前の数」と定めた。A-4 は依頼者に確かめる前提として残っており、問題ない

> R-05 Reviewer note: FR1.8 が、品質維持日数を直すと入荷済みの分も新しい日数で計算し直すと決め、受入条件（12/22 から 12/21）がある。NFR4 の対象に、在庫と入荷予定が入った

> R-06 Reviewer note: NFR1 に計測の終点と合否（20 回中 19 回）が加わった。NFR9 は、自動の検査と人の確認に分かれた

### Summary

前回の指摘 6 件はすべて直っていて、新しい指摘はありません。計算の例 1 から 3 と、受入条件の数字（届け日の範囲、電話番号の桁数、入荷した、期限切れ）を計算し直して確かめ、すべて合っていました。traceability.json の ID は requirements.md と一致しています。エンジニアリングは、要件について聞き返さずに着手できます。
