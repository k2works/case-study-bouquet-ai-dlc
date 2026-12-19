## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T12:40:08Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/contract-design/contract-summary.md > CT7 rules（`alreadyCounted が「はい」なら予定だけを消す`）と aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/functional-design/rules.md > BR11.3、aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/nfr-design/reliability-design.md > RD9、security-design.md > SD9 | 今回直した上流の文が食い違っている。CT7 は、答えが「はい」なら無条件に予定だけを消すと読める。BR11.3 は、答えが要らないとき（0 本、または入荷日が入力日より後）は「要らない答えが付いていても使わない」ので、在庫に足すと書いている。入荷日を直して質問が消えたあとも、「はい」の選択が欄に残って送られる場合や、画面を通さない送信では、CT7 だと届いた本数が在庫に足されず、気づけない。RD9 の手順 3 も SD9 の表も、「足す」と「足さない」を決める式を書いておらず、どちらの文書に従うか決められない。SD9 の「知らない値は答えなしとして扱う」も、答えが要らないときの「はい」を扱っていない | CT7 の該当の決まりを BR11.3 に合わせて直す（答えが要るときだけ答えを使う）。そのうえで RD9 の手順 3 に、足す条件（本数が 1 以上、かつ、答えが要らないか「いいえ」）と、予定だけを消す条件（0 本、または答えが要るときの「はい」）を書く。入荷日を直して質問が消えたときは、画面が選択を送らないことと、答えが要らないのに「はい」を送った場合に在庫へ足す試験を NFR7.8 の確かめに足す | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/nfr-design/reliability-design.md > RD12「Enter」 | 「JavaScript が動かないときは、Enter では何も送りません」と書いているが、その作り方がない。RD12 は 2 つの枠を 1 つの送信にまとめ、JavaScript なしでも 2 つの保存ができるとしているので、ふつうは 1 つの form に保存のボタンが 2 つある。ブラウザーは、欄で Enter を押すと form の最初の送信ボタンを押したことにする（HTML の暗黙の送信）。在庫が先なので、入荷予定の欄で Enter を押すと、在庫の保存が走る。これは、承認された決定 4（入荷予定の欄で Enter を押して在庫が保存されることはない）に反する | JavaScript なしの Enter の止め方を設計に書く。たとえば、form の先頭に押せない送信ボタンを置く（押せない既定のボタンがあると暗黙の送信が起きない）。または枠ごとに form を分けて、もう片方の枠の入力の持ち方を決める。JavaScript なしで、在庫と入荷予定の両方の欄で Enter を押しても何も変わらないことを、画面の試験に足す | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/nfr-design/reliability-design.md > RD12（末尾の段落と「先の変更を知らせている枠を返すときは、今の内容を読み直し」）、RD10 | 版の番号で先の変更を防ぐ作りだが、画面に出す内容と、その版の番号を、ずれなく読む方法が書かれていない。ヘッダーの行（版の番号）と、行の表（在庫の入荷分、入荷予定の行）は別の表で、H2 の READ_COMMITTED では文ごとに見える内容が違う。入荷分を先に読み、その直後に「入荷した」が終わり、そのあとで版の番号を読むと、古い内容に新しい版の番号が付く。この画面から在庫を保存すると版が合って通り、届いた本数が黙って消える。RD12 は 2 つの枠の間のずれは認めているが、1 つの枠の中のずれは扱っていない。NFR4.3 と NFR4.5 の守りの前提が崩れる | 在庫と入荷予定それぞれの読み方を決めて書く。たとえば、版の番号を先に読み、行をあとに読む（ずれた場合は新しい行に古い版の番号が付くので、保存は conflict になる）。または 1 つの文で読むか、スナップショットの読み取りにする。conflict のあとの読み直しにも同じ決まりを使う。読んでいる間に「入荷した」を割り込ませる試験を足す | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/nfr-design/reliability-design.md > RD9（最後の項目）と contract-summary.md > CT7 rules の確かめる順 | 整数の上限を超えるときの `invalidInput` は、在庫の行を押さえて既存の本数を読まないと分からない。CT7 と W13 は invalidInput を最初に確かめるとしているが、RD9 は「3 の前」としか書かず、`stockNotEntered`、`arrivalGone`、`conflict`、`countedAnswerRequired` との前後が決まらない。また、足さない場合（0 本、「もう数えた」）には上限の確かめを行わないことも書いていない | 上限の確かめを、足すと決まった時点（conflict と countedAnswerRequired のあと、手順 3 の直前）に置くと明記し、CT7 の順の説明にその例外を足す。足さない場合は確かめないこと、上限ちょうどの在庫に足す試験を書く | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/nfr-design/reliability-design.md > RD9「待つ時間は最大 3 秒」と RD12「答えを待つ」 | 「入荷した」は在庫と入荷予定の 2 つの行を順に待つので、待ちは最大 3 秒 ×2 になる。つなぎの待ち 3 秒を足すと約 9 秒で、画面が諦める 10 秒にほとんど余裕がない。U1 の RD5 にあった「合わせても 10 秒に届かない」という確かめが、U2 には書かれていない | 待ちの内訳（つなぎ、在庫の行、入荷予定の行）と合計を書き、10 秒に届かないことを確かめる。余裕がなければ、行の待ちを 2 秒などに下げる | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/nfr-design/security-design.md > SD9 | 画面を通さない送信で、入荷予定の保存に同じ予定の番号の行が 2 つ含まれた場合の扱いがない。保存の手順（RD10 の 5）では、同じ行を 2 回直すか、行の番号の重なりになり、`invalidInput` ではなく故障になるおそれがある。番号の形が合わない値の扱いも書かれていない | 番号の重なりを、入力の誤りにするか、`arrivalGone` に準じて断るかを SD9 の表に足し、直接送る試験（NFR7.7）に加える | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/nfr-design/reliability-design.md > RD16 | 画面全体を入れ替える作りでは、断られて返ってきたときに窓を「開いた形で示す」。ところが、サーバーが返す HTML に `open` を付けた `dialog` は、モーダルにならない（背景が操作でき、Esc で閉じず、操作の場所も窓の中に移らない）。NFR9.4 の「窓を開くと窓の中に操作の場所が移る」と合わない | 入れ替えのあとに、S4 だけの動きのファイルが `showModal()` で開き直し、操作の場所を移すことを書く。その状態（誤り、質問、断り）を画面の試験に足す | Resolved (reviewer) |

