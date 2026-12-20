<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-20T03:07:27Z — 直す操作は、Spring を起動しない小さなプログラムにした。Spring を起動すると V5 が先に動いて止まるため
- 2026-12-20T03:07:27Z — traceability.json に、道具の一覧に入らなかった NFR10.9〜NFR10.12 を手で足した

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-20T03:07:27Z — 直せるのは、探す操作に出る商品だけにし、V5 の後は断るようにした。自由に直せる操作は便利だが、画面の検査と変更のログを通らない直し方が残るため

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
