<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-19T02:56:00Z — U1 で作るのが一部だけの受入条件は、仕上げる単位に渡した。U1 だけで満たせるものだけを OK にした

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T02:56:00Z — 承認済みの contract-summary、mockups、components を、Q1 から Q4 と要約で承認された範囲だけ直した

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T02:56:00Z — 花材と花束の changedAt は U3 まで持たない。変更する操作がなく、データは作り直せるため

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-19T02:56:00Z — 入荷予定の同じ日の行と空の行の扱いは U2 で決める
