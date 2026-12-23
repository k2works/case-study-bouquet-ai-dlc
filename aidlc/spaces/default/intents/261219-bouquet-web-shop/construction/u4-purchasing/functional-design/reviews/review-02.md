## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/traceability.json > coverage AC4.7.1 から AC4.7.3（status Deferred、target delivery-planning）、functional-spec.md > 「この単位が実現する物語」US4.7 の行、rules.md の冒頭 | US4.7（余りと廃棄の見込み）を「作るかどうかは後の delivery-planning で決める」として外し、AC4.7.1 から AC4.7.3 の規則が 1 つもない。しかし delivery-planning は完了済みで、`inception/delivery-planning/delivery-planning-questions.md` の Q5 は A（2 つとも作る）と答え、`bolt-plan.md` の Bolt 4 の完了の条件にも「余りと廃棄の見込み（US4.7）も出る」と書かれている。`unit-of-work.md` の U4 の画面にも S4 の「余りと廃棄の見込み」がある。target の delivery-planning はもう終わった段階で、決定の向きも逆である。このままでは、Bolt 4 の完了の条件を満たす規則も情報も設計にない | US4.7 を U4 の範囲に戻す。AC4.7.1（余り = 発注する本数 − 必要な本数）、AC4.7.2（K6 の simulate に発注分を渡して廃棄の見込みの増減を出す）、AC4.7.3（廃棄が増えても記録できる）の規則と、保存しない見え方（発注前の見込み）を entities.md と rules.md に足し、traceability の 3 件を OK にする。本当に外すなら、事業責任者に確かめて Q5 の答えを改め、bolt-plan と unit-of-work も直す | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR21.6、BR24.4（「同じ送信が 2 回届いても…1 回だけ」「duplicate-submission」）、entities.md > PurchaseOrder 属性 | 二重の送信を 1 件にすると決めているが、見分ける印がどこにもない。PurchaseOrder に送信ごとの番号の属性がなく、発注番号は仕組みが後から決めるので、2 回目の送信と別の新しい発注を区別できない。K5 の receiveLot も submissionKey を受け取らない（U3 が足した submissionKey は registerInitialStock、disposeLot、correctLot だけ）。入荷では、2 回目は BR24.3 の「入荷済みです（invalid-input）」と、BR24.4 の「1 回目の内容を返す（duplicate-submission）」のどちらになるかも決まらない | 発注の記録と入荷の記録が受け取る送信ごとの番号（submissionKey）を決め、PurchaseOrder に持たせて空でないものだけ一意にする。入荷は、同じ番号なら 1 回目の結果を返し、別の番号で入荷済みの発注なら BR24.3 の断りにする、と分けて書く。receiveLot を呼ぶ側が使う冪等の仕組み（発注の状態を条件にした更新など）も書く | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR21.2、BR21.3（上限 100000 本）、BR24.1、entities.md > requiredQuantity、orderedQuantity、receivedQuantity の max | 設計者が置いた上限 100000 は、要件にも質問の回答にも出どころがなく、確認もされていない（Q1 から Q5 に入っていない）。さらに BR21.2 の切り上げ後の本数が上限を超える場合の扱いがない。例えば購入単位数 300 で必要な本数 100000 なら、最小の本数は 100200 で、orderedQuantity の max に収まらず、画面の初めの値も作れない。BR21.1 は必要な本数の上限を書いていない（entities.md は 100000） | 上限の根拠を書くか、事業責任者か仕入担当に確かめて確定する（仮の値なら仮と明記し、確認の質問として残す）。切り上げた本数が上限を超えるときの規則（断る文言を含む）を足す。BR21.1 と BR24.1 の上限の書き方を entities.md とそろえる | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR21.4、BR25.1、entities.md > expectedArrivalDate | 入荷予定日に上限がない。K5 の getForecast と K6 の simulate は 90 日分だけ読むので、誤入力（年の打ち間違いなど）で遠い日を入れると、不足が消えずに表の外へ出たまま、入荷予定として残る。BR25.2 の影響の案内も 90 日の外は見ない | 入荷予定日の上限（例えば今日 + 90 日）を決めるか、90 日の外の日付には確かめを出すと書く | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR23.4 | 取り消しの確かめの画面に何を示すかが BR23.4 に足りない。`inception/refined-mockups/interaction-spec.md` は「発注番号、生じる不足、仕入先への連絡が別に要ること」を示すとしている。取り消すと入荷予定が外れて不足が生じるが、K6 の simulate（removeArrivals）で前と後を比べる記述がない | BR23.4 に、確かめの画面で simulate の結果（新しく生じる不足）と、仕入先へは人が連絡することを示す、と足す | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR24.2、BR24.4 | 入荷した日を、発注を記録した日まで遡って記録できる（Q2 の A）。品質維持可能日数が短い単品では、入荷日 + 日数が今日より前になり、記録した直後に期限切れの入荷分（廃棄が記録されていない分）になる。入荷本数の集計（FR13）にも入る。この場合の扱い（確かめの案内を出すか）が決まっていない | 期限が今日より前になるときは、記録の前に案内を出すかどうかを決めて、BR24.2 か BR24.5 に書く | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR24.5 | 「新しい不足」を、記録の後の listShortages の結果として示すと書いているが、入荷の前の不足との比較がない。もとからあった不足も「新しい」として出てしまう | 記録の前後の listShortages（または simulate の before と after）の差を、新しい不足とすると書く | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR21.6 | 発注番号は「P」と 6 桁の連番で、P999999 の次の扱いがない。また、番号を数える場所が控えから戻した後も後ろへ戻らないこと（取り消した番号を再び使わない決まりの前提）が書かれていない（K8 の未決の問いと同じ種類の注意） | 数える場所と、桁の上限に達したときの扱いを書く（実運用では起こりにくいので、仮と明記するだけでもよい） | Resolved (reviewer) |
| R-09 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/traceability.json > coverage AC1.4.6、upstream_ids | AC1.4.6 は rules.md の BR22.4（使われた印）の出どころなのに、coverage では N/A（target u2）になっている。`unit-of-work-story-map.md` は AC1.4.6 の使う側に U4 を挙げている。AC3.3.4（発注を記録すると不足が消える）と AC8.2.1（入荷本数）も U4 が使う側だが、upstream_ids にない | AC1.4.6 は BR22.4 を target にして OK にする。AC3.3.4 と AC8.2.1 は、BR21.7 と BR24.4 を target にして足すか、除く理由を書く | Resolved (reviewer) |
| R-10 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR21.7、BR24.4、BR27.2 | 発注の保存と K5 の呼び出し（putPlannedArrival、removePlannedArrival、receiveLot）を「1 つの処理」にするとあるが、2 つの部品をまたぐ処理の境界をどう作るか（同じ業務データの保管場所の同じ処理で書く、など）が書かれていない。BR27.2 は入荷だけを単品の順番に入れ、発注の記録と取り消しは K5 の「同じ単品を変える処理は順番に」を明記していない | 同じ処理の境界の作り方と、記録と取り消しも単品の順番の対象であることを書く（NFR の設計に回すなら、その旨を書く） | Resolved (reviewer) |
| R-11 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > 冒頭の「仮の値が 2 つある」、BR21.4；functional-design-questions.md | 仮の値の数え方がそろっていない。rules.md の冒頭は仮の値を 2 つ（本数の上限と発注番号の桁）とするが、入荷予定日の上限（今日 + 90 日）は要件の AC4.1.3 に無い設計者の追加の断りで、仮として扱われていない。また、「確認の質問として残す」と書いてあるのに、functional-design-questions.md には Q1 から Q5 だけがあり、3 つの仮の値を事業責任者に確かめる質問がどこにも立っていない（memory.md の未決の問いも空）。このままだと、確かめる人と時が決まらない | 3 つの仮の値を、rules.md 冒頭で同じ扱いに（90 日は「K5 と K6 が 90 日分だけ読むための設計上の上限」と理由を添えて仮にする）そろえ、functional-spec.md の末尾か functional-design-questions.md に、確かめる相手と、確かめる時（遅くとも Code Generation の前）を書いた「未決の問い」の節を足す | New |
| R-12 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR25.2 | 入荷予定日の変更の影響を simulate の「入荷予定の置き換え」で出すと書くが、K6 の PlanChange は putArrivals と removeArrivals だけで、putArrivals が同じ発注番号を置き換えるとは契約に書かれていない（置き換えると書かれているのは K5 の putPlannedArrival）。実装によっては同じ発注の入荷予定が二重に数えられ、影響が過小に出る | 「removeArrivals にその発注番号を渡し、putArrivals に新しい日で置く」と書くか、K6 が putArrivals で置き換えることを契約の側で確かめる | New |
| R-13 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR24.3、BR21.9、BR21.6 / BR27.2 | 細かい取りこぼしが 3 つ。(1) receiveSubmissionKey を、別の発注の入荷に使い回したときの扱いがない（BR21.10 には「同じ番号で中身が違う」の規則があるが、BR24.3 にはない）。(2) 購入単位数が 100000 を超える単品では、BR21.9 の「最大の必要な本数」が 0 になる（U2 側の上限は確かめていない）。(3) 番号の数え場所の行が、BR27.2 の押さえる順（単品、次に発注）のどこに入るか書かれていない | (1) BR24.3 に、同じ番号で別の発注なら断る、と一行足す。(2) 購入単位数の上限が U2 で決まっているか確かめ、無ければ BR21.9 に扱いを足す。(3) 押さえる順の末尾に数え場所を加えると書く（実装は NFR 設計に回してよい） | New |

