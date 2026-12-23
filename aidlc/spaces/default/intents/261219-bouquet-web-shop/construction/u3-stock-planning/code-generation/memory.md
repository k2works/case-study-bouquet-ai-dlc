<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
2026-12-23 — 手順 18 から 20（画面）は、手順 15 から 17 の Green のために画面を先に作り、ブラウザのテストを後から書いた。実装のない状態の Red がない。最初の実行の失敗 6 件は、テストの期待の誤りだった。TDD の進め方からの逸脱である。
2026-12-23 — 手順 3 から 5、7 の Red は、出力を途中で切って見たため、全体の数を確かめていない。手順 15 は 10 件中 2 件が最初から通った（入口の関門が、登録のない入口もまとめて断るため）。
2026-12-23 — 一部のファイルを `python3`、`sed -i`、heredoc で書き換えた（作業の決まりに反する）。内容は検査した。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
