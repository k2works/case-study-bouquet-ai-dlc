## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-design/performance-design.md > 7 S2 の 2 つの読み込み > 門 の行（reliability-design.md の 5.2 の「社内 10 人の最悪」も同じ前提） | 設計は「S2 は知らせの読み込みを 1 つずつ順に動かす（TodayWork のとおり）ので、U7 が持つ席は同時に 1 つ」と書いている。実コードの `TodayWork.readAll()` は、知らせの種類と数の知らせをすべて先に `start()` で 4 本のスレッド（`PARALLEL_READS = 4`）に投げ、同時に読む。U7 は 2 つ（`listUnrecordedShipments` と `countTodayShipping`）を足すので、S2 を 1 回開くだけで `StaffReadGate`（2 席）を同時に 2 席とも取る。同じ時に U3 から U6 の読み込みも、残り 3 本の接続を取る。さらに `TodayWork` は動き始めから 1.5 秒（`LIMIT`）で読み込みを打ち切る。`StaffReadGate` の待ち 3 秒より短いので、`lock-timeout`（原因 gate）は S2 の側では現れず、`todo.source-failed`（timeout）になる。「U7 は最大 2 本、1 本は U5 と U6 のために残る」「1 本の S2 の表示で席は 1 つ」という接続の見積もりが成り立たない | 前提を実コードに合わせて直す。(1) S2 の 1 回の表示で U7 が席を 2 つ同時に取りうることを前提に、接続と待ちの見積もり（5.2 の最悪、`StaffReadGate` の待ちの 95%）を取り直す。(2) 2 つの読み込みを 1 つの知らせの読み込み（1 回の門で 2 つの読み取り）にまとめるか、U7 の 2 つの `TodayWork` への登録が同じ席を共有する作りにして、席は同時に 1 つにする。(3) 1.5 秒の打ち切りと `StaffReadGate` の待ち 3 秒の食い違いを、S2 の失敗の扱い（`todo.source-failed` の種類 `shipment-unrecorded`、`shipping-count`）に明記する。要件側（NFR7.36 の「S2 の読み込みは並べず順に行う」）の前提も同じ誤りなので、deviations に足す | New |
| R-02 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-design/traceability.json > deviations の 7 件目（id `NFR1.46`） | 7 件目の「ずれ」は、`from` が機能設計の BR43.1（S2 の並べる順 50）なのに、id が `NFR1.46` になっている。`NFR1.46` は要件では通しの負荷（接続の内訳）で、coverage の `NFR1.46` の行もその意味。ずれの出どころと id が食い違い、追跡できない | id を `BR43.1` にする（または NFR 側の ID を別に立てて、要件の文を示す）。`requirement_text` も BR43.1 の文を指す形にそろえる | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-design/logical-components.md > 4 ArchUnit の規則と順のテスト の 8 | 順のテストは「単品の注釈がすべて受注の注釈より前」と比べる。しかし結束の手順 c の `removePlannedUses` は、実コードで `lockForOrder` が受注を押さえた後に、その受注の単品をもう一度 `lock` する（すでに押さえているので待たない）。U7 の記録では、受注の注釈の後に単品の注釈が現れ、規則どおりに比べると落ちる | 順のテストの規則を「待つ押さえ（初回の押さえ）」だけを数えると決める。または、取引の中で押さえ済みの単品の再押さえは数えない、と明記する。設計の文に書いておく（U6 の取り消しも同じ作りなので、どう扱ったかを引く） | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-design/reliability-design.md > 2.2 段 3 と 8 | 段 3 は、出荷日が今日でない受注すべてに「日付が過ぎた文言」を使うと読める。出荷日が明日以降の受注（画面を通らない送信など）に「出荷日を過ぎたため」と示すのは誤り。`transition-not-allowed` の `detail` は `date-passed` だけで、未来の日付の区別がない | 出荷日が今日より前（過ぎた）と、今日より後（まだ来ていない）を分けて文言と `detail` を決める。または未来の日付は `invalid-input` 側に寄せると明記する | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-design/reliability-design.md > 2.2 の失敗の最悪の待ちと 5.2 | 結束の最悪の待ちは、列 5 秒 + 共通の門 5 秒 + 単品の押さえ 5 秒（`lock_timeout`）まで足せるが、足した値を書いていない。画面の応答の上限の判断（利用者に何秒で返るか）ができない。また 5.3 と performance-design.md の 2 で、結束指示の占有を 0.03 席と 0.1 席の 2 通りで書いている | 結束の最悪の待ち（約 15 秒）と、その時の画面の扱いを 1 行で明記する。占有の数字は 1 つにそろえる（0.1 秒の見積もりなら 0.03 席） | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-design/reliability-design.md > 2.1 和集合を取引の前に作って、取引の中で確かめる | 取引の中の ③ で、読み直した全受注の単品が押さえた集合に含まれないと `IllegalStateException`（内部の失敗）で戻す。日付の境目で受付済みの集合が増えたときの失敗が、社内の失敗の画面になる。再試行できる扱い（もう一度お試しください）にする根拠がない | この場合は、押さえ直して 1 回だけやり直すか、`lock-timeout` に近い再試行できる拒みにするかを、設計で決めておく | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 実コードとの突き合わせ（`OrderStates.canMove`、`Transactions.runChangingStock`、`CalendarGate`、`ConcurrencyLimit`、`StockPlanning.removePlannedUses` と `lockForOrder`、`V1`、`V5`、`CheckData`、`StockStore`、`TodayWork`） | 日付の条件、門の席と待ち、`BUNDLED` と表の制約、`could_not_ship_on` と状態の制約、`CHECK-` の印、`shop_order_status_ship_idx`、`stock_lot_remaining_idx` は設計の記述と一致。`TodayWork` の読み込みは並列で、設計の記述と食い違う | 上の Major の根拠。V7 の 2 つの索引は、V1 から V6 に同名がなく、足してよい |
| traceability.json の ID の突き合わせ | upstream_ids の 49 件はすべて nfr-requirements の ID に解決する。coverage は全件 OK で、ずれの 7 件のうち 6 件の id は要件の ID と一致（7 件目は上の Minor） | 追跡は概ね正確 |
| 検証の道具（validate 系）の実行 | 行っていない。この段階の道具はこのレビューに渡されなかった | 設計書の段階で、実行できるテストはない |

### Summary

押さえる順、結束の列と共通の門、全受注の割り当て直し、P1 から P12 の差し込み、V7 の索引と戻し、`CHECK-` の除外は、実コードと整合しており、実装者が迷わず作れる。主な懸念は 1 件で、S2 の読み込みが順に動くという前提が `TodayWork` の実コード（並列、1.5 秒の打ち切り）と合わず、`StaffReadGate` の席と接続の見積もりが崩れる点。Major が 1 件（2 件以下）で Critical がないので READY とするが、この前提は Code Generation の前に直すことを勧める。