> R-01 Reviewer note: US4.7 は範囲に戻った。rules.md に BR28.1（余り）、BR28.2（simulate の putArrivals で廃棄の増減）、BR28.3（増えても記録できる）、BR28.4（保存しない）があり、entities.md に PurchasePreview があり、traceability の AC4.7.1 から AC4.7.3 は OK で BR28.x を指す。bolt-plan の Bolt 4 の完了の条件とも合う

> R-02 Reviewer note: BR21.10 と PurchaseOrder.submissionKey、BR24.3 と receiveSubmissionKey が入った。同じ番号は 1 回目の結果を返し（duplicate-submission）、別の番号で入荷済みなら invalid-input と分かれた。K5 の receiveLot に番号を渡さず、BR24.4 の手順 0（状態 pending と version を条件にした更新）で 1 回だけにする仕組みも書かれている。K5 の契約（receiveLot に番号なし）と矛盾しない

> R-03 Reviewer note: 上限 100000 は仮と明記され（rules.md 冒頭、BR21.9、entities.md）、切り上げた本数が超えるときの断りと最大の必要な本数（購入単位数 300 なら 99900）が BR21.9 に入った。entities.md の requiredQuantity の制約とも合う。確認の質問として残すという点は N1 を見よ

> R-04 Reviewer note: BR21.4 と BR25.1 に今日 + 90 日の上限が入り、リードタイムが 90 日を超える単品は最短の日にそろえる扱いまで書かれた。K5 と K6 が 90 日分だけ読む契約と合う

