<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-19T03:38:00Z — 操作の入口は Gulp でなく Gradle のタスクにした。CI と開発者のパソコンで同じ 1 つの操作（verifyAll）を使うため。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T03:38:00Z — TDD の繰り返しは、テスト 1 つごとでなく部品のまとまりごとに回した。失敗の確認は、まとまりごとに記録した。
- 2026-12-19T03:38:00Z — 画面の型は、計画の Step 16 でなく Step 13 で作った。アドレスのテストに画面が要るため。
- 2026-12-19T03:38:00Z — 開発役が、Playwright が自動で取得した Firefox と WebKit を共通のキャッシュから消した。取得の日時で、自分が取得したものと確かめてから消したとの報告。以後は自動で取得しない設定にした。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T03:38:00Z — 速さの測定は CI に入れず、手元で動かす。CI の機械では値が揺れるため。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-19T03:38:00Z — SLO（目標の稼働率など）は、本番の環境を設計するときに決める。
- 2026-12-19T03:38:00Z — 初期データと手動の確認は、オーナーが .env.local の値を見て行う。開発役も私も、中身を見ない。
