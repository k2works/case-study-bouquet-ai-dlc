## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T08:33:37Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/traceability.json > coverage > AC9.1.3 | AC9.1.3（得意先が操作の記録を開くと拒まれる）の受け持ちが u5-customer-ordering になっている。ところが unit-of-work-story-map.md の US9.1 の行は U1 と U2 だけで、U5 は入っていない。検査の道具も失敗を返した（pass:false、invalid_targets に AC9.1.3）。操作の記録を見る画面（S11）は U2 が作るため、この受け入れ条件を実際に受け持つ単位がどこにも書かれていない。 | AC9.1.3 の行き先を、US9.1 の行にある u2-catalog-and-staff に直す。U5 に渡したいなら、先に story map の US9.1 の行へ U5 を足す。直したあと、同じ検査をもう一度動かして通す。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/functional-spec.md > F3 の手順 4、状態の移り変わり「ログインの失敗」、rules.md > BR3.2、BR1.7 | 間違ったパスワードは、失敗の回数を 1 増やしたうえで、login-failed か login-locked という「断り」で返す。contract-summary.md の K1 は、`runInOneTransaction` が refused を返したら全部を元に戻すと決めている。BR1.7 も「失敗したら何も変えない」と言う。文書には、回数の増加と lockedUntil の設定だけは元に戻さずに確定する、とも、K1 のまとまりを使わないとも書かれていない。そのまま作ると、回数が数えられず 5 回で止まらない作りになりうる。AC2.2.3 の核心で、迷う余地がある。同じ型の問題が、F5 の手順 2 と 3（期限切れとなった担当者でログインを消して断る）と、F4 の手順 2 にもある。 | 断りを返しても確定する変更（失敗の回数、lockedUntil、期限切れや使えない担当者のログインの削除）を、BR3.2 と F3、F5、F4 に明記する。K1 のまとまりの外で行うのか、結果を done として値に失敗を載せるのかを決めて書く。「5 回目の断りでも回数 5 と lockedUntil が残る」というテストの観点を足す。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/functional-spec.md > 取り決めとの対応、rules.md > BR3.6 | contract-summary.md の K9 は、`changePassword`（持ち主 U1、入力は actor と newPassword、断りは invalid-length のみ）を U1 が作ると決めている。functional-spec の「取り決めとの対応」の表に K9 がない。「パスワードを決めること」は「U1 の中だけで使う呼び出し」とされ、「取り決めは変えない」と書かれたままになっている。BR3.6 は断りを invalid-input とし、12 から 64 文字の長さ、2 回の入力の不一致、仮のパスワードと同じ、の 3 つの理由を並べている。K9 の断りの名前と入力に、この 3 つは収まらない。2 回の入力の一致は画面の確かめのはずなのに、受け付ける側の決まりに混ざっている。U5 が同じ呼び出しに customer を足すため、ずれは後の単位に残る。 | 取り決めとの対応に K9 の `changePassword` を足す。長さの誤りは invalid-length、それ以外（仮のパスワードと同じ）の断りの名前、2 回の入力の一致をどこで確かめるかを決めて、BR3.6 と K9 を合わせる。K9 の側を直す必要があるなら、contract-summary.md を直す案を明記し、取り決めの変更の手順に従う。 | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/rules.md > BR5.8、functional-spec.md > 日別の在庫予定の計算 | K5 の `getForecast` の入力には `from: date` がある。K6 の `listShortages` と `simulate` も `from` を渡す。BR5.8 は「計算はいつも今日から始め、指定された期間だけを返す」とだけ書く。`from` が今日以外のとき（過去、先の日）に、断るのか、今日から計算して `from` 以降の日だけ返すのか、`from` を無視するのかが決まっていない。U3 と U4、U5 がこの入口を呼ぶため、どれにするかで結果が変わる。 | `from` の扱いを BR5.8 に書く。例えば「今日から計算し、`from` が今日より前なら invalid-input、`from` 以降の `days` 日だけを返す」のように決める。その場合の例とテストの観点を足す。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/functional-spec.md > F7 の表「登録ボタンを 2 回押した」、entities.md > Supplier.supplierId | 仕入先の 2 回押しは「フォームを開いたときの番号が同じなら 2 件目を作らない」とある。しかし、その番号がいつ作られ、どこに持たれるかは entities.md にも rules.md にもない。Supplier の supplierId は「仕組みが決める。画面には出さない」とあり、フォームの番号と同じものかが分からない。仕入先にはコードがなく、重なりで防ぐこともできない。 | フォームを開いたときに作る番号（または supplierId の先渡し）を、属性か決まりとして書く。既に使った番号が届いたときの答え（同じ仕入先を返す、など）も書く。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/rules.md > BR4.2、BR4.4、entities.md > StockLot.purchaseNumber、PlannedUse | StockLot は origin が purchase のとき purchaseNumber が必須とあるが、BR4.2 の断りには、purchaseNumber がない場合が出てこない。PlannedUse は orderNumber と itemCode の組が 1 つだけとあるが、K5 の `putPlannedUses` に同じ単品が 2 回入ったときの扱いが BR4.4 にない。 | BR4.2 に、purchase で purchaseNumber がないときの断り（invalid-input）を足す。BR4.4 に、同じ単品が重なって入ったときの扱い（断るか、本数を合わせるか）を足す。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/rules.md > BR6.1 | 確認用のデータの基準の日は「今日以前」ならよい。しかし BR5.1 は今日より前の予定を計算に入れない。基準の日が今日より前だと、入れた予定は表に出ず、3 月 31 日の入荷分も期限で外れうる。AC3.2.1 の表と一致しないまま、何も知らされずに入る。 | 基準の日が今日でないときに、表と一致しないことを知らせるか、今日と同じ日だけを受け付けるかを決めて書く。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/functional-spec.md > S3-1 単品の日別の表（残りの列の数） | 残りの列の数は「表に出る入荷分の、入荷日から期限までの日数」を使うと書く。ところが K5 の `getForecast` の `lots` は arrivalDate と remaining だけで、期限を返さない。取り決めは変えない前提では、画面が期限を知る入口がない。 | 列の数を、返される値だけで作れる決め方（例えば表に現れる入荷分の最大の経過日数）に直す。または、期限を足す形（K5 に項目を足す）を明記する。 | Resolved (reviewer) |
| R-09 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/functional-spec.md > F5、rules.md > BR3.9 | K2 は、service-suspended が U8 の前は返らなくても「受け取る側は、最初から扱えるようにしておく」と決めている。F5 と BR3.9 の断りの一覧には not-logged-in、session-expired、account-stopped しかなく、service-suspended の画面の扱いがない。 | F5 と BR3.9 に service-suspended の扱い（画面の文と行き先）を足すか、U8 が足すと明記する。 | Resolved (reviewer) |
| R-10 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/functional-design/entities.md > Product.description | Product の description は必須でない（required: false）。K4 の `getProducts` の description は「text」で、ないことを示す「?」が付かない。ない説明を空の文字で返すのかが書かれていない。 | 説明がないときは空の文字で返す、と書く（K4 の型に合わせる）。 | Resolved (reviewer) |

