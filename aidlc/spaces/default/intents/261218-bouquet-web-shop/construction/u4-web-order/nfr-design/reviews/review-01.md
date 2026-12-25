## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u4-web-order/nfr-design/observability-design.md > OD11 受注ができたときと、送り直し | 「送り直しの印」を書く方法がありません。CT4 と今の `PlacementResult.Placed` が返すのは、受注番号、花束の名前、届け日、differsFromAccepted だけです。同じ内容の送り直しは differsFromAccepted が「いいえ」なので、StorefrontUI は新しい受注と見分けられず、NFR11.21 を満たせません。logical-components.md は「受け渡しへの追加はありません」としています | CT4 の placed に送り直しかどうかの項目を足し（または Ordering がこの行を書くと決め）、SD23、LC15、機能の設計、受け渡しを合わせて直してください | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u4-web-order/nfr-design/observability-design.md > OD9 確定の断り（security-design.md の SD28） | 記録する「花束の番号」は、見えない欄で届いた文字のままです。形の確かめがなく、`deliveryDateOutOfRange` と `notOrderable` では実在の確かめもありません。`EventConverter` は OperationLog の文をそのまま書くので、書き換えた値に名前や電話番号、改行を入れると、個人情報や偽の行が記録に残ります。NFR7.21 は花束の番号の書き換えを想定しています。SD28 の「欄の値を受け取る引数を持たないので個人情報は入りません」は、この値には当てはまりません | 記録に入れるのは、ProductCatalog にある番号と確かめた値だけ（または決まった形に合う値だけ）にし、合わないときは番号を書かないと決めてください。改行と長い文字を花束の番号に入れて確定する試験を足してください | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u4-web-order/nfr-design/security-design.md > SD24 の 3 つの比べ方 | 比べ方 (1) は「すべての行で checkOrder と placeOrder を呼び、欄と誤りの種類を比べる」としていますが、行の `expected` は 1 つだけです。範囲の外の届け日は、checkOrder では outOfRange、placeOrder では CT4 のとおり `deliveryDateOutOfRange` になり、同じ期待値では通りません。(a) の「FieldRule が許す組」も、FieldRule には範囲の項目がないので、deliveryDate の outOfRange を導けません | 届け日の範囲の行は、checkOrder と placeOrder の期待値を分けるか、placeOrder の比べ方から除くと書いてください。(a) の一覧に deliveryDate の outOfRange を足すと書いてください | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u4-web-order/nfr-design/traceability.json > upstream_ids と coverage | NFR11.18 から NFR11.21 がありません（道具の確かめは通りますが、表には出ません。設計は OD8 から OD11 にあります）。また、対象の説明が要件と合わない行があります。NFR7.22（何も保存しない）と NFR7.23（CSRF）の説明が入れ替わり、NFR7.2（文字として示す）と NFR7.4（CSRF）も入れ替わっています。NFR8.8（控えに残さない）、NFR8.9（ほかの人の注文を入れない）、NFR8.3（控えに残さない）の説明も、別の要件のものです | NFR11.18 から NFR11.21 を OD8 から OD11 に結び付けて足し、挙げた行の対象と説明を要件の文に合わせてください | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u4-web-order/nfr-design/reliability-design.md > RD37 操作の場所 | 「届け日を選び直す」で開く C2 では届け日の欄に移すとしていますが、今の `errorList` のひな型はいつも `data-focus-on-load` を持ちます。範囲の外の文は一覧にも出るので、app.js は先にある一覧へ移します | この場合は一覧から `data-focus-on-load` を外すと書いてください | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage nfr-design` | pass、指摘 0 件 | 表にある対象は解決します。NFR11.18 から 11.21 の抜けと、説明の入れ違いは、道具では見つかりません |
| RD32 と今の `Ordering.placeOrder`、U3 の RD23 の照らし合わせ | 受注番号の行、送り直し、入力、届け日、花束の行、花材の行、保存の順です | RD32 と RD33 の順番は、今のコードと合っています。逆の順に押さえる操作はありません |
| `logback-spring.xml` と `EventConverter` | OperationLog の文は、改行などを置き換えずに書きます | 2 つめの Major の根拠です |
| U3 の code-summary の 284.7 MB | 「写真 50 枚のデータ」のファイルとして記録があります | SC13 の見込みの元の値は実在します。300 MB を超えたときの扱いを最終承認で依頼者に確かめるとしたことは、基準を勝手に変えないので妥当です |

### Summary

確定の順番、押さえる順番、/order/edit の安全は、今のコードと合っていて、例の表と画面の比べ方は作れます。実装の前に直してほしいのは、送り直しの印を書くための受け渡しがないことと、書き換えられる花束の番号がそのまま記録に入ることの 2 点です。
