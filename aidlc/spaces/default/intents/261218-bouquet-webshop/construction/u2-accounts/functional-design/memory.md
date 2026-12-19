<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-19T12:20:27Z — 「最後の操作」は、画面を開く・送る操作とした。業務の入口を呼ばない画面（S-01、S-04b）でも延びるように、画面の枠が C2 で延ばす

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-19T12:20:27Z — ログアウトの入口は「ログインしている本人」でなく誰でもとした。切れた後に選んでも同じ結果にするため。消えるのは、そのブラウザーのログインだけ

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-19T12:20:27Z — ログインの失敗の記録だけは、断っても残す。契約 C0 の「断ったら何も保存しない」の例外で、U1 の入口の作り（断ると取り消す）に手を入れる必要がある

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-19T12:20:27Z — 個人情報の利用目的の正式な文章は、オーナーが本番の前に決める
