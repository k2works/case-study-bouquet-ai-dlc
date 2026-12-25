<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-24T00:00:00Z — 今の app.js は fetch がたどった 303 のあと画面を入れ替えてもアドレスを変えないと読み、data-adds-history の画面で response.url を pushState に使うことにした（Q11）。S2 を 2 回読まないため

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-24T00:00:00Z — review-01 の R-01 で、受け付けに busy の道がない（待ちすぎは fault）と分かり、今のコードにそろえた（Q12）。nfr-requirements の NFR11.28 も追加の形で直した。S2 を壊す切り替えは押す前に入れる（Q14）

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-24T00:00:00Z — submissionKey の作り方は shared に移し（構造の変更として分けてコミット）、400 と記録の部品は画面ごとに持つことにした（Q1、TSD-15）。欄の文は StaffUI に写し、画面の試験で属性を比べる（Q2）

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-24T00:00:00Z — 受け付けの内訳（確定 0.4 秒、S2 0.6 秒）は目安。測った値は Code Generation の速さの測りで残す（PD34）。壊せる部品は今の BreakableOrders を使い、本番の jar に入らないことを jar の中身で確かめる（RD61）
