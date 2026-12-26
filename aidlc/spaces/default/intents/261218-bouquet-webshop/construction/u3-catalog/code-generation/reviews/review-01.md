## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | apps/bouquet/src/main/resources/templates/staff/bouquet-form.html > `cells` の単品の選択欄（th:each で全単品を並べる部分）、`<tbody data-rows>` の行の繰り返し、`<template data-row-template>`。結果は aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/code-generation/code-summary.md > 速さ | 50 行の花束の修正の画面は、各行の選択欄に全単品を出します。単品が 200 件だと、50 行と、足す行のひな形 1 つで、option が約 10,200 個になります。code-summary の測定では、画面を開くのが 95 番目で 832〜913 ミリ秒でした。「ほかの人が先に更新した断り（50 行）」は、同じ画面を作り直すので 1,150、971、1,241 ミリ秒で、3 回中 2 回が NFR1.13 の 1,000 ミリ秒を超えています。DB 側の重さではないと読めます。同じ 50 行を保存する「花束を直す」は、行の押さえと置き換えを含めて 404〜511 ミリ秒です。断りが開く画面より重いのは、そのうえに 50 行の送信の解析と、隠し欄 `choices` の読み取りが乗るためと推測します（内訳は測っていません）。測定はどの回も CPU が忙しい状態で、静かな状態では測れていません。 | 重さの付け方は Major です。条件は割り当てられた画面と操作に対する明確な合否で、しかも原因は 行数 × 単品数 に比例して増えるマークアップなので、測定の揺れだけでは説明しにくいからです。ただし直し方はオーナーの判断です（performance-design.md の決まり）。次の順で勧めます。(1) 先に、ほかの重い作業を止めた状態で 95 番目を測り、サーバーの時間・転送・ブラウザーの読み込みの内訳を取ります。静かな状態で余裕をもって 1,000 ミリ秒を切るなら Minor に下げ、オーナーが受け入れる形にします。(2) 切るに至らなければ、option を 1 度だけ出し、JavaScript で各行に写す方法を勧めます。ひな形はすでに全単品を持っているので、その option を各行に写せます。ただし、JavaScript が動かないときも画面が使える条件（interaction-spec）が残ります。その条件を守るため、JavaScript なしで行を足す送信（`/rows`）の応答だけは、今のとおり全行に出す案を併せて検討します。(3) 選択欄を `<input list>` と共有の `<datalist>` に替える案は、option を 200 個にできますが、部品が変わり mockups と受入条件の変更になるので、オーナー判断が前提です。圧縮や上限の緩和だけでは、ブラウザーでの組み立ての時間が減りません。選ぶ前に、直し方の案ごとの期待値を測ってください。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/code-generation/traceability.json > NFR1.12、NFR1.13 | 2 つとも status が OK で、対応先は SpeedTest です。code-summary は NFR1.13 を「満たせていません」と書いていて、SpeedTest は CI にも verifyAll にも入りません。記録どうしが食い違い、あとで traceability だけを読んだ人は達成と読みます。センサーは通っています（`aidlc engine sensor fire traceability` は passed）が、状態の真偽までは見ません。 | NFR1.13 は、オーナーの判断が出るまで OK にしません。status を未達として扱えない場合は、対応先の欄に「未達、判断待ち、測った値は code-summary 参照」と書き足します。NFR1.12 の S-05b（875、913、832 ミリ秒）は、余裕が小さいことを一言残します。 | New |
| R-03 | Minor | apps/bouquet/src/main/java/com/bouquet/catalog/internal/CatalogPartsService.java > `bouquetForOrder`。 aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-requirements/reliability-requirements.md > NFR8.24 | `bouquetForOrder` は、花束の読み取り（`findBouquet`、1 つの SELECT）と、一番長いリードタイムの読み取り（`longestLeadTimeDays`、別の SELECT）の 2 回に分かれています。保存のまとまりは既定の READ COMMITTED で、分離の水準を上げる設定はコードにありません。2 回の間に花束の修正が確定すると、返す値の一方が新しい構成、もう一方が古い構成のものになりえます。今は受注に写すのが `found.bouquet()` だけなので、実害はありません。U4 が入荷日を使い始めると表に出る、推測です。ただし NFR8.24 は「ある 1 つの時点の内容とそろっている」と決めているので、今の確認テスト（修正の直前で止める、20 回の同時送信）はこの 2 回の読みの間を狙っていません。 | `bouquetForOrder` のリードタイムを、花束と同じ SELECT で読むか、1 つの時点に固定して読みます。または、U4 がこの値を使い始める前に直す課題として、U4 の引き継ぎに書きます。 | New |
| R-04 | Minor | apps/bouquet/src/main/java/com/bouquet/catalog/internal/CatalogScreenService.java > `changeItem`、apps/bouquet/src/main/java/com/bouquet/catalog/internal/ProductLock.java（for no key update の説明）、apps/bouquet/src/test/java/com/bouquet/catalog/internal/ProductRevisionTest.java > 単品を押さえている間も、その単品を使う花束を保存できる | 単品の行は for no key update で押さえ、説明も「その単品を使う花束は保存できる」としています。ところが V5 で名前に unique の決まりが付き、名前の列が PostgreSQL の「キー」の列に入ります（私の PostgreSQL の理解による推測で、実測はしていません）。名前を変える UPDATE は、FOR NO KEY UPDATE ではなく FOR UPDATE を取り、同時にその単品を使う花束を保存している操作の外部キーの共有の押さえと待ち合います。待つ上限は 2 秒なので、止まるのは最大 2 秒で、すれ違って止まることはありません。ただし説明とテストは、名前を変えない押さえの場合しか見ていません。 | 説明の文を、名前を変える修正では当てはまらないことが分かる形に直します。あるいは、名前を変える単品の修正と、その単品を使う花束の保存が重なるテストを足し、待つ時間が 2 秒の範囲に収まることを確かめます。 | New |
| R-05 | Minor | apps/bouquet/src/test/java/com/bouquet/catalog/SimultaneousChangeTest.java、apps/bouquet/src/test/java/com/bouquet/OutageTest.java。 aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/reliability-design.md の待つ上限の決まり | 待つ上限の 2 秒は、`ProductLock.limitWaiting` を直接呼ぶテスト（ProductRevisionTest）と、データベースを止めた OutageTest でしか確かめていません。ほかの操作が行を押さえたまま 2 秒を超えたとき、修正と切り替えの入口が故障の結果になり、何も変えず、変更のログを残さず、入力が画面に残る、という経路を通すテストがありません。`SimultaneousChangeTest` の待つ場面は、どれも相手が先に終わる形です。 | 行を押さえたままにして、`changeBouquet` と `changeSaleStatus` が `Result.Failed` を返すこと、表が前と同じこと、変更のログがないことを確かめるテストを 1 本足します。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
| :--- | :--- | :--- |
| `aidlc engine sensor fire traceability --stage code-generation --output-path .../u3-catalog/code-generation/traceability.json` | passed | 構造は合っています。ただし NFR1.13 の status は未達の事実と合っていません（上の Minor）。 |
| `apps/bouquet/build/test-results`（集計のみ。テストは動かしていません） | test 702 件、e2eTest 68 件、失敗・エラー・スキップはどちらも 0 | code-summary の件数と一致します。 |
| `git diff --stat a4e2f43..HEAD -- apps/bouquet docs/operation/bouquet` | 97 ファイル | code-summary と source-manifest の 97 と一致します。 |
| 今あるテストの変更の確認（`git diff` で 15 ファイル前後を読みました） | 弱めた主張は見つかりません | 変更は、行き先（S-05）、欄への移動、`ON_SALE` の引数、重複禁止による名前の分離で、設計の変更と対応しています。`UpgradeTest` が V4 までに固定されたのは、V5 を `CatalogUpgradeTest` が受けるためです。 |

### Summary

正しさ、V5、3 つの操作、許可の表は、設計どおりで、データを壊す経路やつなぐ先を変える抜け道は見つけませんでした。修正の順番（行の押さえ、NOT_FOUND、ALREADY_UPDATED、入力、同じ名前、保存）、同時の修正と登録と切り替え、販売停止の断り（確定用の番号と受注が変わらない、確認の画面から送られた文字だけを出す）、変更のログに名前を入れないこと、パスワードや商品名を出さない失敗の文章も確かめました。止める原因は、50 行 × 200 単品の花束の修正の画面が 1,000 ミリ秒の条件に収まらない 1 点です。原因は DB ではなく、各行に全単品を出す画面の作りだと読めるので、静かな状態での測定のあとにオーナーが直し方を決める流れを勧めます。そこが決まれば、残りは Minor だけです。
