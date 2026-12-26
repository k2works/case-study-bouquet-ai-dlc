## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | apps/bouquet/src/main/resources/templates/staff/bouquet-form.html > `cells` の単品の選択欄（th:each で全単品を並べる部分）、`<tbody data-rows>` の行の繰り返し、`<template data-row-template>`。結果は aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/code-generation/code-summary.md > 速さ | 50 行の花束の修正の画面は、各行の選択欄に全単品を出します。単品が 200 件だと、50 行と、足す行のひな形 1 つで、option が約 10,200 個になります。code-summary の測定では、画面を開くのが 95 番目で 832〜913 ミリ秒でした。「ほかの人が先に更新した断り（50 行）」は、同じ画面を作り直すので 1,150、971、1,241 ミリ秒で、3 回中 2 回が NFR1.13 の 1,000 ミリ秒を超えています。DB 側の重さではないと読めます。同じ 50 行を保存する「花束を直す」は、行の押さえと置き換えを含めて 404〜511 ミリ秒です。断りが開く画面より重いのは、そのうえに 50 行の送信の解析と、隠し欄 `choices` の読み取りが乗るためと推測します（内訳は測っていません）。測定はどの回も CPU が忙しい状態で、静かな状態では測れていません。 | 重さの付け方は Major です。条件は割り当てられた画面と操作に対する明確な合否で、しかも原因は 行数 × 単品数 に比例して増えるマークアップなので、測定の揺れだけでは説明しにくいからです。ただし直し方はオーナーの判断です（performance-design.md の決まり）。次の順で勧めます。(1) 先に、ほかの重い作業を止めた状態で 95 番目を測り、サーバーの時間・転送・ブラウザーの読み込みの内訳を取ります。静かな状態で余裕をもって 1,000 ミリ秒を切るなら Minor に下げ、オーナーが受け入れる形にします。(2) 切るに至らなければ、option を 1 度だけ出し、JavaScript で各行に写す方法を勧めます。ひな形はすでに全単品を持っているので、その option を各行に写せます。ただし、JavaScript が動かないときも画面が使える条件（interaction-spec）が残ります。その条件を守るため、JavaScript なしで行を足す送信（`/rows`）の応答だけは、今のとおり全行に出す案を併せて検討します。(3) 選択欄を `<input list>` と共有の `<datalist>` に替える案は、option を 200 個にできますが、部品が変わり mockups と受入条件の変更になるので、オーナー判断が前提です。圧縮や上限の緩和だけでは、ブラウザーでの組み立ての時間が減りません。選ぶ前に、直し方の案ごとの期待値を測ってください。 | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/code-generation/traceability.json > NFR1.12、NFR1.13 | 2 つとも status が OK で、対応先は SpeedTest です。code-summary は NFR1.13 を「満たせていません」と書いていて、SpeedTest は CI にも verifyAll にも入りません。記録どうしが食い違い、あとで traceability だけを読んだ人は達成と読みます。センサーは通っています（`aidlc engine sensor fire traceability` は passed）が、状態の真偽までは見ません。 | NFR1.13 は、オーナーの判断が出るまで OK にしません。status を未達として扱えない場合は、対応先の欄に「未達、判断待ち、測った値は code-summary 参照」と書き足します。NFR1.12 の S-05b（875、913、832 ミリ秒）は、余裕が小さいことを一言残します。 | Resolved (reviewer) |
| R-03 | Minor | apps/bouquet/src/main/java/com/bouquet/catalog/internal/CatalogPartsService.java > `bouquetForOrder`。 aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-requirements/reliability-requirements.md > NFR8.24 | `bouquetForOrder` は、花束の読み取り（`findBouquet`、1 つの SELECT）と、一番長いリードタイムの読み取り（`longestLeadTimeDays`、別の SELECT）の 2 回に分かれています。保存のまとまりは既定の READ COMMITTED で、分離の水準を上げる設定はコードにありません。2 回の間に花束の修正が確定すると、返す値の一方が新しい構成、もう一方が古い構成のものになりえます。今は受注に写すのが `found.bouquet()` だけなので、実害はありません。U4 が入荷日を使い始めると表に出る、推測です。ただし NFR8.24 は「ある 1 つの時点の内容とそろっている」と決めているので、今の確認テスト（修正の直前で止める、20 回の同時送信）はこの 2 回の読みの間を狙っていません。 | `bouquetForOrder` のリードタイムを、花束と同じ SELECT で読むか、1 つの時点に固定して読みます。または、U4 がこの値を使い始める前に直す課題として、U4 の引き継ぎに書きます。 | Resolved (reviewer) |
| R-04 | Minor | apps/bouquet/src/main/java/com/bouquet/catalog/internal/CatalogScreenService.java > `changeItem`、apps/bouquet/src/main/java/com/bouquet/catalog/internal/ProductLock.java（for no key update の説明）、apps/bouquet/src/test/java/com/bouquet/catalog/internal/ProductRevisionTest.java > 単品を押さえている間も、その単品を使う花束を保存できる | 単品の行は for no key update で押さえ、説明も「その単品を使う花束は保存できる」としています。ところが V5 で名前に unique の決まりが付き、名前の列が PostgreSQL の「キー」の列に入ります（私の PostgreSQL の理解による推測で、実測はしていません）。名前を変える UPDATE は、FOR NO KEY UPDATE ではなく FOR UPDATE を取り、同時にその単品を使う花束を保存している操作の外部キーの共有の押さえと待ち合います。待つ上限は 2 秒なので、止まるのは最大 2 秒で、すれ違って止まることはありません。ただし説明とテストは、名前を変えない押さえの場合しか見ていません。 | 説明の文を、名前を変える修正では当てはまらないことが分かる形に直します。あるいは、名前を変える単品の修正と、その単品を使う花束の保存が重なるテストを足し、待つ時間が 2 秒の範囲に収まることを確かめます。 | Resolved (reviewer) |
| R-05 | Minor | apps/bouquet/src/test/java/com/bouquet/catalog/SimultaneousChangeTest.java、apps/bouquet/src/test/java/com/bouquet/OutageTest.java。 aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/reliability-design.md の待つ上限の決まり | 待つ上限の 2 秒は、`ProductLock.limitWaiting` を直接呼ぶテスト（ProductRevisionTest）と、データベースを止めた OutageTest でしか確かめていません。ほかの操作が行を押さえたまま 2 秒を超えたとき、修正と切り替えの入口が故障の結果になり、何も変えず、変更のログを残さず、入力が画面に残る、という経路を通すテストがありません。`SimultaneousChangeTest` の待つ場面は、どれも相手が先に終わる形です。 | 行を押さえたままにして、`changeBouquet` と `changeSaleStatus` が `Result.Failed` を返すこと、表が前と同じこと、変更のログがないことを確かめるテストを 1 本足します。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/performance-design.md > 一覧を使うときに入れる の最後の項目、aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/code-generation/traceability.json > NFR1.12、NFR1.13 | JavaScript が動かないとき、「単品の一覧をすべて出す」を押した後の画面と、その後の行の足し引き、誤りの後の画面は、直す前と同じ約 10,000 個の option を出します（`Entry.withChangedRows` が常に全単品を出し、`allItems` が引き継がれます）。直す前は 1,150〜1,241 ミリ秒でした。オーナーの判断（2026-12-20）で測定から外しましたが、その例外が書かれているのは設計の文書だけです。NFR1.12 と NFR1.13 の本文と traceability は、例外なしの OK のままです。 | traceability の NFR1.12 と NFR1.13 に、「JavaScript が動かないときの 50 行 × 200 件の画面は条件の外（オーナー判断、performance-design.md）」と一言足します。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/code-generation/code-summary.md > テストの結果 | 「8 分 3 秒」の実行を書いた直後の段落が、「開発役の実行で 9 分 20 秒、どちらの U3 の実行も」と、直す前の数字のままです。 | 今回の実行の時間に合わせて書き直すか、1 回目の実行の説明だと分かるようにします。 | New |

