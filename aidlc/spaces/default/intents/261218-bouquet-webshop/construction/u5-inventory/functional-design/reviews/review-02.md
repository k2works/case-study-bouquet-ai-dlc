## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u5-inventory/functional-design/entities.md > 見る形 StockInput「画面から消えた件は削除」、補足 / rules.md > BR25.3、functional-spec.md > WF40 | 保存の入力では「画面から消えた件は削除」とあるが、数えた日より前の入荷予定は S-06 に出さない（BR25.3）。出ていない件は入力に含まれないので、「入力にない件は削除」と読むと、消さずに残すはずの件（Q2）が保存のたびに消える。逆に、数えた日を前の日に直して保存すると、これまで出ていなかった件が入力になく、削除される。WF40 の「後でまた後ろの日にすると計算に戻る」が成り立たない。削除の対象が、どの数えた日で出ていた件かも決まっていない。さらに、見えない件も「50 件まで」に数えるかが決まっておらず、見えない件が積み上がって、画面には 50 件未満しかないのに追加を断る恐れがある | 削除の対象を「利用者が画面で外した件の番号」だけにする（入力にない件は変えない）と決める。保存で数えた日が変わるときの、出ている件の範囲も書く。50 件の上限に、数えた日より前の件を含めるかを決め、BR25.1 と entities に書く | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u5-inventory/functional-design/rules.md > BR24.1「数えた日は、空でなく」 / entities.md > ItemStock.countedOn（required: false、入荷予定だけを先に保存したときは空）、BR25.3「数えた日が空のとき」 | 数えた日が空の保存ができるかで、決まりと情報の形が食い違う。BR24.1 はすべての保存で数えた日を必須にしている。一方 entities は、入荷予定だけを先に保存して空になる状態を前提にし、BR25.3 もその状態を扱う。入荷予定だけを先に入れる流れ（在庫の記録がない単品）が、できるのかできないのか、実装者には決められない。記録がない単品への最初の入荷予定の保存と、版 1 の作られ方（ExpectedArrival は ItemStock を指す）にも関わる | 入荷予定だけの保存を認めるかを決める。認めるなら、BR24.1 の必須を「在庫の行があるとき」などに直し、空の保存の流れを WF37 に足す。認めないなら、entities の `required: false` と補足、BR25.3 の「空のとき」を取り除く | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u5-inventory/functional-design/rules.md > BR27.1 violation（PERMISSION_DENIED）、BR24.2 violation（EXPIRED）、BR24.1、BR25.1 / inception/contract-design/contract-summary.md > C0 commonReasons、fieldReasons | C0 に存在しない理由名を使っている。PERMISSION_DENIED は C0 になく、C0 が返すのは STAFF_ONLY、ROLE_MISSING、NOT_LOGGED_IN、SESSION_EXPIRED である。EXPIRED も C0 の欄の理由（EMPTY、FORMAT、OUT_OF_RANGE、DUPLICATE、TOO_EARLY、TOO_LATE ほか）にない。BR24.1、BR25.1 は、どの欄の誤りにどの C0 の欄の理由と detail を使うかを書いていない。たとえば、入荷日が数えた日以降、行が 50 行を超える、入荷日が重なる、入荷予定が昨日以前、の 4 つ。画面は errors の field、row、reason で文章を選ぶので、実装がそろわない。50 行の上限と DUPLICATE の文章は、interaction-spec の「入力の誤りの文章」にもない | BR27.1 を C0 の理由名（スタッフ向けの入口の STAFF_ONLY と ROLE_MISSING）に直す。EXPIRED は C0 の既存の理由（TOO_EARLY と detail の使える最後の日など）に当てはめるか、C0 に足すことを契約の変更として明記する。BR24.1、BR25.1 に、誤りごとの欄の理由、row、detail の対応表を足す。足りない文章（上限、重なり、日付の形）は interaction-spec 側に足すと書く | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u5-inventory/functional-design/rules.md > BR26.2、BR26.1、BR26.4 / entities.md > ItemStock（unique: itemId、version） | 版の番号の比べる処理（BR26.4 の 3）と保存（5）が、不可分な 1 つの処理だと書いていない。同じ版で 2 人が同時に保存すると、両方が比べを通り抜ける。特に、記録がない単品（版 0）に 2 人が同時に初めて保存するとき、遅い方が、ALREADY_UPDATED ではなく、重なりの失敗（C0 の `failed`）になる恐れがある。AC4.3.1 は、後の保存を「先に更新されたことの表示」にすることを求めている。BR26.2 の「違うものとして扱う」は、画面を開いた後に記録ができた場合だけを言っていて、この同時の場合は言っていない | BR26.2 に、版の比べと更新を 1 つの不可分な処理として行うことを書く。記録がない単品への同時の初回保存でも、遅い方を ALREADY_UPDATED にすることを、期待する結果として書く | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u5-inventory/functional-design/rules.md > BR24.1 logic、BR24.2、BR26.4 の 4 | 入力の検査順が、依存する欄で決まっていない。数えた日が空、日付でない、明日以降のとき、入荷日の「数えた日より前」と BR24.2 の「数えた日より前なら断る」は基準がないのに、それぞれどう扱うか書いていない。同じ入荷日の欄で、形、数えた日より前、重なり、EXPIRED のどれを先に出すか、重なりのときどの行に誤りを付けるかも書いていない。数量が 0 の行でも EXPIRED で断るのか（0 本を示すための古い行が入れられなくなる）も決まっていない | 欄ごとの検査順を 1 つの表にする。基準の数えた日が誤りのときは、それに頼る検査を行わないと決める。DUPLICATE を付ける行（後の行か両方か）と、数量 0 の行を EXPIRED の対象にするかを書く | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u5-inventory/functional-design/rules.md > BR24.2、BR24.6、BR26.1 | 品質維持日数を短くした（AC1.2.2）後に、保存済みの在庫の行の使える最後の日が数えた日より前になると、その行を触らなくても、入荷予定だけの変更も含め、その単品の保存がすべて EXPIRED で断られる。BR26.1 により、在庫と入荷予定はまとめて保存されるので、入荷予定を直せなくなる。意図した動きかが書かれていない | 保存済みで変更していない行も EXPIRED の対象にするか、変更した行だけを対象にするかを決め、BR24.2 に書く。前者なら、画面に断る理由と直し方（数え直す）が出ることを書く | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u5-inventory/functional-design/rules.md > BR24.6「入荷日を入れたその場で出す」、BR27.3「JavaScript が動かないとき」 | 保存前に「その場で」出す使える最後の日は、日数の足し算を Catalog だけで行う決まり（C3、ADR-005）と合わせて、誰が求めるかが決まっていない。画面側で足すと ADR-005 に反し、サーバーに問い合わせるなら、その経路と、画面が動かないときの出し方が必要になる。BR27.3 は技術（JavaScript）の名前を決まりに書いており、技術に依存しない設計から外れる | 「その場で」の求め方を、C3 を呼ぶ形に決めて書く。画面が動かないときは、保存後の表示だけでよいかを決める。BR27.3 は「入力の途中で動く機能が使えないとき」のような、技術に依存しない言い方にする | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u5-inventory/functional-design/rules.md > BR26.4 source、BR25.2 violation、functional-spec.md > 契約との関係 | BR26.4 は確かめる順番の出どころを C0 としているが、C0 には順番が書かれていない。この決まりは U5 が新しく決めるものなので、出どころの書き方が実際と合わない。また、BR25.2 の「直接送られたときは、その件を変えずに保存する」は、過去の件を無言で無視する動きで、番号が別の単品の件、または存在しない件のときの扱い（NOT_FOUND かどうか）が決まっていない | BR26.4 の出どころを「U5 が決めた順番。C0 の理由の名前に従う」に直す。入力の件の番号が、その単品のものでないとき、存在しないときの応答を決める | Resolved (reviewer) |
| R-09 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u5-inventory/functional-design/rules.md > BR25.1（50 件の数え方）、BR25.3、WF40 | 50 件の上限は「画面に出す件の数」だけを数える。数えた日を前の日に直して保存すると、これまで出ていなかった件が出て、1 つの単品で出る件が 50 を超えることがある。その次に開いた画面で 50 件を超えて出るか、出す件を切るのかが決まっていない。ふつうの使い方では起きにくい | 数えた日を直した結果、出る件が 50 を超えたときの扱い（そのまま出す、新しい件の追加だけ断る、など）を BR25.1 か BR25.3 に 1 行で書く | New |

