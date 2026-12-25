## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/nfr-requirements/scalability-requirements.md > NFR2.16 | 速さの要件は「1 ページの読み取りが、範囲の全件を読むことにならない」ことを NFR2.16 が定めると書いています。しかし NFR2.16 は、答えに入る行が 50 件までであることしか求めていません。全件を読んでから 50 件を切り出す作りでも合格します。測りのデータの過去は 200 件なので、速さの測定でも見つかりません。過去の受注は日がたつほど増えます | 保存先から読む受注の行を 1 ページ分に限る（件数と選べる日は別の集計の読み取りにする）ことを要件にし、確かめ方を書きます。代わりに、過去を多くしたデータで 2 秒以内を確かめる要件を足してもかまいません。速さの要件の文も合わせます | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/nfr-requirements/reliability-requirements.md > NFR13.10 | `SampleData` の受注は在庫推移の出庫予定になります。今日以降の受注を足すと、7 日間の目印（RD22）、`ResetCommandTest.rebuiltDataWorksThroughProjection` のバラの本数、`SampleData` を使う S3 の画面の試験が変わりえます。NFR12.15 は S3 の試験を変えずに通すと決めています。ところが NFR13.10 は、「同じ出荷日の 2 件」と「メールアドレスのない受注」の出荷日を決めていません。今の 4 件は出荷日がすべて違います。また、今の試験には、受注が 4 件であることと、届け日がすべて今日より後であることを確かめるものがあります | 足す受注は在庫推移を変えないものにすると書きます。たとえば、同じ出荷日の 2 件とメールアドレスのない受注を過去の出荷日にし、在庫の数え日より前にします。書き直す今の試験（件数の文、届け日の確かめ）と、変えない確かめ（RD22、バラの本数、S3 の試験）を名前で挙げます | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/nfr-requirements/scalability-requirements.md > NFR2.15 | NFR1.17 と NFR1.18 は「ブラウザーで見えるまで」の時間ですが、同時の試験（`ConcurrentUsePerf`）は HTTP の要求の時間を測ります。また、この試験には、`PerfSeed.insert` と `insertForProjection`（過去の件数が違う）の 2 つの流し方があります。どちらに S2 の操作を足すかが決まっていません | 同時の試験では答えが届くまでの時間で判定すると書き、使うデータと流し方を決めます | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/nfr-requirements/reliability-requirements.md > NFR12.14 | 今の `pom.xml` が 90% を強制するのは `com.example.bouquet.*.domain` だけです。Ordering の一覧の読み取り（application と infrastructure）と StaffUI の値の読み方は、今の設定では 90% を下回っても検査が失敗しません | 90% の規則にどのパッケージかクラスを足すかを書きます | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/nfr-requirements/reliability-requirements.md > NFR3.19 | 比べる相手が「保存先から決まりの順に読んだ並び」です。同じ読み取りを使うと、順や範囲が誤っていても一致します | 入れたデータ（出荷日、受注日時、受注番号）から、試験の側で期待する並びを作って比べると書きます | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/nfr-requirements/security-requirements.md > NFR7.26 | 「とても長い値」の長さがありません。アドレスがサーバーの上限を超えると、アプリに届く前に 400 になり、「答えは 200 か 404」に合いません | 送る長さを決めます（たとえば 1,000 文字）。上限を超える長さの扱いを別に書くかも決めます | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage nfr-requirements` | PASS（findings_count 0） | NFR1 から NFR14 は、すべて U5 の番号か理由のある N/A に対応しています |

### Summary

目標は数と確かめ方があり、機能の設計や前の Unit と大きく食い違うものは見つかりませんでした。作る前に直してほしいのは、過去の範囲の読み取りを 1 ページ分に限る基準がないことと、`SampleData` に足す受注が在庫推移と今の試験を変えうることの 2 つです。
