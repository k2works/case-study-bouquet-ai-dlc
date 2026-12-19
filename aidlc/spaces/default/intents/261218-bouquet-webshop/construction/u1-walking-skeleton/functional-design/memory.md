<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-19T01:02:00Z — 「入力の細かい検査は含めない」を、壊れたデータの保存は断るが、欄ごとの理由は出さない、と読んだ。オーナーが確認済み（Q3）。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T01:02:00Z — 承認済みの components.md に OrderSubmission を足し、contract-summary.md の C4 の未決を消した（Q1）。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T01:02:00Z — 1 つのブラウザーのログインを 1 つに限った。得意先とスタッフを同時には使えないが、取り違えが起きない。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
