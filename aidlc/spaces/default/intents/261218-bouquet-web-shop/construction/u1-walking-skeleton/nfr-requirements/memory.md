<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-19T03:20:00Z — 回答の「26」は、Q5 で確かめ、Node.js 26 を入れない意味と決まった

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T03:20:00Z — 機能の設計の見直しの指摘のうち、入力の形の誤りの記録（NFR11.3）と、画面に共通の部分（reliability-requirements）をここに取り込んだ

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T03:20:00Z — BCrypt ではなく PBKDF2 にした。日本語の長いパスワードで 72 バイトを超えるため

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-19T03:20:00Z — H2 の保存の遅れをなくす設定を NFR Design で決める。道具が Java 25 で動くかは段階 1 で確かめる
