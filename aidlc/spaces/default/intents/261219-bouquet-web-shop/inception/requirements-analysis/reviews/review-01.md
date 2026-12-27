## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-19T03:42:26Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR5.6、FR6.1、FR11.1、FR4.8 | 予定日を過ぎた発注は状態が「未入荷」になるが、入荷の記録（FR6.1）は「入荷待ち」の発注だけを選べ、入荷日の変更（FR11.1）も入荷待ちだけが対象である。そのため、遅れて届いた入荷を記録する道がなく、在庫予定にも反映できない。FR5.7 の取り消しも「入荷の前」だけで、未入荷の発注の扱いが決まっていない。 | 未入荷の発注に対して、遅れて届いたときの入荷の記録、入荷予定日の付け直し、取り消しの可否を定める。FR6.1、FR11.1、FR5.7 の対象状態を直し、FR4.8 に受け入れ条件（未入荷の表示、後日の入荷の記録で在庫に加わる）を足す。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR4.5、FR3.7、FR8.5 | 使用予定から外す受注は「取り消し」「出荷済み」「結束済み」だけで、「出荷できず」が書かれていない。また、出荷日を過ぎても結束も「出荷できず」も記録されていない受注（FR16.1 で知らせる対象）が、過去の日の使用予定に残り続けるかが決まっていない。放置すると、過去の日の材料を使い続けたことになり、在庫予定と不足の判定（FR3.4、FR7.3）がずれる。 | 「出荷できず」と、出荷日を過ぎた未処理の受注を、使用予定と余りの計算でどう扱うかを FR4.5 に明記する。受け入れ条件を 1 つ足す（出荷できずにした受注の材料が、その後の在庫予定にどう戻るか、または戻らないか）。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR3.4 の判定、FR3.8、FR16.1、意図の整理（目標 2） | 「材料不足で出荷できない受注を 0 件にする」という目標が、「今日発注すれば間に合う」という前提で受注を受けることに頼っている。ところが、「いつまでに発注しないと間に合わなくなるか」を知らせる要件がない。FR3.8 と FR16.1 は不足があることを示すだけで、発注の最終日、期限を過ぎて回復できない不足を区別しない。仕入担当が気づくのが遅れると、受けた受注が出荷できなくなり、目標を直接外す。 | 不足ごとに、発注を始められる最終日（不足の日 − 発注リードタイム）と、すでに過ぎて間に合わない不足を、在庫予定と今日の作業で区別して示す要件を足す。合否を決められる受け入れ条件（最終日の当日と翌日の表示）も書く。 | New |
| R-04 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR1.4 | 「停止」にした単品、商品、仕入先の扱いが、受け入れ条件もなく曖昧である。たとえば、(1) 在庫や受付済みの受注、未入荷の発注が残っている単品を停止できるか、(2) 停止した単品を構成に含む有効な商品はどうなるか、(3) 停止した商品の受付済みの受注は出荷できるか、(4) 停止した仕入先の単品を発注できるか、が書かれていない。 | 停止の前に確かめる条件と、停止後に残る受注、発注、在庫、構成の扱いを定める。受け入れ条件を 1〜2 つ足す。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/requirements-analysis/requirements.md > 意図の整理の目標表 | 目標を支える要件の列が、`scope-document.md` の対応と合っていない。廃棄率の行に、B14 に当たる FR14 がない。材料不足 0 件の行に、B6、B11、B12 に当たる FR6、FR11、FR12 がない。 | 範囲の文書と同じ対応にそろえるか、外した理由を書く。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR13.2、意図の整理（目標 1） | 稼働時に登録した手元の在庫は入荷本数に含めないが、その廃棄は廃棄本数に入るかが書かれていない。入る場合は、最初の期間の廃棄率が実態より高く出る。また、目標は「稼働前 1 か月の記録」を基準に見直すとあるが、稼働前の記録は取り込まない（C14）ため、基準をどこから得るかが決まっていない。 | 手元の在庫の廃棄を集計から除くか含めるかを決める。基準の廃棄率を、誰が、どの記録から、いつ決めるかを「決めていないこと」に書く。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/requirements-analysis/requirements.md > NFR1、NFR9 | NFR1 は基準の PC を設計で決めるとしており、この時点では合否を判定できない。NFR9 は、データの控えをどれだけ新しく保つか（どの時点まで戻せるか）、戻すのにかける時間の目安がない。 | NFR1 は、設計で決める期限と決める人を書く。NFR9 は、控えを取る間隔と、戻すのに許す時間の仮の値を置く。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR17、NFR9 | 個人を特定できない形にした後も、データの控えには元の個人情報が残る。控えから戻すと、消したはずの個人情報が復活する。また、得意先の登録情報を同じ形にした後の、ログインの可否、同じメールアドレスでの再登録の可否が決まっていない。 | 控えの保管期間と、戻した後に匿名化をやり直すことを定める。登録情報を匿名化した後のログインと再登録の扱いを FR17.2 に書く。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR2.4、FR2.6、FR3.2 | 最初の管理者をどう作るか、社内の担当者がパスワードを忘れたときの扱い、パスワードの条件（長さなど）、FR2.6 の失敗回数制限が社内の入口にも適用されるかが決まっていない。お届けメッセージ、住所、氏名の最大の長さや使える文字も決まっていない。 | 最初の管理者の作り方と、担当者のパスワード再発行、パスワードの条件、入力項目の最大の長さを決める。FR2.6 の適用範囲を明記する。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/requirements-analysis/requirements.md > FR2.1、制約の表 | 原文⑩は、ID の登録のときにクレジットカード情報を入れるとしているが、要件はカード情報を受け取らないとしている（C20）。これは原文からの大きな変更だが、他の補足と違い、「補足」の印がなく、原文との差が見えない。FR16、FR17、FR2.5、FR6.3 は Must だが、範囲の文書に B 番号がなく、ゲートでは範囲への追加として見える形になっていない。 | 原文⑩との差を、理由とともに明記する。範囲の文書に番号がない Must の要件は、一覧にして追加の範囲として確認を受ける。 | New |

### Summary

要件は、原文の在庫予定表との数値の一致、判定の例、補足の出どころの印がよく整っており、`traceability.json` の ID も本文と一致している。一方、未入荷の発注の行き場がないこと、出荷できずと過ぎた受注の使用予定の扱いがないこと、発注の期限を知らせる要件がなく目標の 0 件が守れないこと、停止の扱いがないことの 4 点は、実装で聞き返しが必ず出る欠落であり、承認の前に直したほうがよい。
