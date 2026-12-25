## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR33.3 と BR33.1 | 止めているかの条件が「now が T 以上で、T + 15 分より前」です。`now` は試みを受け取ったときの時刻で、パスワードの確かめより前に取ります（今の `LoginController` も同じです）。同時にたくさん送ると、5 回目より先に届き、確かめが後で終わった試みは `now < T` になります。条件の下の境目で「止めていない」と判断され、見直し（BR33.1 の (4)）を通り抜けて、正しいパスワードならログインできます。「15 分の間に結果を出す試みは 5 回まで」が破れます。また、BR33.1 と W38 は「見直し」を順に行うと書いていますが、見直しと、数える、数を捨てるまでが 1 つの区切りであることは書いていません | 止めている条件を「数が 5 で、now が T + 15 分より前」にして、下の境目を外してください（または、順に見直す区切りの中で時刻を取り直すと決めてください）。「名前ごとに、見直し、結果を決める、数を増やすか捨てる、までを 1 つの区切りで行う」と書いてください。同時に届いた試みが 5 回目より前の時刻を持つ例を、決まりの例に足してください | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.7、BR34.2 | 30 分たった人の行が、本人の次の操作より前に消えると、次の操作は `expired` ではなく `notLoggedIn` になり、理由を示さずに S1 に移ります。AC5.1.5（次の操作で、時間が過ぎたことが示される）と FR5.5 に反します。起きる道は 3 つあります。(1) ほかのスタッフがログインして、BR34.7 の片付けが行を消す。(2) 2 つのタブが同じ終わる時刻に S1 へ移り、先の要求が行を消して、後のタブは理由のない S1 になる。(3) `GET /staff/login` は `checkSession` を呼ぶので（今の `LoginController.showLogin`）、S1 を開くだけで行が消える | 片付けの境目を、30 分より十分に長くする（たとえば 24 時間操作がない行だけを消す）か、時間切れを後から見分けられる形を決めてください。`expired` を返すときに行を消すかどうかと、S1 自身が `checkSession` を呼んで `expired` になったときに示すものも、決めてください | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.5、BR34.4 の「expiresAt に着いた」 | 画面が終わる時刻を数え直すのは「画面を開いたとき、一部の入れ替えの答えを受け取ったとき、ほかのタブが書き換えたとき」だけです。今の `app.js` には、画面を開き直さない要求がほかに 2 つあります。画面の入れ替え（`data-replaces-screen`。S4 の保存などで `main` だけを差し替える）と、写真の受け取りです。どちらも受け取る側では 30 分が延びますが、画面の時計は古いままです。早すぎる知らせが出て、古い時刻で S1 に移そうとします。また、終わる時刻に「どのアドレスに移すか」が決まっていません。まだ `active` のときに入り口を通るアドレスを開くと、だれもいない PC のログイン中の状態が 30 分延びます。`/staff/login` を開くと、理由が出ないか、受注一覧に戻ります | 数え直すきっかけに、画面の入れ替えと写真の受け取りを足し（スタッフ用の入り口を通るすべての答え）、`expiresAt` を答えのどこに置くか（`main` だけを差し替えても読める場所）を決めてください。終わる時刻に移すアドレスを決め、`active` でも延ばさず、30 分の理由が出ることを確かめられる形にしてください | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.4 の「expiresAt に着いたら S1 に移す」 | 今の `app.js` は、保存していない入力があるとき（S4、S5、S6）、`beforeunload` でブラウザーの「このサイトを離れますか」を出します。自動で S1 に移そうとすると、この確認で止まり、だれも押さなければ画面はそのまま残ります。「得意先の連絡先を、だれもいない画面に残さない」と「保存していない入力は残らない」が守れません。また、S2 から S6 には `showModal` で開く窓（消す確かめ、入荷した、保存していない入力）があり、知らせの窓がその上に出ることも決まっていません | 時間切れで移るとき（窓の「ログアウトする」を含む）は、離れる前の確認を出さないと決めてください。知らせの窓は、開いているほかの窓より前に出る開き方にすることと、閉じたあとの操作の場所を決めてください | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.5 の「ログアウトと S1 を開いたときは、保存場所の値を消す」 | 1 つのタブでログアウトしても、値が消えるだけで、ほかのタブの動きが決まっていません。ほかのタブは、受注の連絡先を示したまま、自分の終わる時刻まで残ります。値が消えた知らせを受けたときに、何をするかがありません | ログアウトをほかのタブに伝えて S1 に移すか、残ることを受け入れるかを決めて書いてください | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/functional-spec.md > 後のステージに引き継ぐこと | `expired` のときに預かった写真を捨てること（U3 の BR20.5）が、引き継ぎの 1 行だけで、決まりにありません。入り口（gateway）は、`staffui` の中だけの `PendingPhotos` を今は呼べません。`active` でないときにどの部品が何を片付けるか（行、クッキー、預かった写真）が、1 か所にまとまっていません。停止と再設定は、アプリを止めて行うので、メモリーの写真は残りません | `expired` のときに片付けるもの（行、クッキー、預かった写真）と、受け持つ部品を、BR34.2 に書いてください | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.2 の「notLoggedIn ならクッキーを消す」（W39 の 8） | クッキーが届いていない要求にも、消すクッキーを返すことになります。ログイン中の印は SameSite=Strict なので、ほかのサイトのリンクから `/staff/` を開くと印は届かず、`notLoggedIn` になります。その答えで、ログイン中の人の印が消えて、ログアウトさせられます | クッキーを消すのは、印が届いた要求だけにすると決めてください | Resolved (reviewer) |
| R-08 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.8（`/staff/login?reason=expired` の GET でログイン中の状態を終わらせる） | 届いた印の状態を、時間が過ぎたかを確かめずに終わらせます。このアドレスは履歴に残ります。時間切れのあと、この S1 からログインして受注一覧に移り、「戻る」を押すと（答えは `no-store` なので読み直されます）、新しい印でこの GET が届き、ログインしたばかりの状態が終わって「30 分操作がなかった」と出ます。お気に入り、アドレス欄の補完、読み直しでも同じです。ブラウザーの保存場所が使えずタブごとに数えるときは、使っていないタブの時計が、ほかのタブで使っている状態を終わらせます | この GET が終わらせるのは、受け取る側で 30 分が過ぎている状態（または終わりに近い状態）だけにして、`active` なら延ばさずに何も変えない形を決めてください（`lastOperatedAt` を進めない確かめを使えます。画面の時計は受け取る側より早くならないので、本当に放置された状態は 30 分が過ぎています）。`active` のときに何を示すか（受注一覧への移動など）も決めてください | New |
| R-09 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.9（S1 を示したら「終わった」を伝える）と BR34.8 | 「S1 を示したことは、ログイン中の状態が終わったことを表す」は成り立ちません。ほかのサイトのリンクから S1 を開くと、SameSite=Strict の印は届かないので、ログイン中でも S1 が出ます。その画面の動きのファイルは「終わった」を書き、開いているほかのタブは、離れる前の確認を出さずに移って、保存していない入力を失います。リンクが `/staff/login?reason=expired` なら、ほかのタブは同じサイトからそのアドレスを開くので印が届き、ログアウトさせられます。BR34.8 の「ほかのサイトのリンクからは、ほかの人を終わらせられない」は崩れます。前に開いたままの S1 で誤ったパスワードを送った場合（ほかのタブではログイン中）も、同じに「終わった」が伝わります | 「終わった」を書くのは、受け取る側が状態を終わらせたと確かめられたとき（または、使う人がログアウトを押したとき）だけにしてください。S1 が表示されたことを根拠にしないでください。受けたタブは、状態を終わらせるアドレスではなく、受け取る側に確かめてから移る形にしてください | New |
| R-10 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/functional-design/rules.md > BR34.9 の「『終わった』と理由の 1 語を書く」 | 書いた「終わった」をいつ消すかが決まっていません。ブラウザーの保存場所の書き換えの知らせは、同じ値を書き直しても届きません。2 回目のログアウトや時間切れでは、同じ値になり、ほかのタブに伝わらないことがあります | ログイン中の画面を開いたときに「終わった」を消すか、書くたびに値が変わる形（時刻を含めるなど）にすると決めてください | New |

