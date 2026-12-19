<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T01:15:00Z — 画面を Thymeleaf で作るので、interaction-spec.md の「読み込んでいます…」を出さない（Q7）。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T01:15:00Z — 最初の案は TypeScript だった。オーナーが Java、次に Thymeleaf を選んだ。動きの多い画面の作りやすさより、言語を 1 つにすることを優先した。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-19T01:15:00Z — 稼働率、バックアップ、SLO は、本番の環境を決めるときに決める（Q6）。
