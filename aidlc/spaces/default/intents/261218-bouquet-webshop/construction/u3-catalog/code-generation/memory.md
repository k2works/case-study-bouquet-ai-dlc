<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

- 2026-12-20T05:52:01Z — Step 15 と Step 18 で、TDD の順番から外れた所があった。code-summary.md の「計画との違い」に残した

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-20T05:52:01Z — 50 行の花束で「ほかの人が先に更新した」断りの 95 番目が、3 回の測定で 1,150、971、1,241 ms。条件は 1,000 ms。静かな状態で測り直すか、単品の選び方を見直すかを、オーナーが決める
- 2026-12-20T06:23:02Z — 速さの内訳を測った。50 行の花束の画面は、サーバーが約 250 ms、ブラウザーの組み立てが約 400 ms（中央）。空白を減らす試しでは変わらず（断りの 95 番目 1,127 ms）、行ごとに選んだ単品だけを出す試しでは 227 ms（40 回）。試しのコードは元に戻した
