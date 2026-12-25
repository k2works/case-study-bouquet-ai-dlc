<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-20T05:33:00Z — 期間と絞り込みの form と、花材名の form を分けた。1 つにすると花材の番号が 2 回届き、NFR7.11 の「2 回の指定」で使われなくなるため

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-20T05:40:00Z — 見直し（READY、Minor 4 件）のあとに 4 件とも文書へ反映した。反映後の見直しは受けていない

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-20T05:33:00Z — 一部だけを返すアドレスは作らず、画面全体を返してブラウザーが一部を入れ替える。送る量は増えるが、開き直したときと必ず同じ内容になる

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