> R-01 Reviewer note: 止める条件の下の境目がなくなり、見直しから数えるまでが名前ごとの 1 つの区切りになりました。5 回目より前の時刻を持つ試みの例もあります（BR33.1、BR33.3、W38）

> R-02 Reviewer note: 30 分を過ぎた行は、本人の要求か 24 時間の片付けでしか消えません。S1 が `expired` を受けたときも 30 分の文を示します（BR34.1、BR34.7、BR34.8）

> R-03 Reviewer note: すべての答えのヘッダーと `head` の値で数え直し、終わる時刻に開くアドレスも決まりました（BR34.5、BR34.8）。そのアドレスの作り方には、下の新しい指摘があります

> R-04 Reviewer note: 時間切れなどで移るときは離れる前の確認を出さず、知らせの窓は `showModal` で前に出します（BR34.4）

> R-05 Reviewer note: ほかのタブに伝える決まりができました（BR34.9）。その作り方には、下の新しい指摘があります

> R-06 Reviewer note: 片付けるもの（行、クッキー、預かった写真）と受け持つ部品が書かれました（BR34.2、W39）

> R-07 Reviewer note: クッキーを消すのは、印が届いた要求だけになりました（BR34.10）

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage functional-design` | pass: true、findings_count 0 | 受入条件と決まりの ID の対応に抜けはありません |

### Summary

1 回目の指摘 7 件はすべて直っています。決めた基準（Critical 0、Major 2 以下）により READY です。ただし、直しで足した「GET で状態を終わらせる」と「S1 を出したらほかのタブに伝える」に、ふつうの「戻る」の操作やほかのサイトのリンクでログアウトさせられる道があります。コードの計画に入る前に、この 2 件を直すことをおすすめします。