> R-01 Reviewer note: 行には選んだ単品だけを出し（`ItemChoices.shownFor`、`data-short-list`）、全単品はひな形に 1 回だけ出す形になりました。`app.js` の `fillItems` が focusin と pointerdown で一覧を写し、選んだ値を戻します。測り直した値は、断り 210、開く 123、保存 242 ミリ秒です（どの回も CPU が忙しい状態）。内訳の測定で原因（10,200 個の option、793 KB、ブラウザーの組み立て中央 410 ミリ秒）も裏づいています。条件も受入条件も変えていません。

> R-02 Reviewer note: code-summary.md の「速さ」を、4 回の測定と直した後の値で書き直しました。直した後は条件を満たすので、traceability.json の NFR1.12 と NFR1.13 の OK は実態と合います。

> R-03 Reviewer note: 先送りは妥当です。`reliability-design.md` の「注文に写す花束」の最後の項目が、リードタイムの 2 回目の読み取りを U3 では変えず、U4 が使うときに同じ 1 回の問い合わせに入れると決めています。今のコードは `found.bouquet()` だけを受注に写すので、U3 に実害はありません。code-summary.md の「残ること」にも書かれています。

> R-04 Reviewer note: `ProductLock` の説明が、名前を変える更新では花束の保存を待たせると書き直されました。実際の動きと合っています。

> R-05 Reviewer note: `SimultaneousChangeTest` に、行を押さえたままのとき 2〜5 秒で `Result.failed()` になり、`changeSaleStatus` も同様で、表が元のまま、`kind=fault` があり `kind=change` がないことを確かめるテストが入りました。

### Validation Tool Results

| Tool | Result | Interpretation |
| :--- | :--- | :--- |
| `apps/bouquet/build/test-results`（集計のみ。テストは動かしていません） | test 705 件、e2eTest 71 件、失敗・エラー・スキップは 0 | code-summary.md の件数と一致します。 |
| `git diff 3084fa9..HEAD -- apps`（11 ファイル） | 今あるテストを弱めた変更はありません | `Hands.choose` と SpeedTest への `focus()` の追加は、人が欄を使うときの動きに合わせた変更で、確かめる中身は変わっていません。 |

### Summary

1 回目の 5 件はすべて直りました。今回の直しで新しく壊れたところは見つかりませんでした。確かめたのは次のとおりです。JavaScript なしでは、「すべて出す」の押下後に入力と `allItems` が残り、行の足し引きと誤りの後も一覧が出続けます。キーボードでは、欄に移った時点で一覧が入り、先頭の誤りの欄の autofocus も `fillItems(document.activeElement)` で拾われます。マウスは pointerdown で入れます。足した行はひな形から全単品が入ります。改ざんされた `allItems` は、出し方が変わるだけで保存の検査に影響しません（`choices` は見せるためだけで、保存のたびに単品の存在を確かめます）。戻るは、`autocomplete="off"` とテストで、保存された内容に戻ることを確かめています。確かめていないのは、実際の読み上げソフトでの、欄に移った直後に選択肢が入れ替わるときの読み上げと、Safari と Firefox の動きです。残りは Minor 2 件だけなので、READY とします。
