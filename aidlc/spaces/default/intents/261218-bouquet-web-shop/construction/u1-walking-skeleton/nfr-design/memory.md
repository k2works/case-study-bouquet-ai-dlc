<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-19T03:32:00Z — 確定の答えが届かない場合にブラウザーの誤りの画面になるのを防ぐため、確定だけは JavaScript で送り、画面の中を入れ替える形にした

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T03:32:00Z — 機能の設計と要件の見直しの Minor の指摘を、RD5、SD3、SD5、PD5、LC5 に取り込んだ

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T03:32:00Z — 確定は 1 件ずつ順番にした。8 人の利用では速さより、送り直しと番号付けの単純さを優先

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-19T03:32:00Z — WRITE_DELAY=0 で強制の終了に耐えるかは、段階 2 の試験で確かめる
