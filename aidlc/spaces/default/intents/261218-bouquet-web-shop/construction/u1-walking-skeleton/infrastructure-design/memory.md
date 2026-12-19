<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-19T03:45:00Z — 動かす環境は PC だけなので、クラウドの設備の表は「なし」と理由を書いた

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T03:45:00Z — 非機能の設計の見直しの指摘 3 件（分離の水準、gateway の時計、誤りの画面）を、ここに決めごととして書いた

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T03:45:00Z — Gulp のタスクは Maven と Java を呼ぶだけにし、Node.js がなくても検査を動かせるようにした

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-19T03:45:00Z — H2 の REPEATABLE READ で時点がそろうかは、段階 4 の最初に試験で確かめる
