<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-24T00:00:00Z — 番号は U8 の続きから振った（PD37、SD50、SC21、RD65、OD20、LC27）
- 2026-12-24T00:00:00Z — 要件の Q14 の「同じトランザクションに入れる必要はない」は禁止ではないと読み、cancelOrder を 1 つのひとまとまりにした（Q3）。内容を読まないので、取り消しが済んだあとに故障を返すことはない

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-24T00:00:00Z — U8 の受け付けの data-replaces-screen ではなく、U3 の「消す」と同じふつうのフォームの POST にした（Q1）。JavaScript なしの要件（NFR10.15）をそのまま満たし、10 秒の待ちの扱いが要らないため

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-24T00:00:00Z — S2 の組み立てを OrderDeskScreen に移す構造の変更を足した（Q2）。コミットは増えるが、OrdersController の分岐を 10 以下に保てる
- 2026-12-24T00:00:00Z — 同じ受注の同時の取り消しは H2 の READ_COMMITTED の行の押さえと条件の見直しに頼る。試験（RD70）が通らなければ NFR Design に戻る

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
