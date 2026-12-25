## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/nfr-design/reliability-design.md > RD46（番号を使う今の試験は変わらない） | この記述は今のコードと合いません。`SampleData` に 3 件足すと、最初の状態のあとに注文した受注の番号が A-0005 から A-0008 にずれます。`OrderScreenIT` は、`SampleData` を入れたあとの新しい受注が A-0005 と A-0006 であることを確かめています。`SavedDataSurvivesIT` も、番号が 5 から始まることを前提にしています。NFR13.10 の「書き直すのは 2 つだけ」にも、この試験はありません | RD46 の文を直し、番号が変わる試験（`OrderScreenIT`、`SavedDataSurvivesIT`。ほかにないかは検索で確かめる）を、書き直す試験として名前で挙げます。NFR13.10 の書き直す試験の一覧も合わせます | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/nfr-design/security-design.md > SD29（10,000 文字の値） | 要求の行が 8 KB を超えると、Tomcat がアプリに渡す前に断ります。`ErrorScreenController` は呼ばれないので、「共通の誤りの画面が 400 の文を示す」にはならず、Tomcat のもとの画面になります。この文のとおりに試験を書くと失敗します | 確かめるのは状態が 400 であることと、故障の記録が増えないことだけにします。画面の文の記述は直します | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/nfr-design/security-design.md > SD29（日付は ISO の形） | `LocalDate.parse` は `-999999999-01-01` のような端の年も読めます。届け日から 1 日引く計算は、この値で例外になります。範囲の中とみなされる遠い先の年は、そのまま保存先に渡ります。「どんな値でも 200 か 404」が崩れることがあります | 日付は `yyyy-MM-dd`（年は 4 桁）だけを読めた値にすると書き、端の値を試験の値に足します | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u5-order-desk/nfr-design/scalability-design.md > SC15、logical-components.md > LC18 | LC18 は「1 ページの 50 件」を `ordering.domain` の受注を探す条件に置きます。SC15 は、保存先の読み取りが 50 行を「中で決める」としています。同じ数が 2 か所になると、ページの丸めと読む行がずれることがあります | 50 は domain の 1 か所に置き、保存先はその値を使うと書きます。保存先の窓口が上限を引数に取らない形は、そのままで作れます | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage nfr-design` | PASS（findings_count 0） | U5 の NFR の番号は、すべて設計か理由のある N/A に対応しています |

### Summary

今のコードで作れる設計です。選択欄の扱いは、`followChoices` と `restoreChoices` を広げる形で成り立ちます。`SampleData` の過去の 3 件は、一番古い在庫の数え日（ユリの 2 日前）より前なので、在庫推移に入りません。OFFSET の読み方は、並べ替えを索引だけではできませんが、5,000 件なら収まる見込みで、超えたら止まる条件もあります。直してほしいのは、受注番号がずれて今の試験が変わる点です。
