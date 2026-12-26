<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-19T01:39:13Z — 手元の設定は .env.local 1 つにまとめた。今の .gitignore で除かれるので、.gitignore は変えない。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T01:39:13Z — オーナーの 2026-12-19 の依頼で、点検の後に NFR Design などの指摘 9 件を直した。直した文書は、点検をやり直していない。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T01:39:13Z — 変えたファイルによる CI の絞り込みをしない。文書だけの変更でも時間がかかるが、必須の確認が始まらない問題を避けられる。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
