<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
- 2026-12-25T05:10:00Z — チームのルールの「push したあとに、GitHub でも同じ検査を動かす」を、統合先と take-2 への push で bouquet:verify を動かすことと読んだ。main と Mac のブランチでは動かさない
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
- 2026-12-25T05:10:00Z — 速さの試験は push のたびには動かさず、手で動かしたときの参考の値にした。目標は PC で測る値で、GitHub の機械では揃わないため
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
- 2026-12-25T05:10:00Z — 動かす機械を windows-latest にした。ubuntu より遅く時間もかかるが、PC と同じ OS で、Chrome と Edge が最初から入っている
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
- 2026-12-25T05:10:00Z — この PC には YAML を読む部品がなく、定義のファイルは GitHub で最初に動くまで書き方を確かめられない。push は依頼者が決める
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
