<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

- 2026-12-19T03:26:00Z — 統合先を既定の main ではなく pure-aidlc にした; 評価用の独立したブランチで、main と共通の履歴がなく、push の許可も pure-aidlc だけのため。

## Tradeoffs
- 2026-12-19T03:26:00Z — 取り込む前の CI を、push 前の手元の全テストと push 後の GitHub での確認に置き換えた; 直接 push と両立させるため。誤りが直るまで pure-aidlc に残ることがある。
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
