<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-18T07:21:47Z — 画面のラフは ASCII アートではなく PlantUML の salt で描いた。プロジェクトの文書が PlantUML に揃っており、日本語の桁ずれも避けられるため。
- 2026-12-18T07:21:47Z — 在庫推移の例は「古い在庫から先に使い、期限の日の終わりに残りを廃棄する」と解釈して計算した。正しい決まりは要件分析で確かめる。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
