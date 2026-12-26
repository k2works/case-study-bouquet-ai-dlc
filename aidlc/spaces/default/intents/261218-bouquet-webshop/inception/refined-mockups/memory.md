<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-18T08:43:00Z — 受注スタッフのメニューに「花束」を出さないことにした。AC5.2.2 のメニューに入っておらず、花束の一覧は代行登録で選ぶときだけに使うため。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-18T08:43:00Z — 見た目の見本を HTML の 1 ファイルにし、mockups.md はその説明にした（Q1）。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-18T08:43:00Z — 代行登録に確認の画面を挟まず、登録後に詳細を開くことにした。電話口での手数を減らすためで、誤りは取り消しで直す。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-18T08:43:00Z — ログインが切れる前の知らせ（WCAG 2.2.1）を、nfr-requirements で決める。
