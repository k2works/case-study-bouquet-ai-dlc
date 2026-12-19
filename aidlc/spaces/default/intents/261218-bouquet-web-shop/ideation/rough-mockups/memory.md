<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-18T07:49:07Z — ログイン後の最初の画面を受注一覧にした; 回答にはなく、スタッフが毎日見る画面と考えた。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-18T07:49:07Z — 枠の幅は文字数ではなく表示幅でそろえた; 日本語は半角の 2 倍の幅で表示されるため、文字数でそろえると枠が崩れる。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-18T07:49:07Z — 在庫と入荷予定の入力を在庫推移とは別の画面にした; 見る表を広く保つため。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-18T07:49:07Z — 不足の持ち越し方、廃棄になる日の数え方、入荷予定から在庫への移し方が未定; 要件定義に引き継いだ。
