## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-18T11:02:10Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR1.6 | 要約の確認で承認された決定は「受注や花束で使っている花材と、受注のある花束は消せない」です。FR1.6 は「花束の構成に使われている花材」と「受注のある花束」しか書いておらず、受注だけが使っている花材は消せることになります。花束の構成を直したあとは、古い受注の控え（FR1.7）にしか出てこない花材ができます。また、在庫や入荷予定が入っている花材を消すとどうなるかも、どこにも書いていません。取り消した受注が「受注のある」に数えられるかも不明です | FR1.6 に、受注の控えに入っている花材と、在庫か入荷予定が入っている花材も消せないと明記する。取り消した受注を数えるかどうかも決める。それぞれの消せない理由の示し方を受入条件に加える | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR4.4、FR4.15 | 受入条件も計算の例もありません。FR4.4（すでに数えたかの質問）と FR4.15（期限切れの内訳）は、日付の境目で結果が分かれる規則なので、QA は合否の値を決められません。FR4.15 は、期限切れの本数が見込みと廃棄予定のどちらにも二重に入らないことも書いていません | FR4.4 と FR4.15 に、日付と本数を入れた Given/When/Then を 1 つずつ加える。期限切れが廃棄予定とは別に数えられることを 1 文で書く | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR2.4、FR2.11 | 名前、住所、お届けメッセージには文字数の上限がありますが、電話番号とメールアドレスには、形式も上限もありません。「入力してください」以外の誤りの条件を、QA がテストにできません | 電話番号とメールアドレスの形式（許す文字と桁数など）と上限を決め、誤ったときの示し方を 1 つ加える | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > 前提 A-4、FR4.1 | A-4 は、スタッフが朝の出荷の前に在庫を数えると仮定しています。ところが承認済みの画面の下書き（S3）には、最後の入力が「12/18 17:30」の例があります。夕方に入力すると、その日の出庫が二重に引かれ、見込みが少なく出ます。画面や要件に、この誤りを防ぐ手段がありません | 前提 A-4 を依頼者に確かめる。必要なら、入力の画面に「その日の出荷の分を引く前の本数」と示す一文を要件に加える | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR1.1、FR4.8、NFR4 | 品質維持日数を直したとき、すでに入荷した分の「使える最後の日」が変わるのかが決まっていません。NFR4（同時の変更）は花材と花束だけを対象にしていて、在庫と入荷予定の保存で 2 人が同時に直す場合に、同じ扱いになるかが読み取れません | 品質維持日数を直したときの計算への影響（過去の入荷分にも新しい日数を使うか）を 1 文で決める。NFR4 の対象に、在庫と入荷予定の保存を含めるか明記する | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/requirements-analysis/requirements.md > NFR1、NFR9 | NFR1 の「表示する」は、計測の終点（画面の主な内容が見えたとき、など）が決まっていません。NFR9 の「全画面で WCAG 2.1 のレベル AA を満たす」は、自動の検査だけでは確かめきれません | NFR1 に計測の終点を決める。NFR9 は、自動検査で確かめる項目と、人が確かめる項目を分けて書く | New |

### Summary

計算の例 1 から例 3 とその受入条件は、自分で 1 日ずつ計算し直して、すべて表と一致することを確かめました（例 1 の 12/23 の廃棄 10 本、例 2 の「不足 1」「不足 4」と 12/22 の 6 本、例 3 の 12/22 の廃棄 25 本と、12/19 に 15 本を「入荷した」にしたときの 45 本）。届け日の範囲（12/19 注文なら 12/22 から翌年 1/18）も合っています。traceability.json の ID は、本文の FR と NFR に過不足なく一致し、出典の `Q`、`BR-`、`C-` の番号も、元の文書と一致しました。技術者が着手できる状態です。残る Major は、消せる花材の範囲を FR1.6 で承認済みの決定に合わせる 1 件だけで、回避策もあるため、READY です。