> R-01 Reviewer note: StockInput と BR25.2 で、削除は「削除する」を選んだ件だけになり、入力にない件は残ると書かれた。BR25.3 で、数えた日より前で出ていない件は消さず、50 件の数にも入れないと決まった。WF40 の「後で戻る」が成り立つ。数えた日を直した直後に出る件の数の扱いだけ、下の新しい指摘に残す

> R-02 Reviewer note: ItemStock.countedOn は必須、BR24.1 は入荷予定だけの保存を認めないと明記。C6 の「countedOn がなければ lots と arrivals も空」と合う。BR25.3 の「記録がなければ件も持たない」とも矛盾しない

> R-03 Reviewer note: BR27.1 は C0 の STAFF_ONLY、ROLE_MISSING、NOT_LOGGED_IN、SESSION_EXPIRED に直った。EXPIRED は OUT_OF_RANGE（detail に使える最後の日）に直り、interaction-spec の文章表の「使える最後の日を過ぎている」と合う。BR24.1、BR25.1 に欄ごとの理由、detail、DUPLICATE を付ける行、50 行と 50 件の超過が入り、C0 の理由（TOO_LATE と TOO_EARLY の detail は日付）とも整合する。足りない文章（50 行の上限、重なり）は Code Generation で interaction-spec に足すと明記されている

