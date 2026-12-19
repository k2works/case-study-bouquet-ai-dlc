<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-18T07:39:46Z — スタッフのログインを Must にした; Q2 の「ログインはスタッフだけ」と、基本的な保護を要件に含める決定（C-11）から導いた。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-18T07:39:46Z — 優先順位づけは MoSCoW にした; 点数をつける方法は、利用件数などの実測値がなく根拠を示せないため選ばなかった。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-18T07:39:46Z — 出荷と入荷を記録しないため、現在の在庫を入力し直すときに二重に数えない規則が要る; 要件定義に引き継いだ。
