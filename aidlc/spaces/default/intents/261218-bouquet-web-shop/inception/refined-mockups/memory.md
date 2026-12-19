<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-19T00:56:53Z — 写真の説明は、写真を付けたときに必須と解釈した; 読み上げで伝わらない写真を防ぐため。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T00:56:53Z — 下書きの「保存すると在庫推移に戻る」をやめた; 保存が 2 つに分かれ、片方の入力が残るため（要約で承認）。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T00:56:53Z — 部品集を決めずに HTML の標準の部品を基準にした; 技術が決まる前に縛らないため。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-19T00:56:53Z — 自動ログアウトの 2 分前の知らせは要件にない; 承認で決める。
