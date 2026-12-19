<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-18T09:15:00Z — 出荷日を過ぎていない受注がある人の個人情報は、消去の前に止めることにした。届け先が消えると届けられないため。要件にはないので、承認のときに伝える。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-18T09:15:00Z — 花材の日数の決まりを Catalog に 1 か所だけ置いた。依存は増えるが、数え方の食い違いを防ぐ。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-18T09:15:00Z — 2 つの部品にまたがる個人情報の消去を、まとめて保存するか順番に行うかを Contract Design で決める。
