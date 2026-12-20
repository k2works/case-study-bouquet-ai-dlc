<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-19T23:44:56Z — AC1.4.1 の「新しく注文できなくなり」は、確定の入口で断るところまで U3 が作ると読んだ。U1 のコードは確定で販売状態を見ていないため

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T23:44:56Z — 契約 C4 の BOUQUET_STOPPED は U4 が足す予定だったが、確定の断りだけ U3 で先に入れる

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T23:44:56Z — 「最新の内容を見る」では、入力を参考として残さない。入力が短いので、S-06 より簡単な作りを選んだ

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-19T23:44:56Z — 重なりを断る決まりを足す前に、手元のデータに同じ名前があったときの直し方は、インフラ設計で決める
