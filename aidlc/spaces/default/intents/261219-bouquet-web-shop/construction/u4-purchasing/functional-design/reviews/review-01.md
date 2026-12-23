## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/traceability.json > coverage AC4.7.1 から AC4.7.3（status Deferred、target delivery-planning）、functional-spec.md > 「この単位が実現する物語」US4.7 の行、rules.md の冒頭 | US4.7（余りと廃棄の見込み）を「作るかどうかは後の delivery-planning で決める」として外し、AC4.7.1 から AC4.7.3 の規則が 1 つもない。しかし delivery-planning は完了済みで、`inception/delivery-planning/delivery-planning-questions.md` の Q5 は A（2 つとも作る）と答え、`bolt-plan.md` の Bolt 4 の完了の条件にも「余りと廃棄の見込み（US4.7）も出る」と書かれている。`unit-of-work.md` の U4 の画面にも S4 の「余りと廃棄の見込み」がある。target の delivery-planning はもう終わった段階で、決定の向きも逆である。このままでは、Bolt 4 の完了の条件を満たす規則も情報も設計にない | US4.7 を U4 の範囲に戻す。AC4.7.1（余り = 発注する本数 − 必要な本数）、AC4.7.2（K6 の simulate に発注分を渡して廃棄の見込みの増減を出す）、AC4.7.3（廃棄が増えても記録できる）の規則と、保存しない見え方（発注前の見込み）を entities.md と rules.md に足し、traceability の 3 件を OK にする。本当に外すなら、事業責任者に確かめて Q5 の答えを改め、bolt-plan と unit-of-work も直す | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR21.6、BR24.4（「同じ送信が 2 回届いても…1 回だけ」「duplicate-submission」）、entities.md > PurchaseOrder 属性 | 二重の送信を 1 件にすると決めているが、見分ける印がどこにもない。PurchaseOrder に送信ごとの番号の属性がなく、発注番号は仕組みが後から決めるので、2 回目の送信と別の新しい発注を区別できない。K5 の receiveLot も submissionKey を受け取らない（U3 が足した submissionKey は registerInitialStock、disposeLot、correctLot だけ）。入荷では、2 回目は BR24.3 の「入荷済みです（invalid-input）」と、BR24.4 の「1 回目の内容を返す（duplicate-submission）」のどちらになるかも決まらない | 発注の記録と入荷の記録が受け取る送信ごとの番号（submissionKey）を決め、PurchaseOrder に持たせて空でないものだけ一意にする。入荷は、同じ番号なら 1 回目の結果を返し、別の番号で入荷済みの発注なら BR24.3 の断りにする、と分けて書く。receiveLot を呼ぶ側が使う冪等の仕組み（発注の状態を条件にした更新など）も書く | New |
| R-03 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR21.2、BR21.3（上限 100000 本）、BR24.1、entities.md > requiredQuantity、orderedQuantity、receivedQuantity の max | 設計者が置いた上限 100000 は、要件にも質問の回答にも出どころがなく、確認もされていない（Q1 から Q5 に入っていない）。さらに BR21.2 の切り上げ後の本数が上限を超える場合の扱いがない。例えば購入単位数 300 で必要な本数 100000 なら、最小の本数は 100200 で、orderedQuantity の max に収まらず、画面の初めの値も作れない。BR21.1 は必要な本数の上限を書いていない（entities.md は 100000） | 上限の根拠を書くか、事業責任者か仕入担当に確かめて確定する（仮の値なら仮と明記し、確認の質問として残す）。切り上げた本数が上限を超えるときの規則（断る文言を含む）を足す。BR21.1 と BR24.1 の上限の書き方を entities.md とそろえる | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR21.4、BR25.1、entities.md > expectedArrivalDate | 入荷予定日に上限がない。K5 の getForecast と K6 の simulate は 90 日分だけ読むので、誤入力（年の打ち間違いなど）で遠い日を入れると、不足が消えずに表の外へ出たまま、入荷予定として残る。BR25.2 の影響の案内も 90 日の外は見ない | 入荷予定日の上限（例えば今日 + 90 日）を決めるか、90 日の外の日付には確かめを出すと書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR23.4 | 取り消しの確かめの画面に何を示すかが BR23.4 に足りない。`inception/refined-mockups/interaction-spec.md` は「発注番号、生じる不足、仕入先への連絡が別に要ること」を示すとしている。取り消すと入荷予定が外れて不足が生じるが、K6 の simulate（removeArrivals）で前と後を比べる記述がない | BR23.4 に、確かめの画面で simulate の結果（新しく生じる不足）と、仕入先へは人が連絡することを示す、と足す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR24.2、BR24.4 | 入荷した日を、発注を記録した日まで遡って記録できる（Q2 の A）。品質維持可能日数が短い単品では、入荷日 + 日数が今日より前になり、記録した直後に期限切れの入荷分（廃棄が記録されていない分）になる。入荷本数の集計（FR13）にも入る。この場合の扱い（確かめの案内を出すか）が決まっていない | 期限が今日より前になるときは、記録の前に案内を出すかどうかを決めて、BR24.2 か BR24.5 に書く | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR24.5 | 「新しい不足」を、記録の後の listShortages の結果として示すと書いているが、入荷の前の不足との比較がない。もとからあった不足も「新しい」として出てしまう | 記録の前後の listShortages（または simulate の before と after）の差を、新しい不足とすると書く | New |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR21.6 | 発注番号は「P」と 6 桁の連番で、P999999 の次の扱いがない。また、番号を数える場所が控えから戻した後も後ろへ戻らないこと（取り消した番号を再び使わない決まりの前提）が書かれていない（K8 の未決の問いと同じ種類の注意） | 数える場所と、桁の上限に達したときの扱いを書く（実運用では起こりにくいので、仮と明記するだけでもよい） | New |
| R-09 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/traceability.json > coverage AC1.4.6、upstream_ids | AC1.4.6 は rules.md の BR22.4（使われた印）の出どころなのに、coverage では N/A（target u2）になっている。`unit-of-work-story-map.md` は AC1.4.6 の使う側に U4 を挙げている。AC3.3.4（発注を記録すると不足が消える）と AC8.2.1（入荷本数）も U4 が使う側だが、upstream_ids にない | AC1.4.6 は BR22.4 を target にして OK にする。AC3.3.4 と AC8.2.1 は、BR21.7 と BR24.4 を target にして足すか、除く理由を書く | New |
| R-10 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/functional-design/rules.md > BR21.7、BR24.4、BR27.2 | 発注の保存と K5 の呼び出し（putPlannedArrival、removePlannedArrival、receiveLot）を「1 つの処理」にするとあるが、2 つの部品をまたぐ処理の境界をどう作るか（同じ業務データの保管場所の同じ処理で書く、など）が書かれていない。BR27.2 は入荷だけを単品の順番に入れ、発注の記録と取り消しは K5 の「同じ単品を変える処理は順番に」を明記していない | 同じ処理の境界の作り方と、記録と取り消しも単品の順番の対象であることを書く（NFR の設計に回すなら、その旨を書く） | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この段階の検証ツールは渡されていない） | 実行せず | 読み取りだけの指示のため。traceability.json は目で読み、AC4.1 から AC4.5 と US1.4、US3.4 の AC は、それぞれ BR に結びついていることを確かめた |

### Summary

AC4.1 から AC4.5 の規則、状態の移り変わり、K5、K6、K10、K11 との境界、Q1 から Q5 の反映は、概ね筋が通っている。ただし、(1) US4.7 を、すでに事業責任者が「作る」と答えた計画に反して外し、終わった段階を target に Deferred にしていること、(2) 二重の送信を 1 件にするための送信ごとの番号がないこと、(3) 設計者が置いた 100000 本の上限が確認されておらず、切り上げと衝突することの 3 点が、実装の前に直すべき中の指摘で、3 件のため NOT-READY とする。

Verdict: NOT-READY