> R-01 Reviewer note: traceability.json の検査は pass:true、invalid_targets は空。AC9.1.3 の受け持ちが story map の US9.1 の行と合った。

> R-02 Reviewer note: BR3.14 を足し、失敗の回数、lockedUntil、期限切れや使えない担当者のログインの削除を、まとまりの外で先に確定してから断る、と決めた。BR3.2、F3 手順 4、F5 の末尾が BR3.14 を指し、同時の操作の表にも「5 回目の断りの後も回数と期限が残る」がある。

> R-03 Reviewer note: 取り決めとの対応に K9 の changePassword を足した。長さの誤りは invalid-length、仮のパスワードと同じは K1 の共通の断り invalid-input、2 回の入力の一致は StaffWeb の受け付ける側、と BR3.6 と F4 で揃った。

> R-04 Reviewer note: BR5.8 が from の範囲（今日から 365 日後まで）、今日より前は invalid-input、先の日でもそれ以前を計算してから返す、と決めた。計算の節に from 4/3、2 日の例と、from が昨日の例もある。表の例を手で追って、数が合うことを確かめた。

> R-05 Reviewer note: BR2.8 を足した。フォームを開くときに supplierId を作り、同じ名称と連絡先なら同じ仕入先を返し、違えば断る。entities.md の supplierId も同じ記述になった。

> R-06 Reviewer note: BR4.2 に purchase で発注番号がない場合と initial で発注番号がある場合を足した。BR4.4 に、同じ単品が重なったら何も置き換えず invalid-input、と足した。

> R-07 Reviewer note: BR6.1 で基準の日は今日以前だけとし、今日でないときは表と一致しないことを知らせる、と書いた。

> R-08 Reviewer note: S3-1 の残りの列の数が、K5 が返す lots の入荷日だけから決まる式になった。

> R-09 Reviewer note: F5 の手順 5 と BR3.9 に service-suspended の画面と、代わりの答えで確かめることを足した。

> R-10 Reviewer note: entities.md の Product.description に、ないときは空の文字で、K4 でも空の文字で返す、と書いた。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability（functional-design） | pass:true、gaps、orphans、invalid_targets、invalid_entries はすべて空、findings_count 0 | R-01 の不一致は解消している。 |

### Summary

前回の 10 件はすべて文書に反映され、直した箇所が新しい矛盾を生んでいないことも、取り決め K1、K2、K5、K9 と、AC3.2.1 の表の手計算で確かめた。実装者が迷う箇所は見つからず、開いている指摘はない。
