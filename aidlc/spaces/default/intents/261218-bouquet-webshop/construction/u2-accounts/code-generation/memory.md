<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-19T16:13:24Z — 電話番号の英字は断らない。設計の「形の誤り」は、保存できない文字だけを指すと読んだ

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T16:13:24Z — rules.md の一覧にない U1 のテスト 2 つ（MigrationTest、EntranceTest）を変えた。承認済みの V4 と入口の形の変更から必要になった
- 2026-12-19T16:13:24Z — 延長の後のキーボードの位置は、知らせが出たときに覚える形にした。設計の文のとおりだと、キーボードだけの操作で隣の欄へ戻り、BR10.4 に合わないため

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T16:13:24Z — Step 9〜11 の形の変更と動作の変更を 1 つのコミットにした。分けるとコンパイルできない

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