> R-01 Reviewer note: CT7 の決まり（458 行目、459 行目）が BR11.3 と同じになり、答えが要るときだけ答えを使い、要らないときは付いていても使わず在庫に足すと書かれている。RD9 に 4 行の表（本数、答えが要るか、答え、結果）が入り、足す条件と予定だけを消す条件が決まった。SD9 の「もう数えたか」の行と、直接送る試験（答えが要らないのに「もう数えた」を送る場合）も合っている。3 つの文書で食い違いはない

> R-02 Reviewer note: RD12「Enter」に、form の先頭に見えない押せない送信ボタンを置く作りが書かれた。先頭の送信ボタンが押せないと、ブラウザーは暗黙の送信をしないので、JavaScript なしの Enter は何も送らない。JavaScript ありでは、Enter を受け止めて、その枠のボタンを押したことにする。両方の枠の欄で Enter を押す試験も、Chrome と Edge で書かれている

> R-03 Reviewer note: RD12「内容と版の番号を、ずれなく読む」で、在庫も入荷予定も、版の番号と中身を表をつないだ 1 回の読み取りで読み、画面を開くとき、先の変更のあとの読み直し、一覧のすべてに使うと決まった。「入荷した」と入荷予定の保存は、行を押さえたあとに読む。H2 2.2.224 で 140 万回の試験を行った結果が載り（1 回の読みはずれ 0、2 回に分けるとずれが出る）、同じ形の試験を前提の試験に足すとある。2 つの枠の間のずれは、古いほうの版が合わず断られると書かれている

> R-04 Reviewer note: RD9 の手順で、上限の確かめを「足すと決まったあと」に置き、0 本と「もう数えた」では確かめないと書いた。CT7 の 461 行目にも、同じ例外が書かれている。上限ちょうどと 1 本超える場合の試験もある

> R-05 Reviewer note: RD9 に、つなぎ 3 秒、在庫の行 3 秒、入荷予定の行 1 秒（`FOR UPDATE WAIT 1`）の内訳があり、合計 7 秒で、画面が諦める 10 秒より前に答えが届くと書かれている。H2 で約 1 秒であきらめることも確かめてある

> R-06 Reviewer note: SD9 に、同じ予定の番号が 2 行以上ある場合は 2 行目からを `arrivalGone` の誤りとして何も保存しない、形の違う番号も `arrivalGone` とする、と足された。SD9 の試験の方針（表のどの行も直接送る）で確かめられる

> R-07 Reviewer note: RD16 で、`open` を使わず、アプリが窓に「開く」の印を付け、入れ替えのあとに S4 だけの動きのファイルが `showModal()` で開き直すと決まった。誤り、質問、断りの 3 つの状態で、操作の場所、Esc、axe を画面の試験で確かめる

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage nfr-design | PASS（gaps 0、orphans 0、invalid 0） | 要件の番号と設計の対応表に欠けはない。CT7、BR11.3、BR11.7、RD9、SD9 の文を読み合わせ、確かめる順（invalidInput、materialNotFound、stockNotEntered、arrivalGone、conflict、countedAnswerRequired、上限）が食い違わないことも確かめた |

### Summary

前回の 7 件はすべて直っており、読み合わせた範囲で新しい問題は見つからなかった。CT7、BR11.3、RD9、SD9 の「もう数えたか」と確かめる順は一致している。JavaScript なしの Enter は先頭の押せない送信ボタンで止まり、画面の内容と版の番号は 1 回の読み取りで読むと決まった。実装に入れる。