> R-05 Reviewer note: BR23.4 に、simulate の removeArrivals による取り消しの影響（CancelPreview）と、人が仕入先へ連絡することが入った

> R-06 Reviewer note: BR24.7 が追加され、遡った入荷日で記録直後に期限切れになるときは、記録の前に案内を出して確かめる

> R-07 Reviewer note: BR24.5 が、記録の前後の listShortages の差を新しい不足とし、もとからあった不足は新しいとしない、と書き直された

> R-08 Reviewer note: BR21.6 に、数え場所の持ち方、控えから戻した後に最大の番号より後ろへ進めること、P999999 の次は断ること（仮）が入った

> R-09 Reviewer note: traceability.json の AC1.4.6 は BR22.4 で OK、AC3.3.4 と AC8.2.1 は upstream_ids と coverage に入り、BR21.7 と BR24.4 を指す

> R-10 Reviewer note: BR27.4 が新設され、同じ業務データの保管場所の 1 つの取引で確定することを components.md の ADR-004 の条件として示した（取引の具体的な作り方は NFR 設計と Code Generation へ回すと明記）。BR27.2 は、発注の記録、取り消し、入荷、日付の変更の 4 つすべてが K5 の「同じ単品は順番に」の対象と書いた

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この段階の検証ツールは渡されていない） | 実行せず | 読み取りだけの指示のため。traceability.json の upstream_ids 36 件と coverage 36 件が対応すること、rules.md の BR 一覧が functional-spec.md の要約の範囲（BR21.1 から BR28.4）と合うこと、K5 の receiveLot、putPlannedArrival、removePlannedArrival、K6 の simulate、K4 の markUsed が contract-summary.md にあることを目で確かめた。US4.6 は unit-of-work-story-map.md で U3 の担当のため、U4 の対象外で正しい |

### Summary

1 回目の 10 件はすべて実物で直っている。新しい矛盾は入っておらず、残るのは Minor 3 件だけ（0 Critical、0 Major）なので、READY とする。仮の値 3 つ（本数の上限 100000、発注番号の桁 P + 6 桁、入荷予定日 + 90 日）は、いずれも定数で持てる範囲に閉じ、範囲外のときの断り方まで決まっているので、設計段の READY は妨げない。ただし、確かめる質問をどこにも立てていない点（N1）は、Code Generation の前に片づけること。

Verdict: READY
