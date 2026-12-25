## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR33.3 と BR33.1 | 止めているかの条件が「now が T 以上で、T + 15 分より前」です。`now` は試みを受け取ったときの時刻で、パスワードの確かめより前に取ります（今の `LoginController` も同じです）。同時にたくさん送ると、5 回目より先に届き、確かめが後で終わった試みは `now < T` になります。条件の下の境目で「止めていない」と判断され、見直し（BR33.1 の (4)）を通り抜けて、正しいパスワードならログインできます。「15 分の間に結果を出す試みは 5 回まで」が破れます。また、BR33.1 と W38 は「見直し」を順に行うと書いていますが、見直しと、数える、数を捨てるまでが 1 つの区切りであることは書いていません | 止めている条件を「数が 5 で、now が T + 15 分より前」にして、下の境目を外してください（または、順に見直す区切りの中で時刻を取り直すと決めてください）。「名前ごとに、見直し、結果を決める、数を増やすか捨てる、までを 1 つの区切りで行う」と書いてください。同時に届いた試みが 5 回目より前の時刻を持つ例を、決まりの例に足してください | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.7、BR34.2 | 30 分たった人の行が、本人の次の操作より前に消えると、次の操作は `expired` ではなく `notLoggedIn` になり、理由を示さずに S1 に移ります。AC5.1.5（次の操作で、時間が過ぎたことが示される）と FR5.5 に反します。起きる道は 3 つあります。(1) ほかのスタッフがログインして、BR34.7 の片付けが行を消す。(2) 2 つのタブが同じ終わる時刻に S1 へ移り、先の要求が行を消して、後のタブは理由のない S1 になる。(3) `GET /staff/login` は `checkSession` を呼ぶので（今の `LoginController.showLogin`）、S1 を開くだけで行が消える | 片付けの境目を、30 分より十分に長くする（たとえば 24 時間操作がない行だけを消す）か、時間切れを後から見分けられる形を決めてください。`expired` を返すときに行を消すかどうかと、S1 自身が `checkSession` を呼んで `expired` になったときに示すものも、決めてください | New |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.5、BR34.4 の「expiresAt に着いた」 | 画面が終わる時刻を数え直すのは「画面を開いたとき、一部の入れ替えの答えを受け取ったとき、ほかのタブが書き換えたとき」だけです。今の `app.js` には、画面を開き直さない要求がほかに 2 つあります。画面の入れ替え（`data-replaces-screen`。S4 の保存などで `main` だけを差し替える）と、写真の受け取りです。どちらも受け取る側では 30 分が延びますが、画面の時計は古いままです。早すぎる知らせが出て、古い時刻で S1 に移そうとします。また、終わる時刻に「どのアドレスに移すか」が決まっていません。まだ `active` のときに入り口を通るアドレスを開くと、だれもいない PC のログイン中の状態が 30 分延びます。`/staff/login` を開くと、理由が出ないか、受注一覧に戻ります | 数え直すきっかけに、画面の入れ替えと写真の受け取りを足し（スタッフ用の入り口を通るすべての答え）、`expiresAt` を答えのどこに置くか（`main` だけを差し替えても読める場所）を決めてください。終わる時刻に移すアドレスを決め、`active` でも延ばさず、30 分の理由が出ることを確かめられる形にしてください | New |
| R-04 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.4 の「expiresAt に着いたら S1 に移す」 | 今の `app.js` は、保存していない入力があるとき（S4、S5、S6）、`beforeunload` でブラウザーの「このサイトを離れますか」を出します。自動で S1 に移そうとすると、この確認で止まり、だれも押さなければ画面はそのまま残ります。「得意先の連絡先を、だれもいない画面に残さない」と「保存していない入力は残らない」が守れません。また、S2 から S6 には `showModal` で開く窓（消す確かめ、入荷した、保存していない入力）があり、知らせの窓がその上に出ることも決まっていません | 時間切れで移るとき（窓の「ログアウトする」を含む）は、離れる前の確認を出さないと決めてください。知らせの窓は、開いているほかの窓より前に出る開き方にすることと、閉じたあとの操作の場所を決めてください | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.5 の「ログアウトと S1 を開いたときは、保存場所の値を消す」 | 1 つのタブでログアウトしても、値が消えるだけで、ほかのタブの動きが決まっていません。ほかのタブは、受注の連絡先を示したまま、自分の終わる時刻まで残ります。値が消えた知らせを受けたときに、何をするかがありません | ログアウトをほかのタブに伝えて S1 に移すか、残ることを受け入れるかを決めて書いてください | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/functional-spec.md > 後のステージに引き継ぐこと | `expired` のときに預かった写真を捨てること（U3 の BR20.5）が、引き継ぎの 1 行だけで、決まりにありません。入り口（gateway）は、`staffui` の中だけの `PendingPhotos` を今は呼べません。`active` でないときにどの部品が何を片付けるか（行、クッキー、預かった写真）が、1 か所にまとまっていません。停止と再設定は、アプリを止めて行うので、メモリーの写真は残りません | `expired` のときに片付けるもの（行、クッキー、預かった写真）と、受け持つ部品を、BR34.2 に書いてください | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.2 の「notLoggedIn ならクッキーを消す」（W39 の 8） | クッキーが届いていない要求にも、消すクッキーを返すことになります。ログイン中の印は SameSite=Strict なので、ほかのサイトのリンクから `/staff/` を開くと印は届かず、`notLoggedIn` になります。その答えで、ログイン中の人の印が消えて、ログアウトさせられます | クッキーを消すのは、印が届いた要求だけにすると決めてください | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage functional-design` | pass: true、findings_count 0 | 受入条件と決まりの ID の対応に抜けはありません。AC5.1.5 の対応先（BR34.1、BR34.2）の中身には、上の BR34.7 との食い違いがあります |

### Summary

名前の有無を漏らさない文と数え方、記録に秘密を入れないこと、停止と再設定でのログイン中の状態の片付けは、筋が通っていて、今のコードと受け渡し CT9 にもつながります。ただし、同時の試みで 5 回の上限を抜けられる条件の書き方と、時間切れの画面側の 3 点（理由が出ない道、時計が延びを知らない要求、今の `app.js` の離れる前の確認で移れないこと）は、このまま作ると受入条件か守りが崩れるため、NOT-READY です。どれも決まりの書き足しと直しで済みます。失敗の数をアプリの中に持つことと、部品の一覧との違いは、文書に書かれているとおり、承認のときに人が確かめてください。