> R-04 Reviewer note: BR26.1 に、版の比べと書き込みは分けられない 1 つの操作で行うこと、版 0 への同時の初回保存でも遅い方は `failed` でなく ALREADY_UPDATED にすることが書かれた。AC4.3.1 と C0 の ALREADY_UPDATED に合う

> R-05 Reviewer note: BR24.1 に欄内の検査順と、数えた日が誤りのときに頼る検査を行わないことが入った。DUPLICATE は 2 行目以降の行。BR24.2 は数量 0 の行を対象外にした

> R-06 Reviewer note: BR24.2 は、触っていない古い行も対象にし、外すか 0 にすれば保存できることを書いた。意図した動きが明記された

> R-07 Reviewer note: BR24.6 は求めるのが Catalog の C3 で、その場で出せない環境では保存後の表示にすると決めた。BR27.3 に「スクリプトなしの表示」という言い方が残るが、動きは決まっていて実装を止めない

> R-08 Reviewer note: BR26.4 の出どころは「C0 の理由の名前、順番はこの Unit の決め」に直った。BR25.2 は、別の単品の件、存在しない件を INVALID_INPUT（その行に FORMAT）にすると決めた

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この stage に検証ツールの指定なし） | 実行せず | contract-summary の C0（理由名、detail、ALREADY_UPDATED、failed）と C6（countedOn がないとき空、数えた日より前の入荷予定を返さない）、interaction-spec の S-06 の補足と文章表を、設計と突き合わせた。食い違いはない |

### Summary

前回の 4 件の Major と 4 件の Minor は、いずれも直っている。削除の対象、数えた日の必須、C0 の理由名、版の比べと保存の不可分が、実装者が推測せずに作れる形で決まった。残るのは Minor 1 件だけで、止める理由にならない。
