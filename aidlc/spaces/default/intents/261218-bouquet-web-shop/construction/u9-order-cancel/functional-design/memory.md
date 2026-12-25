<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

- 2026-12-24T00:00:00Z — 受注の表は U1 から status と cancelled_at を持ち、出庫予定の足し合わせもすでに取り消しを除いていたので、取り消しは表の形 6 のまま、この 2 つの値を変えるだけで表せると読んだ（Q1）。表の形の変更として返す問いはない
- 2026-12-24T00:00:00Z — 「出荷日の前日まで」を、日本時間の 0 時で区切った今日が出荷日より前、と読んだ（Q2、NFR14）
- 2026-12-24T00:00:00Z — 確認の窓は U3 の「消す」の形（POST で確かめてから窓を開いた画面を返す）、取り消したあとの知らせは U8 の形（303 とアドレスの値を除く仕組み）を使うと読んだ（Q3、Q4）

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-24T00:00:00Z — traceability.json は、ステージの手順の `--write-upstream` を使わずに書き、`--write-upstream` なしで確かめて pass にした（コーディネーターの指示）。rules.md の文で参照した前の単位の決まりは、U8 と同じく reverse に N/A で挙げた
- 2026-12-24T00:00:00Z — interaction-spec の「確認の窓」の受注の本文に、mockups の見本の「在庫推移の出庫予定からも除かれます」を足した文を BR45.3 とした。承認済みの文書は書き換えず、functional-spec.md の「承認済みの文書に合わせて直したこと」に書いた

- 2026-12-24T00:00:00Z — 見直し（review-01）の R-01 で、U8 の BR39.4（S2 の電話の知らせ）を U9 の BR45.8 で変えることにした。表の形と CT4 は変えず、知らせを選ぶときに status も見るだけにした（Q14）

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-24T00:00:00Z — 同時の取り消しは、版の番号を足さず、条件付きの 1 回の書き込みと変わった件数で分けることにした（Q8）。表の形を変えずに 1 回だけ取り消せる代わりに、取り消したスタッフは残らない

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
